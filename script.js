document.addEventListener('DOMContentLoaded', () => {
    const API_BASE_URL = 'http://localhost:8000/api';
    const bookingForm = document.getElementById('booking-form');
    let selectedRoomCode = '';
    const checkinInput = document.getElementById('checkin');
    const checkoutInput = document.getElementById('checkout');
    const guestsSelect = document.getElementById('ospiti');
    const checkinSearch = document.getElementById('checkin-search');
    const checkoutSearch = document.getElementById('checkout-search');
    const guestsSearch = document.getElementById('ospiti-search');
    const nameInput = document.getElementById('nome');
    const surnameInput = document.getElementById('cognome');
    const emailInput = document.getElementById('email');
    const phoneInput = document.getElementById('telefono');
    const orarioArrivalSelect = document.getElementById('orario-arrivo');
    const noteInput = document.getElementById('note');
    const privacyCheckbox = document.getElementById('privacy');
    const availabilityMessage = document.getElementById('availability-message');

    const priceCalcBox = document.getElementById('price-calculation-box');
    const calcNights = document.getElementById('calc-nights');
    const calcNightlyPrice = document.getElementById('calc-nightly-price');
    const calcRoomTotal = document.getElementById('calc-room-total');
    const calcTouristTax = document.getElementById('calc-tourist-tax');
    const calcTotal = document.getElementById('calc-total');

    const bookingSummaryBox = document.getElementById('booking-summary-box');
    const summaryContent = document.getElementById('summary-content');
    const formErrorBox = document.getElementById('form-error-box');
    
    const nameErrorDiv = document.getElementById('nome-error');
    const surnameErrorDiv = document.getElementById('cognome-error');
    const phoneErrorDiv = document.getElementById('telefono-error');
    const noteErrorDiv = document.getElementById('note-error');

    function showError(message) {
        formErrorBox.textContent = message;
        formErrorBox.style.display = 'block';
        formErrorBox.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
    }

    function formatCurrency(amount) {
        return new Intl.NumberFormat('it-IT', { style: 'currency', currency: 'EUR' }).format(Number(amount) || 0);
    }

    function hideFieldErrors() {
        if (nameErrorDiv) {
            nameErrorDiv.textContent = '';
            nameErrorDiv.style.display = 'none';
        }
        if (surnameErrorDiv) {
            surnameErrorDiv.textContent = '';
            surnameErrorDiv.style.display = 'none';
        }
        if (phoneErrorDiv) {
            phoneErrorDiv.textContent = '';
            phoneErrorDiv.style.display = 'none';
        }
        if (noteErrorDiv) {
            noteErrorDiv.textContent = '';
            noteErrorDiv.style.display = 'none';
        }
        if (nameInput) nameInput.removeAttribute('aria-invalid');
        if (surnameInput) surnameInput.removeAttribute('aria-invalid');
        if (phoneInput) phoneInput.removeAttribute('aria-invalid');
        if (noteInput) noteInput.removeAttribute('aria-invalid');
    }

    function hideError() {
        formErrorBox.textContent = '';
        formErrorBox.style.display = 'none';
        hideFieldErrors();
    }

    // Nascondi l'errore quando l'utente modifica qualsiasi campo del form
    bookingForm.addEventListener('input', hideError);
    bookingForm.addEventListener('change', hideError);

    // Inizializza #ospiti dal valore corrente di #ospiti-search
    if (guestsSearch && guestsSelect) {
        guestsSelect.value = guestsSearch.value;
    }

    // Inizializza #checkin e #checkout dai valori correnti di #checkin-search e #checkout-search
    if (checkinSearch && checkinInput && checkinSearch.value) {
        checkinInput.value = checkinSearch.value;
    }
    if (checkoutSearch && checkoutInput && checkoutSearch.value) {
        checkoutInput.value = checkoutSearch.value;
    }

    // Sincronizzazione search-bar → form prenotazione
    if (checkinSearch) {
        checkinSearch.addEventListener('change', () => {
            if (checkinInput) checkinInput.value = checkinSearch.value;
            if (checkinInput) checkinInput.dispatchEvent(new Event('change'));
        });
    }
    if (checkoutSearch) {
        checkoutSearch.addEventListener('change', () => {
            if (checkoutInput) checkoutInput.value = checkoutSearch.value;
            if (checkoutInput) checkoutInput.dispatchEvent(new Event('change'));
        });
    }
    if (guestsSearch) {
        guestsSearch.addEventListener('change', () => {
            if (guestsSelect) guestsSelect.value = guestsSearch.value;
            if (guestsSelect) guestsSelect.dispatchEvent(new Event('change'));
            refreshRoomOptions();
            updateRoomCardStates();
        });
    }

    const roomsGrid = document.getElementById('rooms-grid');
    const roomsLoadError = document.createElement('p');
    roomsLoadError.className = 'form-error-box';
    roomsLoadError.style.display = 'none';
    roomsLoadError.setAttribute('role', 'alert');
    roomsGrid.before(roomsLoadError);
    let bookRoomButtons = [];
    let roomsByCode = new Map();
    let availabilityRequestId = 0;
    let unavailableRoomIds = new Set();

    // Cache tariffe giornaliere globale (chiave = "YYYY-MM-DD" → price)
    let allDailyRatesCache = null;
    let allDailyRatesFetchedAt = 0;
    const ALL_RATES_TTL = 60000; // 1 minuto

    async function loadAllDailyRates() {
        if (allDailyRatesCache && Date.now() - allDailyRatesFetchedAt < ALL_RATES_TTL) {
            return allDailyRatesCache;
        }
        try {
            const resp = await fetch(`${API_BASE_URL}/daily-rates`);
            if (!resp.ok) throw new Error(`HTTP ${resp.status}`);
            const rates = await resp.json();
            const rateMap = new Map();
            if (Array.isArray(rates)) {
                for (const r of rates) {
                    rateMap.set(`${r.roomId ?? r.room_id}-${r.date}`, r.price ?? r.rate);
                }
            }
            allDailyRatesCache = rateMap;
            allDailyRatesFetchedAt = Date.now();
            return rateMap;
        } catch (error) {
            console.warn('Impossibile caricare le tariffe giornaliere:', error);
            return allDailyRatesCache || new Map();
        }
    }

    // Calcola la somma notte per notte sull'intervallo [checkIn, checkOut)
    async function calculateStayTotal(roomId, basePrice, checkIn, checkOut) {
        const checkinDate = new Date(checkIn + 'T00:00:00');
        const checkoutDate = new Date(checkOut + 'T00:00:00');
        const nights = Math.ceil((checkoutDate - checkinDate) / (1000 * 3600 * 24));
        if (nights <= 0) return { total: basePrice, nights: 1, nightlyDetails: [] };

        const rateMap = await loadAllDailyRates();
        let total = 0;
        const nightlyDetails = [];
        for (let n = 0; n < nights; n++) {
            const d = new Date(checkinDate);
            d.setDate(d.getDate() + n);
            const dateStr = getLocalDateString(d);
            const key = `${roomId}-${dateStr}`;
            const price = rateMap.has(key) ? Number(rateMap.get(key)) : basePrice;
            total += price;
            nightlyDetails.push({ date: dateStr, price });
        }
        return { total, nights, nightlyDetails };
    }

    // Aggiorna il prezzo visualizzato su una singola scheda camera
    function updateRoomCardPrice(card, stayTotal, basePrice, checkIn, checkOut) {
        const priceEl = card.querySelector('.price');
        if (!priceEl) return;

        const hasBothDates = checkIn && checkOut && checkOut > checkIn;

        if (hasBothDates && stayTotal !== undefined) {
            const nights = stayTotal.nights;
            const total = stayTotal.total;
            // Rimuovi eventuale prezzo precedente (incluso del se presente)
            priceEl.innerHTML = '';
            priceEl.append(`€ ${Number(total).toFixed(2)} per ${nights} ${nights === 1 ? 'notte' : 'notti'}`);
        } else {
            // Mostra prezzo base / tariffa corrente
            priceEl.innerHTML = `€ ${Number(basePrice).toFixed(2)} <small>/ notte</small>`;
        }
    }

    // Aggiorna i prezzi di tutte le schede camera visibili
    async function updateAllRoomCardPrices() {
        const checkIn = checkinInput.value;
        const CheckOut = checkoutInput.value;
        const hasBothDates = checkIn && CheckOut && CheckOut > checkIn;

        // Se non ci sono entrambe le date, resetta tutte al prezzo base
        if (!hasBothDates) {
            document.querySelectorAll('.room-card').forEach(card => {
                const basePrice = card.dataset.basePrice || 0;
                updateRoomCardPrice(card, null, basePrice, null, null);
            });
            return;
        }

        // Carica tariffe e aggiorna le card visibili
        const visibleCards = [...document.querySelectorAll('.room-card')].filter(c => c.style.display !== 'none');
        await Promise.all(visibleCards.map(async (card) => {
            const roomId = card.dataset.roomId;
            const basePrice = Number(card.dataset.basePrice) || 0;
            if (roomId) {
                const stayTotal = await calculateStayTotal(roomId, basePrice, checkIn, CheckOut);
                updateRoomCardPrice(card, stayTotal, basePrice, checkIn, CheckOut);
            } else {
                updateRoomCardPrice(card, { total: basePrice, nights: 1 }, basePrice, checkIn, CheckOut);
            }
        }));
    }

    const roomPresentation = {
        deluxe: { image: 'img/1-deluxe.jpg', description: 'Spaziosa e luminosa, arredata con mobili d\'epoca e affaccio sul giardino interno.', amenities: ['Wi-Fi Gratuito', 'Aria Condizionata', 'Bagno privato con doccia idromassaggio'] },
        romantica: { image: 'img/2-suite-romantica.jpg', description: 'Ideale per coppie, dotata di letto king size, travi a vista e romantica vasca freestanding.', amenities: ['Letto King Size', 'Vasca freestanding in camera', 'Minibar e Macchina Nespresso'] },
        panoramica: { image: 'img/3-vista-panoramica.jpg', description: 'Situata all\'ultimo piano, offre una vista mozzafiato sui tetti storici della città.', amenities: ['Terrazza privata', 'Smart TV 55"', 'Cassetta di sicurezza'] },
        superior: { image: 'img/4-superior.jpg', description: 'Un perfetto connubio di design contemporaneo e dettagli accoglienti per il massimo relax.', amenities: ['Zona salotto', 'Scrivania da lavoro', 'Set cortesia biologico'] },
        familiare: { image: 'img/5-suite-familiare.jpg', description: 'Soluzione ampia e confortevole composta da due ambienti separati, perfetta per famiglie.', amenities: ['Due camere comunicanti', 'Doppi servizi', 'Capienza fino a 4 ospiti'] }
    };

    function renderRooms(rooms) {
        roomsByCode = new Map(rooms.map(room => [room.roomCode, room]));
        roomsGrid.replaceChildren();

        rooms.forEach((room, index) => {
            const presentation = roomPresentation[room.roomCode] || { image: '', description: '', amenities: [] };
            const card = document.createElement('div');
            card.className = 'room-card';
            card.dataset.category = room.category;
            card.dataset.roomCode = room.roomCode;
            card.dataset.basePrice = room.currentPrice ?? room.pricePerNight;
            card.dataset.maxGuests = room.maxOccupancy;
            card.dataset.roomId = room.roomId;

            const image = document.createElement('div');
            image.className = 'room-img';
            if (presentation.image) image.style.backgroundImage = `url('${presentation.image}')`;

            const info = document.createElement('div');
            info.className = 'room-info';
            const title = document.createElement('h3');
            title.textContent = `${index + 1}. ${room.roomName}`;
            const description = document.createElement('p');
            description.className = 'room-desc';
            description.textContent = presentation.description;
            const amenities = document.createElement('ul');
            amenities.className = 'amenities';
            presentation.amenities.forEach(item => {
                const li = document.createElement('li');
                li.textContent = item;
                amenities.append(li);
            });

            const footer = document.createElement('div');
            footer.className = 'room-footer';
            const price = document.createElement('span');
            price.className = 'price';
            const prior = Number(room.previousPrice);
            if (prior > Number(room.currentPrice ?? room.pricePerNight)) { const del=document.createElement('del'); del.textContent=`€ ${prior.toFixed(2)} `; price.append(del); }
            price.append(`€ ${Number(room.currentPrice ?? room.pricePerNight).toFixed(2)} `);
            const perNight = document.createElement('small');
            perNight.textContent = '/ notte';
            price.append(perNight);
            const link = document.createElement('a');
            link.href = '#prenota';
            link.className = 'book-room-btn';
            link.dataset.room = room.roomCode;
            link.textContent = 'Prenota questa stanza';
            const stock=document.createElement('p'); stock.className='room-availability'; stock.textContent=`${room.availableUnits ?? 0} unità disponibili`;
            footer.append(price, link);
            info.append(stock);
            info.append(title, description, amenities, footer);
            card.append(image, info);
            roomsGrid.append(card);

        });

        bookRoomButtons = document.querySelectorAll('.book-room-btn');
        attachRoomBookingButtons();
        applyRoomFilter(document.querySelector('.filter-btn.active')?.dataset.filter || 'all');
        refreshRoomAvailability();
        updateGuestsFromRoom();
    }

    function refreshRoomOptions() {
        const selectedRoom = roomsByCode.get(selectedRoomCode);
        let selectionInvalid = false;
        if (selectedRoom) {
            const overCapacity = Number(guestsSelect.value || 1) > Number(selectedRoom.maxOccupancy);
            const unavailable = unavailableRoomIds.has(Number(selectedRoom.roomId));
            if (unavailable || overCapacity) selectionInvalid = true;
        }
        if (selectionInvalid) {
            selectedRoomCode = '';
            const hiddenStanza = document.getElementById('stanza');
            if (hiddenStanza) hiddenStanza.value = '';
            if (availabilityMessage) {
                availabilityMessage.textContent = 'La stanza selezionata non è più disponibile per i criteri scelti. Seleziona un\u2019altra stanza.';
                availabilityMessage.style.display = 'block';
            }
            safeCalculatePrice();
        }
    }

    async function refreshRoomAvailability() {
        const requestId = ++availabilityRequestId;
        const checkIn = checkinInput.value;
        const checkOut = checkoutInput.value;
        if (!checkIn || !checkOut || checkOut <= checkIn) {
            unavailableRoomIds = new Set();
            refreshRoomOptions();
            return;
        }
        try {
            const [bookingsResponse, otaResponse] = await Promise.all([
                fetch(`${API_BASE_URL}/bookings`),
                fetch(`${API_BASE_URL}/ota`)
            ]);
            if (!bookingsResponse.ok) throw new Error(`Prenotazioni HTTP ${bookingsResponse.status}`);
            if (!otaResponse.ok) throw new Error(`Disponibilità esterne HTTP ${otaResponse.status}`);
            const [bookings, otaEntries] = await Promise.all([bookingsResponse.json(), otaResponse.json()]);
            if (requestId !== availabilityRequestId) return;
            const periods = [
                ...(Array.isArray(bookings) ? bookings
                    .filter(booking => String(booking.status || '').toUpperCase() !== 'CANCELLED')
                    .map(booking => ({ roomId: booking.roomId ?? booking.room_id, start: booking.checkInDate ?? booking.check_in_date, end: booking.checkOutDate ?? booking.check_out_date })) : []),
                ...(Array.isArray(otaEntries) ? otaEntries.map(entry => ({ roomId: entry.roomId ?? entry.room_id, start: entry.checkIn ?? entry.checkInDate ?? entry.check_in, end: entry.checkOut ?? entry.checkOutDate ?? entry.check_out })) : [])
            ];
            unavailableRoomIds = new Set(periods
                .filter(period => period.start && period.end && period.start < checkOut && period.end > checkIn)
                .map(period => Number(period.roomId)));
            refreshRoomOptions();
            updateRoomCardStates();
            if (availabilityMessage && !availabilityMessage.textContent.startsWith('La stanza selezionata')) {
                availabilityMessage.textContent = '';
                availabilityMessage.style.display = 'none';
            }
        } catch (error) {
            if (requestId !== availabilityRequestId) return;
            unavailableRoomIds = new Set();
            refreshRoomOptions();
            if (availabilityMessage) {
                availabilityMessage.textContent = 'Disponibilità non verificabile al momento. Il server controllerà le date durante la prenotazione.';
                availabilityMessage.style.display = 'block';
            }
            console.warn('Impossibile verificare la disponibilità delle camere:', error);
        }
    }

    function updateRoomCardStates() {
        const selectedRoom = selectedRoomCode ? roomsByCode.get(selectedRoomCode) : null;
        const selectedRoomId = selectedRoom ? Number(selectedRoom.roomId) : null;
        const selectedGuests = Number(guestsSelect.value || 1);

        document.querySelectorAll('.room-card').forEach(card => {
            const roomId = Number(card.dataset.roomId);
            const cardMaxGuests = Number(card.dataset.maxGuests || 1);
            const isUnavailable = unavailableRoomIds.has(roomId);
            const isOverCapacity = selectedGuests > cardMaxGuests;
            const isUnavailableOrOver = isUnavailable || isOverCapacity;

            // Toggle selected class
            if (roomId === selectedRoomId) {
                card.classList.add('room-card--selected');
            } else {
                card.classList.remove('room-card--selected');
            }

            // Toggle unavailable class
            if (isUnavailableOrOver) {
                card.classList.add('room-card--unavailable');
            } else {
                card.classList.remove('room-card--unavailable');
            }

            // Update button text and disabled state
            const btn = card.querySelector('.book-room-btn');
            if (!btn) return;
            if (roomId === selectedRoomId) {
                btn.textContent = '✓ Selezionata';
                btn.disabled = false;
            } else if (isUnavailableOrOver) {
                btn.textContent = 'Non disponibile';
                btn.disabled = true;
            } else {
                btn.textContent = 'Prenota questa stanza';
                btn.disabled = false;
            }

            // Update availability text
            const stock = card.querySelector('.room-availability');
            if (stock) {
                if (roomId === selectedRoomId) {
                    stock.textContent = 'Camera selezionata';
                } else if (isUnavailable) {
                    stock.textContent = 'Non disponibile per queste date';
                } else if (isOverCapacity) {
                    stock.textContent = `Capienza massima: ${cardMaxGuests} ospiti`;
                } else {
                    stock.textContent = 'Disponibile';
                }
            }
        });
    }

    function applyRoomFilter(filterValue) {
        roomsGrid.querySelectorAll('.room-card').forEach(card => {
            card.style.display = filterValue === 'all' || card.dataset.category === filterValue ? 'flex' : 'none';
        });
    }

    async function loadRooms() {
        try {
            const response = await fetch(`${API_BASE_URL}/rooms`);
            if (!response.ok) throw new Error(`Il server ha risposto con HTTP ${response.status}.`);
            const rooms = await response.json();
            if (!Array.isArray(rooms)) throw new Error('La risposta del server non contiene un elenco di camere valido.');
            renderRooms(rooms);
            roomsLoadError.style.display = 'none';
        } catch (error) {
            roomsGrid.replaceChildren();
            bookRoomButtons = [];
            selectedRoomCode = '';
            roomsLoadError.textContent = `Impossibile caricare le camere: ${error.message}`;
            roomsLoadError.style.display = 'block';
        }
    }

    function escapeHtml(value) {
        return String(value ?? '').replace(/[&<>"']/g, character => ({
            '&': '&amp;',
            '<': '&lt;',
            '>': '&gt;',
            '"': '&quot;',
            "'": '&#39;'
        })[character]);
    }

    // Filtri Stanze
    const filterButtons = document.querySelectorAll('.filter-btn');

    filterButtons.forEach(btn => {
        btn.addEventListener('click', () => {
            filterButtons.forEach(b => b.classList.remove('active'));
            btn.classList.add('active');

            const filterValue = btn.getAttribute('data-filter');

            applyRoomFilter(filterValue);
        });
    });

    // Funzione per ottenere la data locale in formato YYYY-MM-DD
    function getLocalDateString(date = new Date()) {
        const year = date.getFullYear();
        const month = String(date.getMonth() + 1).padStart(2, '0');
        const day = String(date.getDate()).padStart(2, '0');
        return `${year}-${month}-${day}`;
    }

    // Imposta la data minima di check-in a oggi
    const today = getLocalDateString();
    checkinInput.min = today;
    if (checkinSearch) checkinSearch.min = today;

    // Imposta la data minima iniziale di check-out (domani)
    const initialCheckin = new Date();
    const initialCheckout = new Date(initialCheckin);
    initialCheckout.setDate(initialCheckout.getDate() + 1);
    checkoutInput.min = getLocalDateString(initialCheckout);
    if (checkoutSearch) checkoutSearch.min = getLocalDateString(initialCheckout);

    // Funzione per aggiornare e disabilitare gli orari di arrivo passati se il check-in è oggi
    function updateArrivalTimeOptions() {
        const checkinVal = checkinInput.value;
        const isToday = (checkinVal === today);

        const options = orarioArrivalSelect.querySelectorAll('option');
        options.forEach(opt => {
            if (!opt.value) return; // Salta il placeholder
            const parts = opt.value.split('-');
            if (parts.length >= 2) {
                const endTimeStr = parts[1].trim();
                const [endHour, endMin] = endTimeStr.split(':').map(Number);
                const now = new Date();
                const currentTotalMin = now.getHours() * 60 + now.getMinutes();
                const endTotalMin = endHour * 60 + (isNaN(endMin) ? 0 : endMin);

                if (isToday && currentTotalMin > endTotalMin) {
                    opt.disabled = true;
                    if (!opt.textContent.includes(' (Passato)')) {
                        opt.textContent += ' (Passato)';
                    }
                } else {
                    opt.disabled = false;
                    opt.textContent = opt.textContent.replace(' (Passato)', '');
                }
            }
        });

        const selectedOpt = orarioArrivalSelect.options[orarioArrivalSelect.selectedIndex];
        if (selectedOpt && selectedOpt.disabled) {
            orarioArrivalSelect.value = "";
        }
    }

    // Chiama subito per aggiornare gli orari all'avvio
    updateArrivalTimeOptions();

    // Funzione di validazione delle date
    function validateDates() {
        const checkinVal = checkinInput.value;
        const checkoutVal = checkoutInput.value;

        if (checkinVal && checkinVal < today) {
            showError("Errore: La data di check-in non può essere nel passato.");
            return false;
        }

        if (checkinVal && checkoutVal && checkoutVal <= checkinVal) {
            showError("Errore: La data di check-out deve essere successiva alla data di check-in.");
            return false;
        }

        return true;
    }

    // Quando si clicca su "Prenota questa stanza" su una card stanza
    function attachRoomBookingButtons() {
        bookRoomButtons.forEach(btn => {
            btn.addEventListener('click', (e) => {
                e.preventDefault();
                const roomType = btn.getAttribute('data-room');
                selectedRoomCode = roomType;
                // Reset cache tariffe quando cambia la camera
                dailyRatesCache = new Map();
                const hiddenStanza = document.getElementById('stanza');
                if (hiddenStanza) hiddenStanza.value = roomType;
                
                if (!checkinInput.value || checkinInput.value < today) {
                    checkinInput.value = today;
                    if (checkinSearch) checkinSearch.value = today;
                    const nextDay = new Date();
                    nextDay.setDate(nextDay.getDate() + 1);
                    const nextDayStr = getLocalDateString(nextDay);
                    checkoutInput.min = nextDayStr;
                    if (checkoutSearch) checkoutSearch.min = nextDayStr;
                    if (!checkoutInput.value || checkoutInput.value <= today) {
                        checkoutInput.value = nextDayStr;
                        if (checkoutSearch) checkoutSearch.value = nextDayStr;
                    }
                }
                refreshRoomAvailability();
                updateArrivalTimeOptions();
                updateRoomCardStates();

                // Scorri dolcemente alla sezione prenotazione
                document.getElementById('prenota').scrollIntoView({ behavior: 'smooth' });
                updateGuestsFromRoom();
                safeCalculatePrice();
            });
        });
    }

    // Cache delle tariffe giornaliere: key = "roomId" → [{date, price}]
    let dailyRatesCache = new Map();
    let dailyRatesRequestId = 0;

    // Contatore per invalidare calcoli prezzo in-flight obsoleti
    let priceCalcRequestId = 0;

    // Funzione per ottenere le tariffe giornaliere di una camera
    async function loadDailyRates(roomId) {
        const cacheKey = String(roomId);
        if (dailyRatesCache.has(cacheKey)) return dailyRatesCache.get(cacheKey);
        const requestId = ++dailyRatesRequestId;
        try {
            const resp = await fetch(`${API_BASE_URL}/daily-rates?roomId=${roomId}`);
            if (!resp.ok) throw new Error(`HTTP ${resp.status}`);
            const rates = await resp.json();
            if (requestId !== dailyRatesRequestId) return dailyRatesCache.get(cacheKey) || [];
            // Restituisce copia per evitare mutazioni della cache
            const result = rates.map(r => ({ date: r.date, price: r.price }));
            dailyRatesCache.set(cacheKey, result);
            return result;
        } catch (error) {
            if (requestId !== dailyRatesRequestId) return [];
            console.warn('Impossibile caricare le tariffe giornaliere:', error);
            return [];
        }
    }

    // Calcola il totale del soggiorno notte per notte usando le tariffe giornaliere
    async function calculatePriceWithDailyRates() {
        const checkinVal = checkinInput.value;
        const checkoutVal = checkoutInput.value;
        const thisCalcId = ++priceCalcRequestId;

        if (!selectedRoomCode || !checkinVal || !checkoutVal) {
            priceCalcBox.style.display = 'none';
            return null;
        }

        const selectedRoom = roomsByCode.get(selectedRoomCode);
        if (!selectedRoom) {
            priceCalcBox.style.display = 'none';
            return null;
        }

        const checkinDate = new Date(checkinVal + 'T00:00:00');
        const checkoutDate = new Date(checkoutVal + 'T00:00:00');
        const timeDiff = checkoutDate.getTime() - checkinDate.getTime();
        const nights = Math.ceil(timeDiff / (1000 * 3600 * 24));

        if (nights <= 0) {
            priceCalcBox.style.display = 'none';
            return null;
        }

        const roomId = Number(selectedRoom.roomId);
        const basePrice = selectedRoom.currentPrice ?? selectedRoom.pricePerNight;
        const guests = Number(guestsSelect.value) || 1;

        try {
            // Se non c'è una stanza o un roomId valido, usa il prezzo base
            if (!roomId) {
                const roomTotal = nights * basePrice;
                const touristTax = guests * nights * 4.50;
                const total = roomTotal + touristTax;
                calcNights.textContent = nights;
                calcNightlyPrice.textContent = formatCurrency(basePrice);
                calcRoomTotal.textContent = formatCurrency(roomTotal);
                calcTouristTax.textContent = formatCurrency(touristTax);
                calcTotal.textContent = formatCurrency(total);
                priceCalcBox.style.display = 'flex';
                return { nights, pricePerNight: basePrice, roomTotal, touristTax, total };
            }

            // Carica le tariffe giornaliere (usando cache)
            const rates = await loadDailyRates(roomId);
            if (thisCalcId !== priceCalcRequestId) return null; // calcolo obsoleto

            const rateMap = new Map();
            for (const r of rates) {
                rateMap.set(r.date, r.price);
            }

            // Calcola somma notte per notte: [checkIn, checkOut)
            let roomTotal = 0;
            const nightlyDetails = [];
            for (let n = 0; n < nights; n++) {
                const nightDate = new Date(checkinDate);
                nightDate.setDate(nightDate.getDate() + n);
                const dateStr = getLocalDateString(nightDate);
                const price = rateMap.has(dateStr) ? Number(rateMap.get(dateStr)) : basePrice;
                roomTotal += price;
                nightlyDetails.push({ date: dateStr, price });
            }

            const avgPrice = roomTotal / nights;
            const touristTax = guests * nights * 4.50;
            const total = roomTotal + touristTax;

            calcNights.textContent = nights;
            calcNightlyPrice.textContent = formatCurrency(avgPrice);
            calcRoomTotal.textContent = formatCurrency(roomTotal);
            calcTouristTax.textContent = formatCurrency(touristTax);
            calcTotal.textContent = formatCurrency(total);
            priceCalcBox.style.display = 'flex';

            return {
                nights,
                pricePerNight: avgPrice,
                roomTotal,
                touristTax,
                total,
                nightlyDetails
            };
        } catch (err) {
            if (thisCalcId !== priceCalcRequestId) return null;
            console.error('Errore nel calcolo del prezzo:', err);
            // Fallback: mostra il calcolo con il prezzo base
            const roomTotal = nights * basePrice;
            const touristTax = guests * nights * 4.50;
            const total = roomTotal + touristTax;
            calcNights.textContent = nights;
            calcNightlyPrice.textContent = formatCurrency(basePrice);
            calcRoomTotal.textContent = formatCurrency(roomTotal);
            calcTouristTax.textContent = formatCurrency(touristTax);
            calcTotal.textContent = formatCurrency(total);
            priceCalcBox.style.display = 'flex';
            return { nights, pricePerNight: basePrice, roomTotal, touristTax, total };
        }
    }

    // Wrapper asincrono per calculatePrice (chiamato da eventi sync)
    async function calculatePrice() {
        try {
            return await calculatePriceWithDailyRates();
        } catch (err) {
            console.error('Errore calculatePrice:', err);
            return null;
        }
    }

    // Helper: fallback UI update quando calculatePrice fallisce
    function fallbackPriceDisplay() {
        const selectedRoom = selectedRoomCode ? roomsByCode.get(selectedRoomCode) : null;
        if (!selectedRoom || !checkinInput.value || !checkoutInput.value) {
            priceCalcBox.style.display = 'none';
            return;
        }
        const checkinDate = new Date(checkinInput.value + 'T00:00:00');
        const checkoutDate = new Date(checkoutInput.value + 'T00:00:00');
        const nights = Math.ceil((checkoutDate - checkinDate) / (1000 * 3600 * 24));
        if (nights <= 0) { priceCalcBox.style.display = 'none'; return; }
        const basePrice = selectedRoom.currentPrice ?? selectedRoom.pricePerNight;
        const guests = Number(guestsSelect.value) || 1;
        const roomTotal = nights * basePrice;
        const touristTax = guests * nights * 4.50;
        const total = roomTotal + touristTax;
        calcNights.textContent = nights;
        calcNightlyPrice.textContent = formatCurrency(basePrice);
        calcRoomTotal.textContent = formatCurrency(roomTotal);
        calcTouristTax.textContent = formatCurrency(touristTax);
        calcTotal.textContent = formatCurrency(total);
        priceCalcBox.style.display = 'flex';
    }

    // Helper: fire-and-forget calculatePrice con try/catch
    function safeCalculatePrice() {
        calculatePrice().catch(err => {
            console.error('safeCalculatePrice fallback:', err);
            fallbackPriceDisplay();
        });
    }

    // Event listeners per ricalcolare in tempo reale
    // Aggiorna capienza ospiti quando cambia la stanza selezionata (via variabile JS)
    function updateGuestsFromRoom() {
        if (availabilityMessage) { availabilityMessage.textContent = ''; availabilityMessage.style.display = 'none'; }
        const selectedRoom = roomsByCode.get(selectedRoomCode);
        if (selectedRoom) {
            [...guestsSelect.options].forEach(option => {
                option.disabled = Number(option.value) > selectedRoom.maxOccupancy;
            });
            if (Number(guestsSelect.value) > selectedRoom.maxOccupancy) guestsSelect.value = '1';
        }
        if (checkinInput.value) {
            const nextDay = new Date(checkinInput.value);
            nextDay.setDate(nextDay.getDate() + 1);
            checkoutInput.min = getLocalDateString(nextDay);
        }
        safeCalculatePrice();
    }

    guestsSelect.addEventListener('change', () => {
        if (availabilityMessage) { availabilityMessage.textContent = ''; availabilityMessage.style.display = 'none'; }
        refreshRoomOptions();
        refreshRoomAvailability();
        updateRoomCardStates();
        safeCalculatePrice();
    });

    loadRooms();

    checkinInput.addEventListener('change', () => {
        if (availabilityMessage) { availabilityMessage.textContent = ''; availabilityMessage.style.display = 'none'; }
        const checkinVal = checkinInput.value;
        if (checkinVal < today) {
            showError("Errore: La data di check-in non può essere nel passato.");
            checkinInput.value = today;
        } else {
            hideError();
        }

        const checkinDate = new Date(checkinInput.value);
        const nextDay = new Date(checkinDate);
        nextDay.setDate(nextDay.getDate() + 1);
        const nextDayStr = getLocalDateString(nextDay);
        
        checkoutInput.min = nextDayStr;
        if (checkoutSearch) checkoutSearch.min = nextDayStr;
        if (checkoutInput.value && checkoutInput.value < nextDayStr) {
            checkoutInput.value = nextDayStr;
        }
        updateArrivalTimeOptions();
        validateDates();
        safeCalculatePrice();
        refreshRoomAvailability();
        updateRoomCardStates();
        updateAllRoomCardPrices();
    });

    checkoutInput.addEventListener('change', () => {
        if (availabilityMessage) { availabilityMessage.textContent = ''; availabilityMessage.style.display = 'none'; }
        const checkinVal = checkinInput.value;
        const checkoutVal = checkoutInput.value;
        if (checkinVal && checkoutVal && checkoutVal <= checkinVal) {
            showError("Errore: La data di check-out deve essere successiva alla data di check-in.");
            const nextDay = new Date(checkinVal);
            nextDay.setDate(nextDay.getDate() + 1);
            checkoutInput.value = getLocalDateString(nextDay);
        } else {
            hideError();
        }
        validateDates();
        safeCalculatePrice();
        refreshRoomAvailability();
        updateRoomCardStates();
        updateAllRoomCardPrices();
    });

    // Invio del form
    bookingForm.addEventListener('submit', async (e) => {
        e.preventDefault();

        const nameVal = nameInput.value.trim();
        const surnameVal = surnameInput.value.trim();
        const emailVal = emailInput.value.trim();
        const phoneVal = phoneInput.value.trim();
        const orarioVal = orarioArrivalSelect.value;
        const noteVal = noteInput.value.trim();
        const roomVal = selectedRoomCode;
        const checkinVal = checkinInput.value;
        const checkoutVal = checkoutInput.value;

        // Validazione stanza selezionata
        if (!roomVal) {
            showError('Errore: Seleziona una camera dalle card qui sopra prima di procedere.');
            document.getElementById('stanze').scrollIntoView({ behavior: 'smooth' });
            return;
        }

        // Validazione date (Check-in nel passato o check-out non successivo)
        if (!checkinVal || checkinVal < today) {
            const errorMsg = 'Errore: La data di check-in è obbligatoria e non può essere nel passato.';
            showError(errorMsg);
            checkinInput.focus();
            return;
        }

        if (!checkoutVal || checkoutVal <= checkinVal) {
            const errorMsg = 'Errore: La data di check-out è obbligatoria e deve essere successiva alla data di check-in.';
            showError(errorMsg);
            checkoutInput.focus();
            return;
        }

        // Controllo orario di arrivo se check-in è oggi
        if (checkinVal === today) {
            updateArrivalTimeOptions();
            if (!orarioVal) {
                const errorMsg = 'Errore: Seleziona un orario indicativo di arrivo.';
                showError(errorMsg);
                orarioArrivalSelect.focus();
                return;
            }
            const selectedOpt = orarioArrivalSelect.options[orarioArrivalSelect.selectedIndex];
            if (selectedOpt && selectedOpt.disabled) {
                const errorMsg = "Errore: L'orario di arrivo selezionato è già passato per la giornata odierna. Seleziona un orario futuro.";
                showError(errorMsg);
                orarioArrivalSelect.focus();
                return;
            }
        }

        // Lista parole proibite (anti-parolacce)
        const forbiddenWords = ['cazzo', 'merda', 'stronzo', 'stronza', 'vaffanculo', 'idiota', 'cretino', 'imbecille', 'puttana', 'troia', 'bastardo', 'bastarda', 'coglione', 'pirla', 'minchia'];

        // Validazione Nome: obbligatorio, solo lettere (incluse accentate), spazi e apostrofi
        const nameRegex = /^[A-Za-zÀ-ÿ']+$/;
        const nameWords = nameVal.split(/\s+/);
        const hasOnlyAllowedCharsName = /^[A-Za-zÀ-ÿ' ]+$/.test(nameVal);

        if (nameVal === '' || !hasOnlyAllowedCharsName || !nameWords.every(word => nameRegex.test(word))) {
            const errorMsg = 'Errore: Il campo Nome è obbligatorio e deve contenere solo lettere (incluse accentate), spazi e apostrofi (senza numeri, punti o altri simboli).';
            if (nameErrorDiv) {
                nameErrorDiv.textContent = errorMsg;
                nameErrorDiv.style.display = 'block';
            }
            nameInput.setAttribute('aria-invalid', 'true');
            showError(errorMsg);
            nameInput.focus();
            return;
        }

        if (nameWords.some(word => forbiddenWords.includes(word.toLowerCase()))) {
            const errorMsg = 'Errore: Il campo Nome non è valido.';
            if (nameErrorDiv) {
                nameErrorDiv.textContent = errorMsg;
                nameErrorDiv.style.display = 'block';
            }
            nameInput.setAttribute('aria-invalid', 'true');
            showError(errorMsg);
            nameInput.focus();
            return;
        }

        // Validazione Cognome: obbligatorio, solo lettere (incluse accentate), spazi e apostrofi
        const surnameWords = surnameVal.split(/\s+/);
        const hasOnlyAllowedCharsSurname = /^[A-Za-zÀ-ÿ' ]+$/.test(surnameVal);

        if (surnameVal === '' || !hasOnlyAllowedCharsSurname || !surnameWords.every(word => nameRegex.test(word))) {
            const errorMsg = 'Errore: Il campo Cognome è obbligatorio e deve contenere solo lettere (incluse accentate), spazi e apostrofi (senza numeri, punti o altri simboli).';
            if (surnameErrorDiv) {
                surnameErrorDiv.textContent = errorMsg;
                surnameErrorDiv.style.display = 'block';
            }
            surnameInput.setAttribute('aria-invalid', 'true');
            showError(errorMsg);
            surnameInput.focus();
            return;
        }

        if (surnameWords.some(word => forbiddenWords.includes(word.toLowerCase()))) {
            const errorMsg = 'Errore: Il campo Cognome non è valido.';
            if (surnameErrorDiv) {
                surnameErrorDiv.textContent = errorMsg;
                surnameErrorDiv.style.display = 'block';
            }
            surnameInput.setAttribute('aria-invalid', 'true');
            showError(errorMsg);
            surnameInput.focus();
            return;
        }

        // Validazione Telefono: obbligatorio, cifre, spazi e prefisso + opzionale, minimo 8 cifre
        const digitCount = phoneVal.replace(/\D/g, '').length;
        const phoneRegex = /^\+?[\d\s]{8,25}$/;
        if (phoneVal === '' || !phoneRegex.test(phoneVal) || digitCount < 8) {
            const errorMsg = 'Errore: Il campo Telefono è obbligatorio e deve contenere un numero valido (cifre, spazi e prefisso + opzionale, minimo 8 cifre).';
            if (phoneErrorDiv) {
                phoneErrorDiv.textContent = errorMsg;
                phoneErrorDiv.style.display = 'block';
            }
            phoneInput.setAttribute('aria-invalid', 'true');
            showError(errorMsg);
            phoneInput.focus();
            return;
        }

        // Validazione email: formato valido (con @ e un dominio con punto)
        const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
        if (!emailRegex.test(emailVal)) {
            showError("Errore: Inserisci un indirizzo email valido (es. utente@esempio.it).");
            emailInput.focus();
            return;
        }

        // Validazione Orario di arrivo
        if (!orarioVal) {
            showError("Errore: Seleziona un orario indicativo di arrivo.");
            orarioArrivalSelect.focus();
            return;
        }

        // Validazione Note (facoltativo, ma se inserito filtra parolacce)
        if (noteVal !== '') {
            const noteWords = noteVal.split(/\s+/);
            if (noteWords.some(word => forbiddenWords.includes(word.toLowerCase()))) {
                const errorMsg = 'Errore: Il campo Note contiene termini non consentiti.';
                if (noteErrorDiv) {
                    noteErrorDiv.textContent = errorMsg;
                    noteErrorDiv.style.display = 'block';
                }
                noteInput.setAttribute('aria-invalid', 'true');
                showError(errorMsg);
                noteInput.focus();
                return;
            }
        }

        // Validazione Privacy
        if (!privacyCheckbox.checked) {
            showError("Errore: È necessario accettare l'informativa sulla Privacy e i Termini di Soggiorno per procedere.");
            privacyCheckbox.focus();
            return;
        }

        const calcResult = await calculatePrice();
        if (!calcResult || calcResult.nights <= 0) {
            showError('Errore: La data di check-out deve essere successiva alla data di check-in.');
            return;
        }

        const selectedRoom = roomsByCode.get(roomVal);
        if (!selectedRoom || !Number.isInteger(Number(selectedRoom.roomId))) {
            showError('La camera selezionata non è disponibile dal gestionale. Ricarica le camere e riprova.');
            return;
        }

        hideError();
        const bookingPayload = {
            roomId: Number(selectedRoom.roomId),
            guests: Number(guestsSelect.value),
            checkInDate: checkinVal,
            checkOutDate: checkoutVal,
            guestNome: nameVal,
            guestCognome: surnameVal,
            guestTelefono: phoneVal,
            guestEmail: emailVal,
            orarioArrivo: orarioVal,
            note: noteVal,
            privacyAccepted: true
        };
        const submitButton = bookingForm.querySelector('button[type="submit"]');
        submitButton.disabled = true;

        try {
            const response = await fetch(`${API_BASE_URL}/bookings`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(bookingPayload)
            });
            const result = await response.json().catch(() => null);
            if (!response.ok) {
                throw new Error(result?.error || `Il server ha risposto con HTTP ${response.status}.`);
            }
            if (!result || !result.bookingCode) {
                throw new Error('Il server non ha restituito la conferma della prenotazione.');
            }

            const room = roomsByCode.get(result.roomValue) || [...roomsByCode.values()].find(item => Number(item.roomId) === Number(result.roomId));
            const roomName = room?.roomName || result.roomValue || (result.roomId ? `Camera ${result.roomId}` : 'Camera');
            const noteSummaryHtml = result.note
                ? `<p><strong>Note:</strong> ${escapeHtml(result.note)}</p>`
                : '';
            summaryContent.innerHTML = `
                <p><strong>Codice Prenotazione:</strong> ${escapeHtml(result.bookingCode)}</p>
                <p><strong>Nome:</strong> ${escapeHtml(result.guestNome)}</p>
                <p><strong>Cognome:</strong> ${escapeHtml(result.guestCognome)}</p>
                <p><strong>Telefono:</strong> ${escapeHtml(result.guestTelefono)}</p>
                <p><strong>Email:</strong> ${escapeHtml(result.guestEmail)}</p>
                <p><strong>Camera:</strong> ${escapeHtml(roomName)}</p>
                <p><strong>Ospiti:</strong> ${escapeHtml(result.guests)}</p>
                <p><strong>Orario Arrivo:</strong> ${escapeHtml(result.orarioArrivo)}</p>
                ${noteSummaryHtml}
                <p><strong>Periodo:</strong> Dal ${escapeHtml(result.checkInDate)} al ${escapeHtml(result.checkOutDate)} (${escapeHtml(result.nights)} notti)</p>
                <p><strong>Totale soggiorno:</strong> ${formatCurrency(result.roomTotal)}</p>
                <p><strong>Tassa di soggiorno:</strong> ${formatCurrency(result.touristTax)} (${escapeHtml(result.guests)} ospiti × ${escapeHtml(result.nights)} notti × €4,50)</p>
                <p><strong>Totale comprensivo della tassa:</strong> <span style="color: #27ae60; font-weight: bold; font-size: 1.1rem;">${formatCurrency(result.totalPrice)}</span></p>
                <p style="margin-top: 10px; font-style: italic; color: #555;">Prenotazione confermata.</p>
            `;
            bookingSummaryBox.style.display = 'block';
            bookingSummaryBox.scrollIntoView({ behavior: 'smooth' });

            bookingForm.reset();
            priceCalcBox.style.display = 'none';
            if (checkinSearch) checkinSearch.value = '';
            if (checkoutSearch) checkoutSearch.value = '';
            if (guestsSearch) guestsSearch.value = '2';
            selectedRoomCode = '';
            const hiddenStanza = document.getElementById('stanza');
            if (hiddenStanza) hiddenStanza.value = '';
        } catch (error) {
            showError(`Prenotazione non inviata: ${error.message || 'errore di comunicazione con il gestionale.'}`);
        } finally {
            submitButton.disabled = false;
        }
    });
});
