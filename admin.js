document.addEventListener('DOMContentLoaded', () => {
    const API_BASE_URL = 'http://localhost:8000/api';

    // DOM Elements
    const loadingState = document.getElementById('loading-state');
    const errorState = document.getElementById('error-state');
    const errorMessage = document.getElementById('error-message');
    const retryBtn = document.getElementById('retry-btn');
    const refreshBtn = document.getElementById('refresh-btn');
    const dashboardContent = document.getElementById('dashboard-content');

    const kpiTotalBookings = document.getElementById('kpi-total-bookings');
    const kpiTotalNights = document.getElementById('kpi-total-nights');
    const kpiTotalRevenue = document.getElementById('kpi-total-revenue');
    const kpiPending = document.getElementById('kpi-pending');
    const kpiConfirmed = document.getElementById('kpi-confirmed');

    const searchInput = document.getElementById('search-input');
    const roomFilter = document.getElementById('room-filter');
    const resetFiltersBtn = document.getElementById('reset-filters');

    const bookingsTbody = document.getElementById('bookings-tbody');
    const emptyTableState = document.getElementById('empty-table-state');
    const bookingsTableHeaders = document.querySelectorAll('#bookings-table th[data-sort]');

    const detailModal = document.getElementById('detail-modal');
    const modalDetailsContainer = document.getElementById('modal-details-container');
    const modalActions = document.getElementById('modal-actions');
    const editForm = document.getElementById('booking-edit-form');
    const actionError = document.getElementById('action-error');
    const paymentLinkBox = document.getElementById('payment-link-box');
    const paymentUrlElement = document.getElementById('payment-url');
    let activeBookingCode = null;
    let activeBooking = null;

    let allRooms = [];
    let allBookings = [];
    let roomsMap = new Map();

    let currentSortColumn = 'checkInDate';
    let currentSortDirection = 'desc';

    async function fetchData() {
        loadingState.style.display = 'block';
        errorState.style.display = 'none';
        dashboardContent.style.display = 'none';

        try {
            const [roomsRes, bookingsRes] = await Promise.all([
                fetch(`${API_BASE_URL}/rooms`),
                fetch(`${API_BASE_URL}/bookings`)
            ]);

            if (!roomsRes.ok) throw new Error(`Errore caricamento camere: HTTP ${roomsRes.status}`);
            if (!bookingsRes.ok) throw new Error(`Errore caricamento prenotazioni: HTTP ${bookingsRes.status}`);

            allRooms = await roomsRes.json();
            allBookings = await bookingsRes.json();

            if (!Array.isArray(allRooms)) allRooms = [];
            if (!Array.isArray(allBookings)) allBookings = [];

            // Build rooms map & filter select
            roomsMap.clear();
            roomFilter.innerHTML = '<option value="">Tutte le camere</option>';
            allRooms.forEach(room => {
                const id = room.roomId ?? room.id;
                const name = room.roomName ?? room.name ?? room.roomCode ?? `Camera ${id}`;
                roomsMap.set(Number(id), {
                    name,
                    pricePerNight: room.pricePerNight ?? room.price ?? 0
                });

                const option = document.createElement('option');
                option.value = String(id);
                option.textContent = name;
                roomFilter.appendChild(option);
            });

            loadingState.style.display = 'none';
            dashboardContent.style.display = 'block';
            renderDashboard();

        } catch (error) {
            loadingState.style.display = 'none';
            errorMessage.textContent = `Impossibile connettersi al server (${error.message}). Assicurati che il backend Java sia in esecuzione su http://localhost:8000.`;
            errorState.style.display = 'block';
        }
    }

    function formatCurrency(amount) {
        return new Intl.NumberFormat('it-IT', { style: 'currency', currency: 'EUR' }).format(amount || 0);
    }

    function escapeHtml(value) {
        return String(value ?? '').replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
    }

    function statusInfo(status) {
        const value = String(status || 'PENDING').toUpperCase();
        const known = { PENDING: ['In attesa', 'pending'], PAYMENT_PENDING: ['In attesa di pagamento', 'payment-pending'], CONFIRMED: ['Confermato / Pagato', 'confirmed'], CANCELLED: ['Annullata', 'cancelled'] };
        const [label, css] = known[value] || known.PENDING;
        return `<span class="booking-status status-${css}">${label}</span>`;
    }

    function bookingCode(b) { return b.bookingCode ?? b.code ?? ''; }

    function getBrandName() {
        const logo = document.querySelector('.site-header .logo')?.textContent?.trim();
        if (logo) return logo;
        const titleBrand = document.title.split(/\s[-–—]\s/).at(-1)?.trim();
        return titleBrand || 'B&B DEMO';
    }

    function formatDate(dateStr) {
        if (!dateStr) return '-';
        try {
            const d = new Date(dateStr);
            if (isNaN(d.getTime())) return dateStr;
            return d.toLocaleDateString('it-IT');
        } catch {
            return dateStr;
        }
    }

    function getBookingRoomInfo(roomId) {
        const room = roomsMap.get(Number(roomId));
        return room ? room.name : `Camera #${roomId}`;
    }

    function renderDashboard() {
        const searchText = searchInput.value.trim().toLowerCase();
        const selectedRoomId = roomFilter.value;

        // Filter bookings
        const filtered = allBookings.filter(b => {
            const code = (b.bookingCode ?? b.code ?? '').toLowerCase();
            const nome = (b.guestNome ?? b.nome ?? '').toLowerCase();
            const cognome = (b.guestCognome ?? b.cognome ?? '').toLowerCase();
            const email = (b.guestEmail ?? b.email ?? '').toLowerCase();
            const phone = (b.guestTelefono ?? b.telefono ?? '').toLowerCase();
            const fullName = `${nome} ${cognome}`;

            const matchesText = !searchText || 
                code.includes(searchText) || 
                nome.includes(searchText) || 
                cognome.includes(searchText) || 
                fullName.includes(searchText) || 
                email.includes(searchText) ||
                phone.includes(searchText);

            const rId = String(b.roomId ?? b.room_id ?? '');
            const matchesRoom = !selectedRoomId || rId === selectedRoomId;

            return matchesText && matchesRoom;
        });

        // Compute KPIs on filtered or all? Usually KPI can reflect filtered or overall. Let's compute based on filtered or all (let's do filtered or overall - let's make it reflect filtered data for responsiveness).
        const totalBookingsCount = filtered.length;
        const totalNightsSum = filtered.reduce((acc, b) => acc + Number(b.nights ?? 0), 0);
        const totalRevenueSum = filtered.reduce((acc, b) => {
            let price = Number(b.totalPrice ?? b.total_price ?? 0);
            if (!price) {
                const nights = Number(b.nights ?? 0);
                const rInfo = roomsMap.get(Number(b.roomId ?? b.room_id));
                const ppn = rInfo ? rInfo.pricePerNight : Number(b.pricePerNight ?? 0);
                price = nights * ppn;
            }
            return acc + price;
        }, 0);

        kpiTotalBookings.textContent = totalBookingsCount;
        kpiTotalNights.textContent = totalNightsSum;
        kpiTotalRevenue.textContent = formatCurrency(totalRevenueSum);
        kpiPending.textContent = filtered.filter(b => ['PENDING', 'PAYMENT_PENDING'].includes(String(b.status || 'PENDING').toUpperCase())).length;
        kpiConfirmed.textContent = filtered.filter(b => String(b.status || 'PENDING').toUpperCase() === 'CONFIRMED').length;

        // Sort bookings
        filtered.sort((a, b) => {
            let valA, valB;

            switch (currentSortColumn) {
                case 'bookingCode':
                    valA = (a.bookingCode ?? a.code ?? '').toLowerCase();
                    valB = (b.bookingCode ?? b.code ?? '').toLowerCase();
                    break;
                case 'roomName':
                    valA = getBookingRoomInfo(a.roomId ?? a.room_id).toLowerCase();
                    valB = getBookingRoomInfo(b.roomId ?? b.room_id).toLowerCase();
                    break;
                case 'guestFullName':
                    valA = `${a.guestNome ?? a.nome ?? ''} ${a.guestCognome ?? a.cognome ?? ''}`.toLowerCase();
                    valB = `${b.guestNome ?? b.nome ?? ''} ${b.guestCognome ?? b.cognome ?? ''}`.toLowerCase();
                    break;
                case 'checkInDate':
                    valA = a.checkInDate ?? a.check_in_date ?? '';
                    valB = b.checkInDate ?? b.check_in_date ?? '';
                    break;
                case 'checkOutDate':
                    valA = a.checkOutDate ?? a.check_out_date ?? '';
                    valB = b.checkOutDate ?? b.check_out_date ?? '';
                    break;
                case 'nights':
                    valA = Number(a.nights ?? 0);
                    valB = Number(b.nights ?? 0);
                    break;
                case 'totalPrice':
                    valA = Number(a.totalPrice ?? a.total_price ?? 0);
                    valB = Number(b.totalPrice ?? b.total_price ?? 0);
                    break;
                default:
                    valA = 0;
                    valB = 0;
            }

            if (valA < valB) return currentSortDirection === 'asc' ? -1 : 1;
            if (valA > valB) return currentSortDirection === 'asc' ? 1 : -1;
            return 0;
        });

        // Render table rows
        bookingsTbody.innerHTML = '';
        if (filtered.length === 0) {
            emptyTableState.style.display = 'block';
        } else {
            emptyTableState.style.display = 'none';
            filtered.forEach(b => {
                const tr = document.createElement('tr');
                const code = b.bookingCode ?? b.code ?? '-';
                const roomName = getBookingRoomInfo(b.roomId ?? b.room_id);
                const guestName = `${b.guestNome ?? b.nome ?? ''} ${b.guestCognome ?? b.cognome ?? ''}`.trim() || 'Ospite';
                const checkIn = formatDate(b.checkInDate ?? b.check_in_date);
                const checkOut = formatDate(b.checkOutDate ?? b.check_out_date);
                const nights = b.nights ?? 0;
                
                let price = Number(b.totalPrice ?? b.total_price ?? 0);
                if (!price) {
                    const rInfo = roomsMap.get(Number(b.roomId ?? b.room_id));
                    const ppn = rInfo ? rInfo.pricePerNight : Number(b.pricePerNight ?? 0);
                    price = nights * ppn;
                }

                tr.innerHTML = `
                    <td><strong>${code}</strong></td>
                    <td>${roomName}</td>
                    <td>${guestName}</td>
                    <td>${checkIn}</td>
                    <td>${checkOut}</td>
                    <td>${nights}</td>
                    <td>${formatCurrency(price)}</td>
                    <td>${statusInfo(b.status)}</td>
                    <td><button class="btn-action detail-btn">Dettagli</button></td>
                `;

                tr.querySelector('.detail-btn').addEventListener('click', () => openDetailModal(b));
                bookingsTbody.appendChild(tr);
            });
        }
    }

    function openDetailModal(b) {
        const code = bookingCode(b) || '-';
        activeBookingCode = code;
        activeBooking = b;
        const roomName = b.roomValue || getBookingRoomInfo(b.roomId ?? b.room_id);
        const nome = b.guestNome ?? b.nome ?? '-';
        const cognome = b.guestCognome ?? b.cognome ?? '-';
        const email = b.guestEmail ?? b.email ?? '-';
        const telefono = b.guestTelefono ?? b.telefono ?? '-';
        const guests = b.guests ?? 1;
        const checkIn = formatDate(b.checkInDate ?? b.check_in_date);
        const checkOut = formatDate(b.checkOutDate ?? b.check_out_date);
        const nights = b.nights ?? 0;
        const orario = b.orarioArrivo ?? b.orario_arrivo ?? 'Non specificato';
        const note = b.note ?? b.notes ?? 'Nessuna nota';
        
        const rInfo = roomsMap.get(Number(b.roomId ?? b.room_id));
        const roomTotal = Number(b.roomTotal ?? nights * (rInfo ? rInfo.pricePerNight : Number(b.pricePerNight ?? 0)));
        const savedTax = Number(b.touristTax ?? b.tourist_tax ?? 0);
        const suggestedTax = Number((Number(guests) * Number(nights) * 2).toFixed(2));
        const tax = savedTax === 0 && String(b.status || 'PENDING').toUpperCase() === 'PENDING' ? suggestedTax : savedTax;
        const price = roomTotal + tax;

        const safeCode = escapeHtml(code), safeRoom = escapeHtml(roomName);
        const arrivalRaw = b.checkInDate ?? b.check_in_date ?? '';
        const departureRaw = b.checkOutDate ?? b.check_out_date ?? '';
        const stayDetails = `Codice prenotazione: ${code}\nCamera: ${roomName}\nCheck-in: ${arrivalRaw}\nCheck-out: ${departureRaw}\nTotale comprensivo di tassa: ${formatCurrency(price)}`;
        const brand = getBrandName();
        const subject = encodeURIComponent(`Prenotazione ${code} - ${brand}`);
        const body = encodeURIComponent(`Gentile ${nome} ${cognome},\n\n${stayDetails}\n\nCordiali saluti,\n${brand}`);
        const waNumber = String(telefono).replace(/\D/g, '');
        const whatsapp = `https://wa.me/${waNumber}?text=${encodeURIComponent(`Buongiorno ${nome}, la contattiamo per la prenotazione ${code}. Camera: ${roomName}; check-in: ${arrivalRaw}; check-out: ${departureRaw}; totale: ${formatCurrency(price)}. ${brand}`)}`;

        modalDetailsContainer.innerHTML = `
            <div><strong>Codice Prenotazione:</strong> <span>${safeCode}</span></div>
            <div><strong>Camera:</strong> <span>${safeRoom}</span></div>
            <div><strong>Stato:</strong> ${statusInfo(b.status)}</div>
            <div><strong>Nome Ospite:</strong> <span>${escapeHtml(nome)} ${escapeHtml(cognome)}</span></div>
            <div><strong>Email:</strong> <span>${escapeHtml(email)}<br><a class="btn-action contact-link" href="mailto:${encodeURIComponent(email)}?subject=${subject}&body=${body}">Manda Email</a></span></div>
            <div><strong>Telefono:</strong> <span>${escapeHtml(telefono)}<br><a class="btn-action contact-link" href="${whatsapp}" target="_blank" rel="noopener">Manda WhatsApp</a></span></div>
            <div><strong>Ospiti:</strong> <span>${guests}</span></div>
            <div><strong>Check-in:</strong> <span>${checkIn}</span></div>
            <div><strong>Check-out:</strong> <span>${checkOut}</span></div>
            <div><strong>Notti:</strong> <span>${nights}</span></div>
            <div><strong>Orario Arrivo:</strong> <span>${escapeHtml(orario)}</span></div>
            <div><strong>Importi:</strong><span class="price-breakdown"><span>Prezzo stanza: <span id="room-price-summary">${formatCurrency(roomTotal)}</span></span><span>Tassa di soggiorno: <span id="tourist-tax-summary">${formatCurrency(tax)}</span></span><span class="grand-total">Totale complessivo: <span id="booking-total-summary">${formatCurrency(price)}</span></span></span></div>
            <div><strong>Note:</strong> <span style="text-align: right; max-width: 60%;">${escapeHtml(note)}</span></div>
        `;

        actionError.style.display = 'none';
        paymentLinkBox.classList.remove('active');
        editForm.classList.remove('active');
        const currentStatus = String(b.status || 'PENDING').toUpperCase();
        modalActions.innerHTML = `${currentStatus === 'PAYMENT_PENDING' ? '<button class="btn-action" data-action="confirm">Confermato / Pagato</button>' : ''}${['PENDING','PAYMENT_PENDING'].includes(currentStatus) ? '<button class="btn-action" data-action="payment">Manda link di pagamento Stripe</button>' : ''}<button class="btn-action" data-action="edit">Modifica prenotazione</button><button class="btn-action btn-danger" data-action="delete">Elimina prenotazione</button><button class="modal-close-btn" data-action="close">Chiudi</button>`;
        const roomSelect = document.getElementById('edit-room');
        roomSelect.innerHTML = allRooms.map(room => `<option value="${Number(room.roomId ?? room.id)}">${escapeHtml(room.roomName ?? room.name ?? room.roomCode)}</option>`).join('');
        editForm.elements.roomId.value = b.roomId ?? b.room_id;
        const statusSelect = editForm.elements.status;
        statusSelect.querySelector('option[value="CONFIRMED"]')?.remove();
        statusSelect.querySelector('option[value="PAYMENT_PENDING"]')?.remove();
        if (currentStatus === 'CONFIRMED') statusSelect.add(new Option('Confermato / Pagato', 'CONFIRMED'));
        if (currentStatus === 'PAYMENT_PENDING') statusSelect.add(new Option('In attesa di pagamento', 'PAYMENT_PENDING'));
        statusSelect.value = currentStatus;
        editForm.elements.checkInDate.value = arrivalRaw;
        editForm.elements.checkOutDate.value = departureRaw;
        editForm.elements.orarioArrivo.value = b.orarioArrivo ?? b.orario_arrivo ?? '';
        editForm.elements.note.value = b.note ?? b.notes ?? '';
        editForm.elements.touristTax.value = tax.toFixed(2);
        editForm.elements.touristTax.dataset.edited = 'false';
        updatePricePreview();

        detailModal.classList.add('active');
    }

    function updatePricePreview(recalculateSuggestion = false) {
        if (!activeBooking || !editForm.elements.touristTax) return;
        const checkIn = editForm.elements.checkInDate.value;
        const checkOut = editForm.elements.checkOutDate.value;
        const nights = checkIn && checkOut ? Math.max(0, Math.round((Date.parse(`${checkOut}T00:00:00Z`) - Date.parse(`${checkIn}T00:00:00Z`)) / 86400000)) : 0;
        const room = roomsMap.get(Number(editForm.elements.roomId.value));
        const roomTotal = nights * Number(room?.pricePerNight ?? activeBooking.pricePerNight ?? 0);
        if (recalculateSuggestion && editForm.elements.touristTax.dataset.edited !== 'true') {
            editForm.elements.touristTax.value = (Number(activeBooking.guests ?? 1) * nights * 2).toFixed(2);
        }
        const tax = Math.max(0, Number(editForm.elements.touristTax.value) || 0);
        const roomSummary = document.getElementById('room-price-summary');
        const taxSummary = document.getElementById('tourist-tax-summary');
        const totalSummary = document.getElementById('booking-total-summary');
        if (roomSummary) roomSummary.textContent = formatCurrency(roomTotal);
        if (taxSummary) taxSummary.textContent = formatCurrency(tax);
        if (totalSummary) totalSummary.textContent = formatCurrency(roomTotal + tax);
    }

    function paymentPayload() {
        const payload = Object.fromEntries(new FormData(editForm).entries());
        payload.roomId = Number(payload.roomId);
        payload.touristTax = Number(payload.touristTax);
        return payload;
    }

    async function generatePaymentLink() {
        actionError.style.display = 'none';
        if (!editForm.reportValidity()) return;
        try {
            const bookingChanges = paymentPayload();
            const updateResponse = await fetch(`${API_BASE_URL}/bookings/${encodeURIComponent(activeBookingCode)}`, {
                method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(bookingChanges)
            });
            const updated = await updateResponse.json();
            if (!updateResponse.ok) throw new Error(updated.error || `Errore salvataggio: HTTP ${updateResponse.status}`);

            const response = await fetch(`${API_BASE_URL}/bookings/${encodeURIComponent(activeBookingCode)}/payment-link`, {
                method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ touristTax: bookingChanges.touristTax })
            });
            const result = await response.json();
            if (!response.ok) throw new Error(result.error || `Errore generazione link: HTTP ${response.status}`);

            await fetchData();
            const refreshed = allBookings.find(item => bookingCode(item) === activeBookingCode) || { ...activeBooking, ...updated, status: result.status };
            openDetailModal(refreshed);
            showPaymentLink(result.paymentUrl, refreshed, result.amount);
        } catch (error) {
            actionError.textContent = error.message || 'Impossibile generare il link di pagamento.';
            actionError.style.display = 'block';
        }
    }

    function showPaymentLink(url, booking, amount) {
        paymentLinkBox.classList.add('active');
        paymentUrlElement.href = url;
        paymentUrlElement.textContent = url;
        const guest = `${booking.guestNome ?? ''} ${booking.guestCognome ?? ''}`.trim() || 'ospite';
        const total = formatCurrency(amount ?? booking.totalPrice ?? 0);
        const checkIn = booking.checkInDate ?? booking.check_in_date ?? '';
        const checkOut = booking.checkOutDate ?? booking.check_out_date ?? '';
        const room = booking.roomValue || getBookingRoomInfo(booking.roomId ?? booking.room_id);
        const nights = Number(booking.nights ?? 0);
        const roomTotal = Number(booking.roomTotal ?? nights * Number(booking.pricePerNight ?? 0));
        const touristTax = Number(booking.touristTax ?? booking.tourist_tax ?? 0);
        const arrivalTime = booking.orarioArrivo ?? booking.orario_arrivo ?? '';
        const guests = Number(booking.guests ?? 1);
        const brand = getBrandName();
        const subject = `Link pagamento prenotazione ${bookingCode(booking)} - ${brand}`;
        const messageBody = [
            `Gentile ${guest},`,
            '',
            `La contattiamo in merito alla Sua richiesta di prenotazione presso ${brand}.`,
            '',
            'RIEPILOGO SOGGIORNO',
            `Codice prenotazione: ${bookingCode(booking)}`,
            `Ospite: ${guest}`,
            `Camera: ${room}`,
            `Check-in: ${checkIn}`,
            ...(arrivalTime ? [`Orario di arrivo previsto: ${arrivalTime}`] : []),
            `Check-out: ${checkOut}`,
            `Notti: ${nights}`,
            `Ospiti: ${guests}`,
            '',
            'DETTAGLIO IMPORTI',
            `Prezzo camera: ${formatCurrency(roomTotal)}`,
            `Tassa di soggiorno: ${formatCurrency(touristTax)}`,
            `Totale complessivo: ${total}`,
            '',
            'LINK DI PAGAMENTO',
            'Per procedere, apra il link di pagamento seguente:',
            url,
            '',
            'La ringraziamo e restiamo a disposizione per qualsiasi necessità.',
            `Cordiali saluti,\n${brand}`
        ].join('\n');
        paymentLinkBox.dataset.message = messageBody;
        const phone = String(booking.guestTelefono ?? booking.telefono ?? '').replace(/\D/g, '');
        const email = String(booking.guestEmail ?? booking.email ?? '').trim();
        const whatsappButton = document.getElementById('payment-whatsapp');
        const emailButton = document.getElementById('payment-email');
        const gmailButton = document.getElementById('payment-gmail');
        const outlookButton = document.getElementById('payment-outlook');
        whatsappButton.disabled = !phone;
        emailButton.disabled = !email;
        gmailButton.disabled = !email;
        outlookButton.disabled = !email;
        document.getElementById('payment-contact-hint').textContent = [!phone && 'WhatsApp non disponibile: numero di telefono mancante.', !email && 'Email, Gmail e Outlook non disponibili: indirizzo email dell’ospite mancante.'].filter(Boolean).join(' ');
        whatsappButton.onclick = () => { if (phone) window.open(`https://wa.me/${phone}?text=${encodeURIComponent(messageBody)}`, '_blank', 'noopener'); };
        emailButton.onclick = () => { if (email) window.location.href = `mailto:${encodeURIComponent(email)}?subject=${encodeURIComponent(subject)}&body=${encodeURIComponent(messageBody)}`; };
        gmailButton.onclick = () => {
            if (!email) return;
            const params = new URLSearchParams({ view: 'cm', fs: '1', to: email, su: subject, body: messageBody });
            window.open(`https://mail.google.com/mail/?${params.toString()}`, '_blank', 'noopener');
        };
        outlookButton.onclick = () => {
            if (!email) return;
            const params = new URLSearchParams({ to: email, subject, body: messageBody });
            window.open(`https://outlook.office.com/mail/deeplink/compose?${params.toString()}`, '_blank', 'noopener');
        };
    }

    async function runBookingAction(path, method, payload) {
        actionError.style.display = 'none';
        try {
            const response = await fetch(`${API_BASE_URL}/bookings/${encodeURIComponent(activeBookingCode)}${path}`, {
                method,
                headers: { 'Content-Type': 'application/json' },
                ...(payload ? { body: JSON.stringify(payload) } : {})
            });
            let result = {};
            try { result = await response.json(); } catch { /* empty success response */ }
            if (!response.ok) throw new Error(result.error || `Errore HTTP ${response.status}`);
            closeDetailModal();
            await fetchData();
        } catch (error) {
            actionError.textContent = error.message || 'Operazione non riuscita.';
            actionError.style.display = 'block';
        }
    }

    modalActions.addEventListener('click', event => {
        const action = event.target.closest('[data-action]')?.dataset.action;
        if (action === 'close') closeDetailModal();
        if (action === 'confirm') runBookingAction('/status', 'PATCH', { status: 'CONFIRMED' });
        if (action === 'payment') generatePaymentLink();
        if (action === 'edit') editForm.classList.add('active');
        if (action === 'delete' && window.confirm(`Eliminare definitivamente la prenotazione ${activeBookingCode}?`)) runBookingAction('', 'DELETE');
    });
    document.getElementById('cancel-edit').addEventListener('click', () => editForm.classList.remove('active'));
    editForm.addEventListener('submit', event => {
        event.preventDefault();
        runBookingAction('', 'PUT', paymentPayload());
    });
    editForm.elements.touristTax.addEventListener('input', () => {
        editForm.elements.touristTax.dataset.edited = 'true';
        updatePricePreview();
    });
    ['roomId','checkInDate','checkOutDate'].forEach(name => editForm.elements[name].addEventListener('change', () => updatePricePreview(true)));
    paymentLinkBox.addEventListener('click', async event => {
        const action = event.target.closest('[data-payment-action]')?.dataset.paymentAction;
        if (!action) return;
        const value = action === 'copy' ? paymentUrlElement.href : paymentLinkBox.dataset.message;
        try { await navigator.clipboard.writeText(value); event.target.closest('button').textContent = 'Copiato'; }
        catch { actionError.textContent = 'Copia automatica non disponibile: seleziona e copia il testo visualizzato.'; actionError.style.display = 'block'; }
    });

    function closeDetailModal() {
        detailModal.classList.remove('active');
    }

    // Event Listeners
    searchInput.addEventListener('input', renderDashboard);
    roomFilter.addEventListener('change', renderDashboard);

    resetFiltersBtn.addEventListener('click', () => {
        searchInput.value = '';
        roomFilter.value = '';
        renderDashboard();
    });

    refreshBtn.addEventListener('click', fetchData);
    retryBtn.addEventListener('click', fetchData);

    detailModal.addEventListener('click', (e) => {
        if (e.target === detailModal) closeDetailModal();
    });

    document.addEventListener('keydown', (e) => {
        if (e.key === 'Escape' && detailModal.classList.contains('active')) {
            closeDetailModal();
        }
    });

    // Sorting headers
    bookingsTableHeaders.forEach(th => {
        th.addEventListener('click', () => {
            const col = th.dataset.sort;
            if (currentSortColumn === col) {
                currentSortDirection = currentSortDirection === 'asc' ? 'desc' : 'asc';
            } else {
                currentSortColumn = col;
                currentSortDirection = 'asc';
            }

            bookingsTableHeaders.forEach(h => h.classList.remove('asc', 'desc'));
            th.classList.add(currentSortDirection);

            renderDashboard();
        });
    });

    // Set initial sort class on checkInDate header
    const initialTh = document.querySelector('#bookings-table th[data-sort="checkInDate"]');
    if (initialTh) initialTh.classList.add('desc');

    // Initial load
    fetchData();
});
