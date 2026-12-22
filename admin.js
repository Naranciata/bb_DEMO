document.addEventListener('DOMContentLoaded', () => {
    const API_HOST = window.location.hostname || 'localhost';
    const API_BASE_URL = `http://${API_HOST}:8000/api`;

    // DOM Elements
    const loadingState = document.getElementById('loading-state');
    const errorState = document.getElementById('error-state');
    const errorMessage = document.getElementById('error-message');
    const retryBtn = document.getElementById('retry-btn');
    const refreshBtn = document.getElementById('refresh-btn');
    const manualDialog = document.getElementById('manual-booking-dialog');
    const manualForm = document.getElementById('manual-booking-form');
    const oooRoom = document.getElementById('ooo-room');
    const dashboardContent = document.getElementById('dashboard-content');

    const kpiTotalBookings = document.getElementById('kpi-total-bookings');
    const kpiTotalNights = document.getElementById('kpi-total-nights');
    const kpiTotalRevenue = document.getElementById('kpi-total-revenue');
    const kpiPending = document.getElementById('kpi-pending');
    const kpiConfirmed = document.getElementById('kpi-confirmed');
    const kpiAvailableRoomNights = document.getElementById('kpi-available-room-nights');
    const kpiOccupancy = document.getElementById('kpi-occupancy');
    const kpiAdr = document.getElementById('kpi-adr');
    const kpiRevpar = document.getElementById('kpi-revpar');
    const kpiPeriodMode = document.getElementById('kpi-period-mode');
    const kpiRangeControls = document.getElementById('kpi-range-controls');
    const kpiMonthControls = document.getElementById('kpi-month-controls');
    const kpiYearControls = document.getElementById('kpi-year-controls');
    const kpiFromDate = document.getElementById('kpi-from-date');
    const kpiToDate = document.getElementById('kpi-to-date');
    const kpiMonth = document.getElementById('kpi-month');
    const kpiYear = document.getElementById('kpi-year');
    const kpiPeriodLabel = document.getElementById('kpi-period-label');
    const plannerStartDate = document.getElementById('planner-start-date');
    const plannerDayCount = document.getElementById('planner-day-count');
    const plannerRoot = document.getElementById('booking-planner');
    const plannerFeedback = document.getElementById('planner-feedback');
    const plannerPrev = document.getElementById('planner-prev');
    const plannerNext = document.getElementById('planner-next');

    const searchInput = document.getElementById('search-input');
    const roomFilter = document.getElementById('room-filter');
    const bookingStatusFilter = document.getElementById('booking-status-filter');
    const bookingChannelFilter = document.getElementById('booking-channel-filter');
    const bookingPeriodFilter = document.getElementById('booking-period-filter');
    const resetFiltersBtn = document.getElementById('reset-filters');

    const bookingsTbody = document.getElementById('bookings-tbody');
    const emptyTableState = document.getElementById('empty-table-state');
    const bookingsTableHeaders = document.querySelectorAll('#bookings-table th[data-sort]');

    // Tabs DOM elements
    const tabBtns = document.querySelectorAll('.tab-btn');
    const tabPanes = document.querySelectorAll('.tab-pane');

    // Check-in tab elements
    const checkinSearch = document.getElementById('checkin-search');
    const checkinStatusFilter = document.getElementById('checkin-status-filter');
    const checkinYearFilter = document.getElementById('checkin-year-filter');
    const checkinMonthFilter = document.getElementById('checkin-month-filter');
    const checkinDayFilter = document.getElementById('checkin-day-filter');
    const checkinExactDateFilter = document.getElementById('checkin-exact-date-filter');
    const checkinTbody = document.getElementById('checkin-tbody');
    const checkinFeedback = document.getElementById('checkin-feedback');
    const alloggiatiDate = document.getElementById('alloggiati-date');
    const downloadAlloggiatiFileBtn = document.getElementById('download-alloggiati-file-btn');
    const guestEditorPanel = document.getElementById('guest-editor-panel');
    const guestEditorForm = document.getElementById('guest-editor-form');
    const guestEditorList = document.getElementById('guest-editor-list');
    const guestEditorCaption = document.getElementById('guest-editor-caption');
    const guestEditorSave = document.getElementById('guest-editor-save');

    // OTA tab elements
    const syncNowBtn = document.getElementById('sync-now-btn');
    const lastSyncTime = document.getElementById('last-sync-time');
    const otaBlockForm = document.getElementById('ota-block-form');
    const otaChannelSelect = document.getElementById('ota-channel-select');
    const otaRoomSelect = document.getElementById('ota-room-select');
    const otaStartDate = document.getElementById('ota-start-date');
    const otaEndDate = document.getElementById('ota-end-date');
    const otaGuestRef = document.getElementById('ota-guest-ref');
    const otaFeedback = document.getElementById('ota-feedback');
    const icalFeedForm = document.getElementById('ical-feed-form');
    const icalRoomSelect = document.getElementById('ical-room-select');
    const icalChannelSelect = document.getElementById('ical-channel-select');
    const icalFeedUrl = document.getElementById('ical-feed-url');
    const icalFeedList = document.getElementById('ical-feed-list');

    const detailModal = document.getElementById('detail-modal');
    const confirmDialogOverlay = document.getElementById('confirm-dialog-overlay');
    const confirmDialogTitle = document.getElementById('confirm-dialog-title');
    const confirmDialogMessage = document.getElementById('confirm-dialog-message');
    const confirmDialogConfirm = document.getElementById('confirm-dialog-confirm');
    const confirmDialogSecondary = document.getElementById('confirm-dialog-secondary');
    const confirmDialogCancel = document.getElementById('confirm-dialog-cancel');
    const modalDetailsContainer = document.getElementById('modal-details-container');
    const modalActions = document.getElementById('modal-actions');
    const editForm = document.getElementById('booking-edit-form');
    const actionError = document.getElementById('action-error');
    const paymentLinkBox = document.getElementById('payment-link-box');
    const paymentUrlElement = document.getElementById('payment-url');
    let activeBookingCode = null;
    let activeBooking = null;
    let resolveConfirmDialog = null;
    let confirmDialogReturnFocus = null;

    let allRooms = [];
    let allBookings = [];
    let checkinEntries = [];
    let bookingGuestsByCode = new Map();
    let roomsMap = new Map();
    let dailyRatesMap = new Map(); // key: "roomId-date" → price
    let activePlannerDrag = null;
    const checkinStatusOverrides = new Map();

    function showConfirmDialog({ title, message, confirmLabel = 'Conferma', cancelLabel = 'Annulla', secondaryLabel = null }) {
        if (resolveConfirmDialog) resolveConfirmDialog(null);
        confirmDialogTitle.textContent = title || 'Conferma richiesta';
        confirmDialogMessage.textContent = message || '';
        confirmDialogConfirm.textContent = confirmLabel;
        confirmDialogCancel.textContent = cancelLabel;
        confirmDialogSecondary.textContent = secondaryLabel || '';
        confirmDialogSecondary.hidden = !secondaryLabel;
        confirmDialogReturnFocus = document.activeElement instanceof HTMLElement ? document.activeElement : null;
        confirmDialogOverlay.hidden = false;
        requestAnimationFrame(() => confirmDialogConfirm.focus());
        return new Promise(resolve => { resolveConfirmDialog = resolve; });
    }

    function closeConfirmDialog(result) {
        if (!resolveConfirmDialog) return;
        const resolve = resolveConfirmDialog;
        resolveConfirmDialog = null;
        confirmDialogOverlay.hidden = true;
        resolve(result);
        confirmDialogReturnFocus?.focus?.();
    }

    confirmDialogConfirm.addEventListener('click', () => closeConfirmDialog('confirm'));
    confirmDialogSecondary.addEventListener('click', () => closeConfirmDialog('secondary'));
    confirmDialogCancel.addEventListener('click', () => closeConfirmDialog(null));
    confirmDialogOverlay.addEventListener('click', event => {
        if (event.target === confirmDialogOverlay) closeConfirmDialog(null);
    });
    confirmDialogOverlay.addEventListener('keydown', event => {
        if (event.key === 'Escape') { event.preventDefault(); closeConfirmDialog(null); }
        if (event.key === 'Tab') {
            const focusable = [confirmDialogCancel, ...(confirmDialogSecondary.hidden ? [] : [confirmDialogSecondary]), confirmDialogConfirm];
            const first = focusable[0];
            const last = focusable[focusable.length - 1];
            if (event.shiftKey && document.activeElement === first) {
                event.preventDefault(); last.focus();
            } else if (!event.shiftKey && document.activeElement === last) {
                event.preventDefault(); first.focus();
            }
        }
    });

    // Local feed URL configuration only; the backend does not import external iCal feeds.
    const ICAL_FEEDS_KEY = 'bbdemo-ical-feeds';
    let activeGuestBooking = null;
    let otaRecords = [];

    let currentSortColumn = 'checkInDate';
    let currentSortDirection = 'desc';

    // Tab switching logic
    tabBtns.forEach(btn => {
        btn.addEventListener('click', () => {
            activateTab(btn.dataset.tab);
        });
    });
    const oooDialog = document.getElementById('ooo-dialog');
    const oooForm = document.getElementById('ooo-form');
    document.getElementById('quick-ooo-btn')?.addEventListener('click', () => oooDialog?.showModal());
    document.getElementById('ooo-cancel')?.addEventListener('click', () => oooDialog?.close());

    function activateTab(tabName) {
        clearPlannerGhosts();
        const targetId = `tab-${tabName}`;
        const targetTab = document.getElementById(targetId);
        if (!targetTab) return;

        tabBtns.forEach(btn => {
            const selected = btn.dataset.tab === tabName;
            btn.classList.toggle('active', selected);
            btn.setAttribute('aria-selected', String(selected));
        });
        tabPanes.forEach(pane => {
            const selected = pane.id === targetId;
            pane.classList.toggle('active', selected);
            // Explicitly override legacy inline display:none as well as .tab-pane CSS.
            pane.style.display = selected ? 'block' : 'none';
            pane.hidden = !selected;
        });

        if (tabName === 'checkin') loadCheckinBookings();
        if (tabName === 'ota') loadOtaBlocks();
    }

    function showPanelMessage(element, message, kind = 'error') {
        if (!element) return;
        element.textContent = message || '';
        element.classList.toggle('error-banner', kind === 'error');
        element.style.display = message ? 'block' : 'none';
        if (kind === 'success') {
            element.style.color = '#d9f2dc';
            element.style.background = '#1d2a20';
            element.style.border = '1px solid #426b49';
        } else if (kind === 'loading') {
            element.style.color = '#eee9e2';
            element.style.background = '#202426';
            element.style.border = '1px solid #414749';
        } else {
            element.style.color = '';
            element.style.background = '';
            element.style.border = '';
        }
    }

    async function loadCheckinBookings() {
        showPanelMessage(checkinFeedback, 'Caricamento prenotazioni e dati ospiti…', 'loading');
        try {
            const bookingsResponse = await fetch(`${API_BASE_URL}/bookings`);
            if (!bookingsResponse.ok) throw new Error(await readApiError(bookingsResponse));
            const bookings = await bookingsResponse.json();
            allBookings = (Array.isArray(bookings) ? bookings : []).filter(b => String(b.status || '').toUpperCase() !== 'CANCELLED');
            const guestsByCode = new Map();
            await Promise.all(allBookings.map(async booking => {
                const code = bookingCode(booking);
                if (!code) return;
                const response = await fetch(`${API_BASE_URL}/bookings/${encodeURIComponent(code)}/guests`);
                if (!response.ok) throw new Error(`Ospiti ${code}: ${await readApiError(response)}`);
                const guests = await response.json();
                guestsByCode.set(code, Array.isArray(guests) ? guests : []);
                if (checkinStatusOverrides.has(code)) booking.checkinStatus = checkinStatusOverrides.get(code);
            }));
            bookingGuestsByCode = guestsByCode;
            checkinEntries = [...allBookings];
            renderCheckinTab();
            showPanelMessage(checkinFeedback, `Dati aggiornati: ${allBookings.length} prenotazioni e relativi ospiti.`, 'success');
        } catch (error) {
            showPanelMessage(checkinFeedback, `Impossibile caricare i dati check-in: ${error.message}`);
            if (checkinTbody) checkinTbody.innerHTML = '<tr><td colspan="8" style="text-align:center; color:#f0a0a0; padding:20px;">Dati non disponibili. Riprova aprendo di nuovo la scheda.</td></tr>';
        }
    }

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
            if (otaRoomSelect) otaRoomSelect.innerHTML = '';
            if (icalRoomSelect) icalRoomSelect.innerHTML = '';
            if (oooRoom) oooRoom.innerHTML = '';
            const manualRoomSelect = manualForm?.elements.roomId; if (manualRoomSelect) manualRoomSelect.innerHTML = '<option value="0">Da assegnare</option>';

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

                if (oooRoom) { const option = document.createElement('option'); option.value = String(id); option.textContent = name; oooRoom.appendChild(option); }
                if (manualRoomSelect) { const option = document.createElement('option'); option.value = String(id); option.textContent = name; manualRoomSelect.appendChild(option); }
                if (otaRoomSelect) {
                    const optOta = document.createElement('option');
                    optOta.value = String(id);
                    optOta.textContent = name;
                    otaRoomSelect.appendChild(optOta);
                }
                if (icalRoomSelect) {
                    const optIcal = document.createElement('option');
                    optIcal.value = String(id);
                    optIcal.textContent = name;
                    icalRoomSelect.appendChild(optIcal);
                }
            });
            renderIcalFeeds();
            renderPricingRoomCards();

            const currentYear = new Date().getFullYear();
            if (kpiYear) {
                const selectedYear = kpiYear.value;
                kpiYear.innerHTML = '';
                const bookingYears = allBookings.map(b => Number(String(b.checkInDate ?? b.check_in_date ?? '').slice(0, 4))).filter(Number.isInteger);
                const firstYear = Math.min(currentYear - 5, ...bookingYears);
                for (let year = firstYear; year <= currentYear + 5; year++) {
                    const option = document.createElement('option');
                    option.value = String(year); option.textContent = String(year);
                    kpiYear.appendChild(option);
                }
                kpiYear.value = [...kpiYear.options].some(option => option.value === selectedYear) ? selectedYear : String(currentYear);
            }
            if (kpiMonth && !kpiMonth.value) kpiMonth.value = `${currentYear}-${String(new Date().getMonth() + 1).padStart(2, '0')}`;
            if (kpiFromDate && !kpiFromDate.value) kpiFromDate.value = `${currentYear}-${String(new Date().getMonth() + 1).padStart(2, '0')}-01`;
            if (kpiToDate && !kpiToDate.value) kpiToDate.value = new Date().toISOString().slice(0, 10);
            if (plannerStartDate && !plannerStartDate.value) plannerStartDate.value = new Date().toISOString().slice(0, 10);

            loadingState.style.display = 'none';
            dashboardContent.style.display = 'block';
            renderDashboard();
            // Build dailyRatesMap for planner free-slot prices
            buildDailyRatesMap();
            renderKpis();
            renderPlanner();
            loadOtaBlocks().then(() => { buildDailyRatesMap(); renderPlanner(); });

            // Initialize default date for alloggiati if empty
            if (alloggiatiDate && !alloggiatiDate.value) {
                alloggiatiDate.value = new Date().toISOString().split('T')[0];
            }
            if (otaStartDate && !otaStartDate.value) {
                otaStartDate.value = new Date().toISOString().split('T')[0];
            }
            if (otaEndDate && !otaEndDate.value) {
                const tomorrow = new Date();
                tomorrow.setDate(tomorrow.getDate() + 3);
                otaEndDate.value = tomorrow.toISOString().split('T')[0];
            }

        } catch (error) {
            loadingState.style.display = 'none';
            errorMessage.textContent = `Impossibile connettersi al server (${error.message}). Assicurati che il backend Java sia in esecuzione su http://localhost:8000.`;
            errorState.style.display = 'block';
        }
    }

    function formatCurrency(amount) {
        return new Intl.NumberFormat('it-IT', { style: 'currency', currency: 'EUR' }).format(amount || 0);
    }

    function isoDay(value) {
        const [year, month, day] = String(value || '').split('-').map(Number);
        return year && month && day ? Date.UTC(year, month - 1, day) : NaN;
    }
    function addIsoDays(value, days) {
        const timestamp = isoDay(value);
        if (!Number.isFinite(timestamp)) return '';
        const date = new Date(timestamp + Number(days) * 86400000);
        return `${date.getUTCFullYear()}-${String(date.getUTCMonth() + 1).padStart(2, '0')}-${String(date.getUTCDate()).padStart(2, '0')}`;
    }
    function isoDaysBetween(start, end) {
        return Math.round((isoDay(end) - isoDay(start)) / 86400000);
    }
    function getKpiPeriod() {
        const mode = kpiPeriodMode?.value || 'month';
        let from, lastDay;
        if (mode === 'range') {
            from = kpiFromDate?.value;
            const to = kpiToDate?.value;
            if (!from || !to || to < from) return null;
            return { from, toExclusive: addIsoDays(to, 1), days: isoDaysBetween(from, to) + 1, label: `${formatDate(from)} – ${formatDate(to)}` };
        }
        if (mode === 'year') {
            const year = Number(kpiYear?.value);
            if (!Number.isInteger(year)) return null;
            from = `${year}-01-01`;
            lastDay = `${year + 1}-01-01`;
            return { from, toExclusive: lastDay, days: isoDaysBetween(from, lastDay), label: String(year) };
        }
        const monthValue = kpiMonth?.value;
        if (!/^\d{4}-\d{2}$/.test(monthValue || '')) return null;
        const [year, month] = monthValue.split('-').map(Number);
        from = `${year}-${String(month).padStart(2, '0')}-01`;
        lastDay = month === 12 ? `${year + 1}-01-01` : `${year}-${String(month + 1).padStart(2, '0')}-01`;
        return { from, toExclusive: lastDay, days: isoDaysBetween(from, lastDay), label: new Date(Date.UTC(year, month - 1, 1)).toLocaleDateString('it-IT', { month: 'long', year: 'numeric', timeZone: 'UTC' }) };
    }

    function renderKpis() {
        const mode = kpiPeriodMode?.value || 'month';
        if (kpiRangeControls) kpiRangeControls.style.display = mode === 'range' ? 'flex' : 'none';
        if (kpiMonthControls) kpiMonthControls.style.display = mode === 'month' ? 'flex' : 'none';
        if (kpiYearControls) kpiYearControls.style.display = mode === 'year' ? 'flex' : 'none';
        const period = getKpiPeriod();
        if (!period) {
            if (kpiPeriodLabel) kpiPeriodLabel.textContent = 'Intervallo non valido';
            [kpiTotalBookings, kpiTotalNights, kpiTotalRevenue, kpiPending, kpiConfirmed,
                kpiAvailableRoomNights, kpiOccupancy, kpiAdr, kpiRevpar].forEach(el => { if (el) el.textContent = '—'; });
            return;
        }
        const activeBookings = allBookings.filter(booking => String(booking.status || '').toUpperCase() !== 'CANCELLED');
        const periodBookings = [];
        let nightsSold = 0;
        let revenue = 0;
        activeBookings.forEach(booking => {
            const checkIn = booking.checkInDate ?? booking.check_in_date;
            const checkOut = booking.checkOutDate ?? booking.check_out_date;
            if (!checkIn || !checkOut) return;
            const overlapStart = checkIn > period.from ? checkIn : period.from;
            const overlapEnd = checkOut < period.toExclusive ? checkOut : period.toExclusive;
            const overlapNights = isoDaysBetween(overlapStart, overlapEnd);
            if (overlapNights <= 0) return;
            periodBookings.push(booking);
            nightsSold += overlapNights;
            const stayNights = isoDaysBetween(checkIn, checkOut);
            const fullRevenue = Number(booking.totalPrice ?? booking.total_price ?? 0)
                || stayNights * Number(booking.pricePerNight ?? booking.price_per_night ?? roomsMap.get(Number(booking.roomId ?? booking.room_id))?.pricePerNight ?? 0);
            revenue += stayNights > 0 ? fullRevenue * overlapNights / stayNights : 0;
        });
        const activeRooms = allRooms.filter(room => !['maintenance', 'inactive', 'disabled'].includes(String(room.status || '').toLowerCase())).length;
        const availableRoomNights = activeRooms * period.days;
        const occupancy = availableRoomNights > 0 ? nightsSold / availableRoomNights * 100 : 0;
        const adr = nightsSold > 0 ? revenue / nightsSold : 0;
        const revpar = availableRoomNights > 0 ? revenue / availableRoomNights : 0;
        if (kpiTotalBookings) kpiTotalBookings.textContent = String(periodBookings.length);
        if (kpiTotalNights) kpiTotalNights.textContent = String(nightsSold);
        if (kpiTotalRevenue) kpiTotalRevenue.textContent = formatCurrency(revenue);
        if (kpiPending) kpiPending.textContent = String(periodBookings.filter(b => ['PENDING', 'PAYMENT_PENDING'].includes(String(b.status || '').toUpperCase())).length);
        if (kpiConfirmed) kpiConfirmed.textContent = String(periodBookings.filter(b => String(b.status || '').toUpperCase() === 'CONFIRMED').length);
        if (kpiAvailableRoomNights) kpiAvailableRoomNights.textContent = String(availableRoomNights);
        if (kpiOccupancy) kpiOccupancy.textContent = `${occupancy.toFixed(1)}%`;
        if (kpiAdr) kpiAdr.textContent = formatCurrency(adr);
        if (kpiRevpar) kpiRevpar.textContent = formatCurrency(revpar);
        if (kpiPeriodLabel) kpiPeriodLabel.textContent = `Periodo: ${period.label}`;
        renderKpiChart(period, activeBookings, activeRooms);
        renderRoomPricing();
    }

    function renderKpiChart(period, bookings, activeRooms) {
        const canvas = document.getElementById('kpi-chart'); if (!canvas) return;
        const ctx = canvas.getContext('2d'), days = Math.min(period.days, 31), points = [];
        for (let i = 0; i < days; i++) {
            const date = addIsoDays(period.from, i); if (date >= period.toExclusive) break;
            let sold = 0, revenue = 0;
            bookings.forEach(b => {
                const ci = b.checkInDate ?? b.check_in_date, co = b.checkOutDate ?? b.check_out_date;
                if (ci <= date && co > date) {
                    sold++;
                    const nights = isoDaysBetween(ci, co);
                    const total = Number(b.totalPrice ?? b.total_price ?? 0);
                    const hasNightlyPrice = b.pricePerNight != null || b.price_per_night != null;
                    const nightly = Number(b.pricePerNight ?? b.price_per_night ?? 0);
                    revenue += hasNightlyPrice ? nightly : (nights > 0 ? total / nights : 0);
                }
            });
            points.push({ date, occupancy: activeRooms ? sold / activeRooms * 100 : 0,
                adr: sold ? revenue / sold : 0, revpar: activeRooms ? revenue / activeRooms : 0 });
        }
        const dpr = window.devicePixelRatio || 1, w = canvas.clientWidth || 700, h = 260;
        canvas.width = w * dpr; canvas.height = h * dpr; ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
        const left = 48, right = w - 48, top = 35, bottom = h - 35;
        const euroMax = Math.max(1, ...points.map(p => Math.max(p.adr, p.revpar))) * 1.15;
        const xAt = i => points.length < 2 ? (left + right) / 2 : left + i * (right - left) / (points.length - 1);
        const yAt = (v, max) => bottom - (v / max) * (bottom - top);
        ctx.clearRect(0, 0, w, h); ctx.font = '11px sans-serif'; ctx.textBaseline = 'middle';
        for (let tick = 0; tick <= 4; tick++) {
            const fraction = tick / 4, y = bottom - fraction * (bottom - top);
            ctx.strokeStyle = '#ffffff20'; ctx.lineWidth = 1; ctx.beginPath(); ctx.moveTo(left, y); ctx.lineTo(right, y); ctx.stroke();
            ctx.fillStyle = '#c4b8ac'; ctx.textAlign = 'right'; ctx.fillText(`${Math.round(fraction * 100)}%`, left - 8, y);
            ctx.textAlign = 'left'; ctx.fillText(formatCurrency(euroMax * fraction), right + 8, y);
        }
        ctx.strokeStyle = '#85898a'; ctx.beginPath(); ctx.moveTo(left, top); ctx.lineTo(left, bottom); ctx.lineTo(right, bottom); ctx.lineTo(right, top); ctx.stroke();
        points.forEach((p, i) => {
            if (points.length <= 14 || i % Math.ceil(points.length / 10) === 0 || i === points.length - 1) {
                ctx.fillStyle = '#c4b8ac'; ctx.textAlign = 'center'; ctx.fillText(p.date.slice(5), xAt(i), bottom + 17);
            }
        });
        const series = [
            { key: 'occupancy', color: '#d49a68', max: 100 },
            { key: 'adr', color: '#68c38c', max: euroMax },
            { key: 'revpar', color: '#82a9e8', max: euroMax }
        ];
        series.forEach(s => {
            ctx.strokeStyle = s.color; ctx.lineWidth = 2; ctx.beginPath();
            points.forEach((p, i) => { const x = xAt(i), y = yAt(p[s.key], s.max); i ? ctx.lineTo(x, y) : ctx.moveTo(x, y); }); ctx.stroke();
            points.forEach((p, i) => { ctx.beginPath(); ctx.arc(xAt(i), yAt(p[s.key], s.max), 3, 0, Math.PI * 2); ctx.fillStyle = s.color; ctx.fill(); });
        });
        ctx.font = '12px sans-serif'; ctx.textAlign = 'left';
        [['Occupazione (%)', '#d49a68'], ['ADR (€)', '#68c38c'], ['RevPAR (€)', '#82a9e8']].forEach(([label, color], i) => {
            const x = left + i * 135; ctx.fillStyle = color; ctx.fillRect(x, 9, 10, 10); ctx.fillStyle = '#eee9e2'; ctx.fillText(label, x + 15, 17);
        });
        const tooltip = document.getElementById('kpi-chart-tooltip');
        canvas._chartState = { points, xAt, left, right, top, bottom, yAt, euroMax };
        if (tooltip && !canvas._tooltipBound) {
            canvas._tooltipBound = true;
            canvas.addEventListener('mousemove', event => {
                const state = canvas._chartState; if (!state?.points.length) return;
                const rect = canvas.getBoundingClientRect(), x = event.clientX - rect.left;
                const index = Math.max(0, Math.min(state.points.length - 1, Math.round((x - state.left) / Math.max(1, state.right - state.left) * Math.max(0, state.points.length - 1))));
                const p = state.points[index]; tooltip.hidden = false;
                tooltip.innerHTML = `<strong>${formatDate(p.date)}</strong><br>Occupazione: ${p.occupancy.toFixed(1)}%<br>ADR: ${formatCurrency(p.adr)}<br>RevPAR: ${formatCurrency(p.revpar)}`;
                tooltip.style.left = `${Math.min(rect.width - 190, Math.max(4, x + 12))}px`;
                tooltip.style.top = `${Math.max(4, event.clientY - rect.top - 45)}px`;
            });
            canvas.addEventListener('mouseleave', () => { tooltip.hidden = true; });
        }
    }

    function renderRoomPricing() {
        // Pricing UI now lives in the unified "Gestione Tariffe" panel
    }

    function escapeHtml(value) {
        return String(value ?? '').replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
    }

    function sourceInfo(sourceValue) {
        const source = String(sourceValue || 'DIRECT').trim().toUpperCase();
        if (source === 'BOOKING' || source === 'BOOKING.COM') return { label: 'Booking.com', className: 'status-confirmed' };
        if (source === 'AIRBNB' || source === 'ICAL') return { label: source === 'ICAL' ? 'iCal' : 'Airbnb', className: 'status-confirmed' };
        if (source === 'EMAIL') return { label: 'Email', className: 'status-pending' };
        if (source === 'TELEFONO' || source === 'PHONE') return { label: 'Telefono', className: 'status-pending' };
        if (source === 'DIRECT' || source === 'SITO') return { label: 'Sito Diretto', className: 'status-pending' };
        return { label: source, className: 'status-pending' };
    }

    async function readApiError(response) {
        try {
            const payload = await response.json();
            return payload.error || payload.message || `HTTP ${response.status}`;
        } catch (_) {
            return `HTTP ${response.status}`;
        }
    }

    function statusInfo(status) {
        const value = String(status || 'PENDING').toUpperCase();
        const known = { PENDING: ['In attesa', 'pending'], PAYMENT_PENDING: ['In attesa di pagamento', 'payment-pending'], CONFIRMED: ['Confermato / Pagato', 'confirmed'], CANCELLED: ['Annullata', 'cancelled'] };
        const [label, css] = known[value] || known.PENDING;
        return `<span class="booking-status status-${css}">${label}</span>`;
    }

    function bookingCode(b) { return b.bookingCode ?? b.code ?? ''; }

    function checkinStatusOf(booking) {
        const code = bookingCode(booking);
        return checkinStatusOverrides.get(code) || booking.checkinStatus || booking.checkin_status || 'NOT_CHECKED_IN';
    }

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
        if (!Number(roomId)) return 'Non assegnata';
        const room = roomsMap.get(Number(roomId));
        return room ? room.name : `Camera #${roomId}`;
    }

    // Build a map of daily rates keyed by "roomId-date" for O(1) lookup in the planner
    function buildDailyRatesMap() {
        dailyRatesMap.clear();
        for (const rate of (ratesCache || [])) {
            const roomId = Number(rate.roomId ?? rate.room_id);
            const date = rate.date || '';
            const price = Number(rate.price);
            if (roomId && date && Number.isFinite(price)) {
                dailyRatesMap.set(`${roomId}-${date}`, price);
            }
        }
    }

    // Get the nightly price for a room/date: daily rate if set, otherwise base price
    function getSlotPrice(roomId, date) {
        const key = `${roomId}-${date}`;
        if (dailyRatesMap.has(key)) return dailyRatesMap.get(key);
        const room = roomsMap.get(roomId);
        return room ? (room.pricePerNight ?? 0) : 0;
    }

    // Check if a planner slot is occupied by any booking or OOO block
    function isSlotOccupied(roomId, date, start, days) {
        const dateNum = Number(date);
        const plannerEnd = Number(addIsoDays(start, days));
        // Check bookings
        for (const b of allBookings) {
            if (String(b.status || '').toUpperCase() === 'CANCELLED') continue;
            if (Number(b.roomId ?? b.room_id ?? 0) !== roomId) continue;
            const ci = Number(b.checkInDate ?? b.check_in_date ?? '');
            const co = Number(b.checkOutDate ?? b.check_out_date ?? '');
            if (co > dateNum && ci < dateNum) return true;
        }
        // Check OOO blocks
        for (const block of (otaRecords || [])) {
            if (block.source !== 'OUT_OF_ORDER') continue;
            if (Number(block.roomId) !== roomId) continue;
            const bi = Number(block.checkIn || '');
            const bo = Number(block.checkOut || '');
            if (bo > dateNum && bi < dateNum) return true;
        }
        return false;
    }

    function cleanContact(value) {
        const cleaned = String(value ?? '').trim().replace(/\s+/g, ' ');
        return ['', '-', 'n/a', 'na', 'null', 'undefined', 'non disponibile'].includes(cleaned.toLowerCase()) ? '' : cleaned;
    }

    function bookingGuestDisplay(booking) {
        const first = cleanContact(booking.guestNome ?? booking.nome);
        const last = cleanContact(booking.guestCognome ?? booking.cognome);
        if (!first && !last) return 'Ospite';
        if (!first) return last;
        if (first.toLocaleLowerCase('it') === 'ota' && last.toLocaleLowerCase('it') === 'ota') return 'Ospite OTA';
        if (!last || first.toLocaleLowerCase('it') === last.toLocaleLowerCase('it')) return first;
        if (first.toLocaleLowerCase('it').endsWith(` ${last.toLocaleLowerCase('it')}`)) return first;
        return `${first} ${last}`;
    }

    function bookingNeedsCompletion(booking) {
        const first = cleanContact(booking.guestNome ?? booking.nome);
        const last = cleanContact(booking.guestCognome ?? booking.cognome);
        const realName = Boolean(first && !/^ospite(?: ota)?$/i.test(first) && !/^ota$/i.test(first)
            && last.toLowerCase() !== 'ota');
        const phone = cleanContact(booking.guestTelefono ?? booking.telefono);
        const email = displayableBookingEmail(booking);
        return !realName || !phone || !email;
    }

    function completionBadge(booking) {
        if (!bookingNeedsCompletion(booking)) return '';
        const label = String(booking.source || '').toUpperCase() === 'ICAL' ? 'iCal · Da completare' : 'Da completare';
        return `<span class="booking-status status-pending" style="display:inline-block; margin:5px 0 0; font-size:.72rem;">${label}</span>`;
    }

    function bookingRoomDisplay(booking) {
        const roomId = booking.roomId ?? booking.room_id;
        if (!Number(roomId)) return 'Non assegnata';
        const mapped = roomsMap.get(Number(roomId))?.name;
        if (mapped) return mapped;
        const raw = cleanContact(booking.roomValue ?? booking.room_value);
        if (raw && !/^[a-z0-9]+(?:[-_][a-z0-9]+)*$/i.test(raw)) return raw;
        if (raw) return `Camera ${raw.replace(/[-_]+/g, ' ').replace(/\b\w/g, letter => letter.toUpperCase())}`;
        return getBookingRoomInfo(roomId);
    }

    function displayableBookingEmail(booking) {
        const email = cleanContact(booking.guestEmail ?? booking.email);
        if (!email || /@example\.invalid$/i.test(email) || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) return '';
        return email;
    }

    function renderDashboard() {
        const searchText = searchInput.value.trim().toLowerCase();
        const selectedRoomId = roomFilter.value;
        const selectedStatus = bookingStatusFilter?.value || '';
        const selectedChannel = bookingChannelFilter?.value || '';
        const selectedPeriod = bookingPeriodFilter?.value || '';
        const plannerPeriodStart = plannerStartDate?.value || '';
        const plannerPeriodDays = Number(plannerDayCount?.value || 0);
        const plannerPeriodEnd = plannerPeriodStart && plannerPeriodDays > 0
            ? addIsoDays(plannerPeriodStart, plannerPeriodDays) : '';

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
            const status = String(b.status || 'PENDING').toUpperCase();
            const normalizedStatus = status === 'CANCELED' ? 'CANCELLED' : status;
            const matchesStatus = !selectedStatus || normalizedStatus === selectedStatus;
            const source = String(b.source ?? b.source_channel ?? 'DIRECT').trim().toUpperCase().replaceAll(' ', '');
            const isOta = ['BOOKING', 'BOOKING.COM', 'AIRBNB', 'ICAL'].includes(source);
            const matchesChannel = !selectedChannel || (selectedChannel === 'OTA' ? isOta : source === selectedChannel);
            const checkIn = b.checkInDate ?? b.check_in_date ?? '';
            const checkOut = b.checkOutDate ?? b.check_out_date ?? '';
            const matchesPeriod = selectedPeriod !== 'planner' || Boolean(plannerPeriodStart && plannerPeriodEnd && checkIn && checkOut
                && checkIn < plannerPeriodEnd && checkOut > plannerPeriodStart);

            return matchesText && matchesRoom && matchesStatus && matchesChannel && matchesPeriod;
        });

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
                const guestName = bookingGuestDisplay(b);
                const channel = sourceInfo(b.source ?? b.source_channel);
                const checkIn = formatDate(b.checkInDate ?? b.check_in_date);
                const checkOut = formatDate(b.checkOutDate ?? b.check_out_date);
                const nights = b.nights ?? 0;
                
                const price = Number(b.totalPrice ?? b.total_price ?? 0);

                tr.innerHTML = `
                    <td><strong>${code}</strong></td>
                    <td>${roomName}</td>
                    <td>${escapeHtml(guestName)}<br><span class="booking-status ${channel.className}" style="display:inline-block; margin-top:5px;">${escapeHtml(channel.label)}</span>${completionBadge(b)}</td>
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

    function renderPlanner() {
        if (!plannerRoot || !plannerStartDate) return;
        clearPlannerGhosts();
        const start = plannerStartDate.value;
        const days = Number(plannerDayCount?.value || 14);
        if (!start || !Number.isInteger(days) || days < 1) return;
        const columns = `180px repeat(${days}, minmax(136px, 1fr))`;
        const wrapper = document.createElement('div');
        wrapper.className = 'planner-grid';
        wrapper.style.minWidth = `${180 + days * 136}px`;
        wrapper.style.setProperty('--planner-days', days);
        const header = document.createElement('div');
        header.className = 'planner-header';
        header.style.gridTemplateColumns = columns;
        const roomHeading = document.createElement('div');
        roomHeading.className = 'planner-room-head';
        roomHeading.textContent = 'Camera';
        header.appendChild(roomHeading);
        for (let index = 0; index < days; index++) {
            const date = addIsoDays(start, index);
            const [year, month, day] = date.split('-').map(Number);
            const jsDate = new Date(Date.UTC(year, month - 1, day));
            const cell = document.createElement('div');
            cell.className = `planner-day-head${[0, 6].includes(jsDate.getUTCDay()) ? ' weekend' : ''}`;
            cell.textContent = jsDate.toLocaleDateString('it-IT', { weekday: 'short', day: '2-digit', month: '2-digit', timeZone: 'UTC' });
            cell.title = date;
            header.appendChild(cell);
        }
        wrapper.appendChild(header);

        const plannerRows = allRooms.map(room => ({ roomId: Number(room.roomId ?? room.id), name: room.roomName ?? room.name ?? room.roomCode }));
        plannerRows.push({ roomId: 0, name: 'Non assegnata' });
        plannerRows.forEach(({ roomId, name: roomLabel }) => {
            const row = document.createElement('div');
            row.className = 'planner-row';
            row.style.gridTemplateColumns = columns;
            row.style.setProperty('--planner-days', days);
            const roomName = document.createElement('div');
            roomName.className = 'planner-room-name';
            roomName.textContent = roomLabel || `Camera ${roomId}`;
            row.appendChild(roomName);
            for (let index = 0; index < days; index++) {
                const date = addIsoDays(start, index);
                const [year, month, day] = date.split('-').map(Number);
                const slot = document.createElement('div');
                const weekday = new Date(Date.UTC(year, month - 1, day)).getUTCDay();
                slot.className = `planner-slot${[0, 6].includes(weekday) ? ' weekend' : ''}`;
                slot.dataset.date = date;
                slot.style.gridColumn = String(index + 2);
                slot.title = `${roomName.textContent} · ${formatDate(date)}`;

                // For FREE slots: show price and allow edit/reset
                if (roomId > 0 && !isSlotOccupied(roomId, date, start, days)) {
                    const price = getSlotPrice(roomId, date);
                    const hasCustomRate = dailyRatesMap.has(`${roomId}-${date}`);
                    slot.classList.add('planner-slot-free');
                    slot.innerHTML = `<div class="planner-slot-price">${formatCurrency(price)}${hasCustomRate ? ' <span class="planner-slot-custom" title="Tariffa personalizzata">*</span>' : ''}</div><div class="planner-slot-actions"><button class="planner-slot-edit" title="Modifica prezzo" type="button">✏️</button><button class="planner-slot-reset" title="Reset al prezzo base (${(roomsMap.get(roomId)?.pricePerNight ?? 0).toFixed(2)} €)" type="button">↺</button></div>`;

                    slot.querySelector('.planner-slot-edit').addEventListener('click', (e) => {
                        e.stopPropagation();
                        const current = prompt(`Prezzo attuale per ${roomName.textContent} il ${formatDate(date)}:`, price.toFixed(2));
                        if (current === null) return;
                        const newPrice = parseFloat(current);
                        if (isNaN(newPrice) || newPrice < 0) { showPanelMessage(plannerFeedback, 'Prezzo non valido.', 'error'); return; }
                        fetch(`${API_BASE_URL}/daily-rates`, {
                            method: 'PUT',
                            headers: { 'Content-Type': 'application/json' },
                            body: JSON.stringify({ roomId, date, price: newPrice })
                        }).then(async res => {
                            if (!res.ok) throw new Error(await readApiError(res));
                            showPanelMessage(plannerFeedback, `Prezzo impostato a ${formatCurrency(newPrice)} per il ${formatDate(date)}.`, 'success');
                            buildDailyRatesMap(); renderPlanner();
                        }).catch(err => showPanelMessage(plannerFeedback, `Aggiornamento prezzo non riuscito: ${err.message}`, 'error'));
                    });

                    slot.querySelector('.planner-slot-reset').addEventListener('click', (e) => {
                        e.stopPropagation();
                        const basePrice = roomsMap.get(roomId)?.pricePerNight ?? 0;
                        fetch(`${API_BASE_URL}/daily-rates`, {
                            method: 'DELETE',
                            headers: { 'Content-Type': 'application/json' },
                            body: JSON.stringify({ roomId, date })
                        }).then(async res => {
                            if (!res.ok) throw new Error(await readApiError(res));
                            showPanelMessage(plannerFeedback, `Prezzo resettato a ${formatCurrency(basePrice)} (prezzo base) per il ${formatDate(date)}.`, 'success');
                            buildDailyRatesMap(); renderPlanner();
                        }).catch(err => showPanelMessage(plannerFeedback, `Reset prezzo non riuscito: ${err.message}`, 'error'));
                    });
                }
                row.appendChild(slot);
            }
            let plannerGhost = null;
            row.addEventListener('dragover', event => {
                const bounds = row.getBoundingClientRect();
                if (event.clientX < bounds.left + 180) { plannerGhost?.remove(); plannerGhost = null; return; }
                event.preventDefault();
                const code = event.dataTransfer?.getData('text/plain') || activePlannerDrag?.code;
                const booking = allBookings.find(item => bookingCode(item) === code);
                if (!booking) { plannerGhost?.remove(); plannerGhost = null; return; }
                const startDate = booking.checkInDate ?? booking.check_in_date, endDate = booking.checkOutDate ?? booking.check_out_date;
                const oldNights = isoDaysBetween(startDate, endDate), width = bounds.width - 180;
                if (oldNights < 1 || width <= 0) return;
                const dayIndex = Math.max(0, Math.min(days - 1, Math.floor((event.clientX - bounds.left - 180) / (width / days))));
                const operation = event.dataTransfer?.getData('application/x-planner-operation') || activePlannerDrag?.operation || 'move';
                let ghostStart = operation === 'move' ? addIsoDays(start, dayIndex) : startDate;
                let ghostEnd = operation === 'move' ? addIsoDays(ghostStart, oldNights) : endDate;
                if (operation === 'resize-left') ghostStart = addIsoDays(start, dayIndex);
                if (operation === 'resize-right') ghostEnd = addIsoDays(start, dayIndex + 1);
                const ghostNights = isoDaysBetween(ghostStart, ghostEnd);
                if (ghostNights < 1) { ghostStart = startDate; ghostEnd = endDate; }
                const first = Math.max(0, isoDaysBetween(start, ghostStart)), last = Math.min(days, isoDaysBetween(start, ghostEnd));
                const overlapsBooking = allBookings.some(other => bookingCode(other) !== code && String(other.status || '').toUpperCase() !== 'CANCELLED'
                    && Number(other.roomId ?? other.room_id ?? 0) === roomId
                    && (other.checkInDate ?? other.check_in_date) < ghostEnd && (other.checkOutDate ?? other.check_out_date) > ghostStart);
                const overlapsBlock = (otaRecords || []).some(block => Number(block.roomId) === roomId && block.source === 'OUT_OF_ORDER'
                    && block.checkIn < ghostEnd && block.checkOut > ghostStart);
                if (!plannerGhost) { plannerGhost = document.createElement('div'); plannerGhost.className = 'planner-ghost'; plannerGhost.setAttribute('aria-hidden', 'true'); row.appendChild(plannerGhost); }
                plannerGhost.style.left = `calc(180px + (100% - 180px) * ${first / days})`;
                plannerGhost.style.width = `calc((100% - 180px) * ${Math.max(1, last - first) / days})`;
                plannerGhost.classList.toggle('invalid', roomId < 0 || last <= first || overlapsBooking || overlapsBlock || ghostNights < 1);
            });
            row.addEventListener('dragleave', event => {
                if (!row.contains(event.relatedTarget)) { plannerGhost?.remove(); plannerGhost = null; }
            });
            row.addEventListener('dragend', () => { plannerGhost?.remove(); plannerGhost = null; });
            row.addEventListener('drop', async event => {
                event.preventDefault();
                const code = event.dataTransfer?.getData('text/plain') || activePlannerDrag?.code;
                const operation = event.dataTransfer?.getData('application/x-planner-operation') || activePlannerDrag?.operation || 'move';
                plannerGhost?.remove(); plannerGhost = null;
                if (!code) return;
                const bounds = row.getBoundingClientRect();
                const dayAreaWidth = bounds.width - 180;
                if (event.clientX < bounds.left + 180 || dayAreaWidth <= 0) return;
                const widthPerDay = dayAreaWidth / days;
                const index = Math.max(0, Math.min(days - 1, Math.floor((event.clientX - bounds.left - 180) / widthPerDay)));
                if (operation === 'move') await moveBookingOnPlanner(code, roomId, addIsoDays(start, index));
                else {
                    const booking = allBookings.find(item => bookingCode(item) === code);
                    if (!booking) return;
                    const oldIn = booking.checkInDate ?? booking.check_in_date, oldOut = booking.checkOutDate ?? booking.check_out_date;
                    const nextIn = operation === 'resize-left' ? addIsoDays(start, index) : oldIn;
                    const nextOut = operation === 'resize-right' ? addIsoDays(start, index + 1) : oldOut;
                    await resizeBookingOnPlanner(booking, nextIn, nextOut);
                }
            });

            allBookings.filter(booking => {
                if (String(booking.status || '').toUpperCase() === 'CANCELLED') return false;
                if (Number(booking.roomId ?? booking.room_id ?? 0) !== roomId) return false;
                const checkIn = booking.checkInDate ?? booking.check_in_date;
                const checkOut = booking.checkOutDate ?? booking.check_out_date;
                return checkIn && checkOut && checkIn < addIsoDays(start, days) && checkOut > start;
            }).forEach(booking => {
                const checkIn = booking.checkInDate ?? booking.check_in_date;
                const checkOut = booking.checkOutDate ?? booking.check_out_date;
                const first = Math.max(0, isoDaysBetween(start, checkIn));
                const lastExclusive = Math.min(days, isoDaysBetween(start, checkOut));
                const span = lastExclusive - first;
                if (span < 1) return;
                const source = String(booking.source || 'DIRECT').toUpperCase();
                const sourceClass = source === 'BOOKING' ? 'source-booking' : source === 'AIRBNB' || source === 'ICAL' ? 'source-airbnb' : 'source-direct';
                const status = String(booking.status || 'CONFIRMED').toUpperCase().toLowerCase().replaceAll('_', '-');
                const guestName = bookingGuestDisplay(booking);
                const guestCount = Math.max(1, Number(booking.guests ?? 1));
                const channel = sourceInfo(source);
                const statusLabels = { PENDING: 'In attesa', PAYMENT_PENDING: 'Pagamento pendente', CONFIRMED: 'Confermata' };
                const statusLabel = statusLabels[String(booking.status || 'CONFIRMED').toUpperCase()] || 'Attiva';
                const block = document.createElement('div');
                block.className = `planner-booking ${sourceClass} state-${status}`;
                block.style.gridColumn = `${first + 2} / span ${span}`;
                block.style.gridRow = '1';
                block.draggable = true;
                block.tabIndex = 0;
                block.setAttribute('role', 'button');
                block.setAttribute('aria-label', `Prenotazione ${bookingCode(booking)}, ${sourceInfo(source).label}, ${formatDate(checkIn)} - ${formatDate(checkOut)}. Trascina per spostare.`);
                block.title = `${bookingCode(booking)} · ${guestName} · ${channel.label} · ${statusLabel} · ${formatDate(checkIn)} – ${formatDate(checkOut)} · trascina per spostare`;
                block.innerHTML = `<div class="planner-booking-head"><span class="planner-booking-code">${escapeHtml(bookingCode(booking))}</span><span class="planner-state-indicator" aria-hidden="true"></span></div><div class="planner-booking-guest">${escapeHtml(guestName)}</div><div class="planner-booking-meta"><span class="planner-booking-tag">${guestCount} ospit${guestCount === 1 ? 'e' : 'i'}</span><span class="planner-booking-tag">${escapeHtml(channel.label)}</span><span class="planner-booking-tag">${escapeHtml(statusLabel)}</span>${bookingNeedsCompletion(booking) ? '<span class="planner-booking-tag">Da completare</span>' : ''}</div>`;
                block.addEventListener('dragstart', event => {
                    if (event.target?.classList?.contains('planner-resize-handle')) return;
                    event.dataTransfer?.setData('text/plain', bookingCode(booking));
                    event.dataTransfer?.setData('application/x-planner-operation', 'move');
                    activePlannerDrag = { code: bookingCode(booking), operation: 'move' };
                    if (event.dataTransfer) event.dataTransfer.effectAllowed = 'move';
                    block.classList.add('is-dragging');
                });
                block.addEventListener('dragend', () => { block.classList.remove('is-dragging'); activePlannerDrag = null; clearPlannerGhosts(); });
                ['left', 'right'].forEach(edge => {
                    const handle = document.createElement('span'); handle.className = `planner-resize-handle ${edge}`;
                    handle.draggable = true; handle.tabIndex = 0; handle.setAttribute('role', 'button');
                    handle.setAttribute('aria-label', `${edge === 'left' ? 'Modifica check-in' : 'Modifica check-out'} ${bookingCode(booking)}`);
                    handle.addEventListener('dragstart', event => {
                        event.stopPropagation(); event.dataTransfer?.setData('text/plain', bookingCode(booking));
                        event.dataTransfer?.setData('application/x-planner-operation', `resize-${edge}`);
                        activePlannerDrag = { code: bookingCode(booking), operation: `resize-${edge}` };
                        if (event.dataTransfer) event.dataTransfer.effectAllowed = 'move';
                    });
                    block.appendChild(handle);
                });
                block.addEventListener('click', () => openDetailModal(booking));
                block.addEventListener('keydown', event => {
                    if (event.key === 'Enter' || event.key === ' ') openDetailModal(booking);
                });
                row.appendChild(block);
            });
            (otaRecords || []).filter(block => block.source === 'OUT_OF_ORDER' && Number(block.roomId) === roomId && block.checkIn < addIsoDays(start, days) && block.checkOut > start).forEach(block => {
                const first = Math.max(0, isoDaysBetween(start, block.checkIn));
                const last = Math.min(days, isoDaysBetween(start, block.checkOut));
                if (last <= first) return;
                const badge = document.createElement('div'); badge.className = 'planner-out-of-order';
                badge.style.gridColumn = `${first + 2} / span ${last - first}`; badge.style.gridRow = '1';
                badge.textContent = 'FUORI USO · BLOCCATA'; badge.title = `Camera fuori uso ${formatDate(block.checkIn)} – ${formatDate(block.checkOut)}. Clicca per sbloccare.`;
                badge.tabIndex = 0; badge.setAttribute('role', 'button');
                badge.setAttribute('aria-label', `Sblocca camera ${roomLabel}, dal ${formatDate(block.checkIn)} al ${formatDate(block.checkOut)}`);
                const unlock = async () => {
                    const confirmed = await showConfirmDialog({ title: 'Sbloccare la camera?', message: `${roomLabel} · ${formatDate(block.checkIn)} – ${formatDate(block.checkOut)}`, confirmLabel: 'Sblocca', cancelLabel: 'Annulla' });
                    if (confirmed !== 'confirm') return;
                    try {
                        const response = await fetch(`${API_BASE_URL}/ota/${block.id}`, { method: 'DELETE' });
                        if (!response.ok) throw new Error(await readApiError(response));
                        await loadOtaBlocks(); renderPlanner();
                        showPanelMessage(plannerFeedback, 'Blocco rimosso; camera nuovamente disponibile.', 'success');
                    } catch (error) { showPanelMessage(plannerFeedback, `Sblocco non riuscito: ${error.message}`); }
                };
                badge.addEventListener('click', unlock);
                badge.addEventListener('keydown', event => { if (event.key === 'Enter' || event.key === ' ') { event.preventDefault(); unlock(); } });
                row.appendChild(badge);
            });
            wrapper.appendChild(row);
        });
        plannerRoot.replaceChildren(wrapper);
    }

    async function moveBookingOnPlanner(code, targetRoomId, targetCheckIn) {
        const booking = allBookings.find(item => bookingCode(item) === code);
        if (!booking) return;
        const oldRoomId = Number(booking.roomId ?? booking.room_id ?? 0);
        const oldCheckIn = booking.checkInDate ?? booking.check_in_date;
        const oldCheckOut = booking.checkOutDate ?? booking.check_out_date;
        const nights = isoDaysBetween(oldCheckIn, oldCheckOut);
        if (!Number.isFinite(nights) || nights < 1) {
            showPanelMessage(plannerFeedback, 'Le date della prenotazione non sono valide.');
            renderPlanner();
            return;
        }
        if (targetRoomId === oldRoomId && targetCheckIn === oldCheckIn) { renderPlanner(); return; }
        const targetCheckOut = addIsoDays(targetCheckIn, nights);
        const targetRoom = roomsMap.get(Number(targetRoomId));
        const oldPrice = Number(booking.pricePerNight ?? booking.price_per_night ?? 0);
        const newPrice = targetRoom ? Number(targetRoom.pricePerNight ?? targetRoom.price_per_night ?? oldPrice) : oldPrice;
        let keepCurrentPrice = false;
        if (targetRoom && Math.abs(oldPrice - newPrice) > 0.005) {
            const priceChoice = await showConfirmDialog({
                title: 'Prezzo differente',
                message: `Prezzo attuale della prenotazione: ${formatCurrency(oldPrice)}/notte.\nPrezzo della camera di destinazione: ${formatCurrency(newPrice)}/notte.`,
                confirmLabel: 'Aggiorna al nuovo prezzo',
                secondaryLabel: 'Mantieni il prezzo attuale',
                cancelLabel: 'Annulla spostamento'
            });
            if (priceChoice === null) { renderPlanner(); return; }
            keepCurrentPrice = priceChoice === 'secondary';
        }
        const confirmation = `Spostare ${code} su ${getBookingRoomInfo(targetRoomId)} dal ${formatDate(targetCheckIn)} al ${formatDate(targetCheckOut)} (${nights} notti)?`;
        const moveConfirmed = await showConfirmDialog({
            title: 'Conferma spostamento', message: confirmation,
            confirmLabel: 'Sposta prenotazione', cancelLabel: 'Annulla'
        });
        if (moveConfirmed !== 'confirm') { renderPlanner(); return; }
        showPanelMessage(plannerFeedback, 'Verifica disponibilità e aggiornamento prenotazione…', 'loading');
        try {
            const saveMove = allowOverCapacity => fetch(`${API_BASE_URL}/bookings/${encodeURIComponent(code)}`, {
                method: 'PUT', headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ roomId: targetRoomId, checkInDate: targetCheckIn, checkOutDate: targetCheckOut,
                    pricePerNight: keepCurrentPrice || !targetRoom ? oldPrice : newPrice,
                    allowIncompleteGuest: true,
                    ...((keepCurrentPrice || !targetRoom) ? { allowPriceOverride: true } : {}),
                    ...(allowOverCapacity ? { allowOverCapacity: true } : {}) })
            });
            let response = await saveMove(false);
            if (!response.ok) {
                const error = await readApiError(response);
                const isCapacityError = /può ospitare al massimo|capienza massima/i.test(error);
                if (!isCapacityError || await showConfirmDialog({
                    title: 'Capienza massima superata', message: `${error}\n\nVuoi procedere comunque?`,
                    confirmLabel: 'Procedi comunque', cancelLabel: 'Annulla'
                }) !== 'confirm') throw new Error(error);
                response = await saveMove(true);
            }
            if (!response.ok) throw new Error(await readApiError(response));
            const updated = await response.json();
            allBookings = allBookings.map(item => bookingCode(item) === code ? updated : item);
            checkinEntries = checkinEntries.map(item => bookingCode(item) === code ? updated : item);
            renderDashboard(); renderKpis(); renderPlanner();
            showPanelMessage(plannerFeedback, `${code} spostata; notti e importo ricalcolati dal server.`, 'success');
        } catch (error) {
            renderPlanner();
            showPanelMessage(plannerFeedback, `Spostamento non riuscito: ${error.message}`);
        }
    }

    async function resizeBookingOnPlanner(booking, checkIn, checkOut) {
        const code = bookingCode(booking), roomId = Number(booking.roomId ?? booking.room_id ?? 0);
        const oldIn = booking.checkInDate ?? booking.check_in_date, oldOut = booking.checkOutDate ?? booking.check_out_date;
        const oldNights = isoDaysBetween(oldIn, oldOut), newNights = isoDaysBetween(checkIn, checkOut);
        if (newNights < 1) { renderPlanner(); showPanelMessage(plannerFeedback, 'La prenotazione deve mantenere almeno una notte.'); return; }
        if (checkIn === oldIn && checkOut === oldOut) { renderPlanner(); return; }
        const price = Number(booking.pricePerNight ?? booking.price_per_night ?? 0);
        const estimate = (price * newNights) + Number(booking.touristTax ?? booking.tourist_tax ?? 0);
        const decision = await showConfirmDialog({
            title: `${newNights > oldNights ? 'Aumentare' : 'Diminuire'} le notti?`,
            message: `${code}\nDate attuali: ${formatDate(oldIn)} – ${formatDate(oldOut)} (${oldNights} notti)\nNuove date: ${formatDate(checkIn)} – ${formatDate(checkOut)} (${newNights} notti)\nImporto stimato: ${formatCurrency(estimate)}. Il server ricalcolerà importo e tassa di soggiorno.`,
            confirmLabel: 'Conferma modifica', cancelLabel: 'Annulla'
        });
        if (decision !== 'confirm') { renderPlanner(); return; }
        showPanelMessage(plannerFeedback, 'Verifica disponibilità e aggiornamento date…', 'loading');
        try {
            const response = await fetch(`${API_BASE_URL}/bookings/${encodeURIComponent(code)}`, {
                method: 'PUT', headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ roomId, checkInDate: checkIn, checkOutDate: checkOut, pricePerNight: price,
                    allowIncompleteGuest: true, ...(price === 0 ? { allowPriceOverride: true } : {}) })
            });
            if (!response.ok) throw new Error(await readApiError(response));
            const updated = await response.json();
            allBookings = allBookings.map(item => bookingCode(item) === code ? updated : item);
            checkinEntries = checkinEntries.map(item => bookingCode(item) === code ? updated : item);
            renderDashboard(); renderKpis(); renderPlanner();
            showPanelMessage(plannerFeedback, `${code} aggiornata: ${newNights} notti; importo ricalcolato dal server.`, 'success');
        } catch (error) {
            renderPlanner(); showPanelMessage(plannerFeedback, `Modifica notti non riuscita: ${error.message}`);
        }
    }

    // Check-in Tab Logic
    function updateCheckinDateFilterOptions() {
        const selectedYear = checkinYearFilter?.value || '';
        const years = [...new Set(checkinEntries.map(b => String(b.checkInDate ?? b.check_in_date ?? '').slice(0, 4)).filter(y => /^\d{4}$/.test(y)))].sort((a, b) => b.localeCompare(a));
        if (checkinYearFilter) {
            checkinYearFilter.replaceChildren(new Option('Tutti gli anni', ''), ...years.map(year => new Option(year, year)));
            checkinYearFilter.value = years.includes(selectedYear) ? selectedYear : '';
        }
        if (checkinMonthFilter && checkinMonthFilter.options.length === 1) {
            const monthNames = new Intl.DateTimeFormat('it-IT', { month: 'long', timeZone: 'UTC' });
            for (let month = 1; month <= 12; month++) {
                checkinMonthFilter.add(new Option(monthNames.format(new Date(Date.UTC(2020, month - 1, 1))), String(month).padStart(2, '0')));
            }
        }
        if (checkinDayFilter) {
            const month = Number(checkinMonthFilter?.value || 0);
            const year = Number(checkinYearFilter?.value || 2000);
            const days = month ? new Date(Date.UTC(year, month, 0)).getUTCDate() : 31;
            const selectedDay = checkinDayFilter.value;
            checkinDayFilter.replaceChildren(new Option('Tutti i giorni', ''), ...Array.from({ length: days }, (_, i) => {
                const day = String(i + 1).padStart(2, '0'); return new Option(String(i + 1), day);
            }));
            checkinDayFilter.value = Number(selectedDay) <= days ? selectedDay : '';
        }
    }

    function renderCheckinTab() {
        if (!checkinTbody) return;
        updateCheckinDateFilterOptions();
        const normalizeSearch = value => String(value ?? '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLocaleLowerCase('it').trim();
        const search = normalizeSearch(checkinSearch?.value);
        const statusFilter = checkinStatusFilter?.value || '';
        const yearFilter = checkinYearFilter?.value || '';
        const monthFilter = checkinMonthFilter?.value || '';
        const dayFilter = checkinDayFilter?.value || '';

        const filtered = checkinEntries.filter(b => {
            const code = normalizeSearch(bookingCode(b));
            const savedGuests = bookingGuestsByCode.get(bookingCode(b)) || [];
            const searchable = normalizeSearch([
                code, b.guestNome, b.nome, b.guestCognome, b.cognome,
                b.status, b.checkinStatus, checkinStatusOf(b),
                ({ NOT_CHECKED_IN: 'Non effettuato', DOCUMENTS_VERIFIED: 'Documenti verificati', CHECKED_IN: 'Check-in completato' })[checkinStatusOf(b)],
                ...savedGuests.flatMap(guest => [guest.nome, guest.cognome, guest.comuneNascita, guest.provinciaNascita])
            ].join(' '));
            const matchesSearch = !search || searchable.includes(search);

            const status = checkinStatusOf(b);
            const matchesStatus = !statusFilter || status === statusFilter;
            const arrival = String(b.checkInDate ?? b.check_in_date ?? '');
            const matchesYear = !yearFilter || arrival.slice(0, 4) === yearFilter;
            const matchesMonth = !monthFilter || arrival.slice(5, 7) === monthFilter;
            const matchesDay = !dayFilter || arrival.slice(8, 10) === dayFilter;
            const exactDate = checkinExactDateFilter?.value || '';
            const matchesExactDate = !exactDate || arrival.slice(0, 10) === exactDate;

            return matchesSearch && matchesStatus && matchesYear && matchesMonth && matchesDay && matchesExactDate;
        });

        checkinTbody.innerHTML = '';
        if (filtered.length === 0) {
            checkinTbody.innerHTML = `<tr><td colspan="8" style="text-align: center; color: #aaa39a; padding: 25px;">Nessuna prenotazione trovata per il check-in.</td></tr>`;
            return;
        }

        filtered.forEach(b => {
            const code = bookingCode(b);
            const guestName = bookingGuestDisplay(b);
            const roomName = getBookingRoomInfo(b.roomId ?? b.room_id);
            const checkIn = formatDate(b.checkInDate ?? b.check_in_date);
            const guests = b.guests ?? 1;
            const savedGuests = bookingGuestsByCode.get(code) || [];
            const complete = guestsAreComplete(b, savedGuests);
            const status = checkinStatusOf(b);
            const source = String(b.source || 'DIRECT').toUpperCase();
            const channel = sourceInfo(source);
            const statusLabels = {
                NOT_CHECKED_IN: ['Non effettuato', 'status-pending'],
                DOCUMENTS_VERIFIED: ['Documenti verificati', 'status-confirmed'],
                CHECKED_IN: ['Check-in completato', 'status-confirmed']
            };
            const [statusLabel, statusClass] = statusLabels[status] || statusLabels.NOT_CHECKED_IN;
            const nextStatus = status === 'NOT_CHECKED_IN' ? 'DOCUMENTS_VERIFIED'
                : status === 'DOCUMENTS_VERIFIED' ? 'CHECKED_IN' : 'NOT_CHECKED_IN';
            const actionBtnText = status === 'NOT_CHECKED_IN' ? 'Verifica documenti (simulata)'
                : status === 'DOCUMENTS_VERIFIED' ? 'Completa check-in' : 'Reset stato';

            const tr = document.createElement('tr');
            tr.innerHTML = `
                <td><strong>${code}</strong></td>
                <td>${escapeHtml(guestName)}${completionBadge(b)}</td>
                <td><span class="booking-status ${channel.className}">${escapeHtml(channel.label)}</span></td>
                <td>${escapeHtml(roomName)}</td>
                <td>${checkIn}</td>
                <td>${guests}</td>
                    <td><span class="booking-status ${statusClass}">${statusLabel}</span></td>
                <td>
                    <button class="btn-action" data-guest-edit="${escapeHtml(code)}" style="padding:5px 10px; font-size:.8rem;">Compila / Modifica Ospiti (${savedGuests.length}/${Number(guests)})</button>
                    <button class="btn-action" data-checkin-code="${escapeHtml(code)}" ${nextStatus !== 'NOT_CHECKED_IN' && !complete ? 'disabled title="Completa prima i dati degli ospiti"' : ''} style="padding:5px 10px; font-size:.8rem; margin-top:5px;">${actionBtnText}</button>
                </td>
            `;

            tr.querySelector('[data-guest-edit]').addEventListener('click', async event => {
                const button = event.currentTarget;
                button.disabled = true;
                try {
                    let guestsForBooking = bookingGuestsByCode.get(code);
                    if (!guestsForBooking) {
                        const response = await fetch(`${API_BASE_URL}/bookings/${encodeURIComponent(code)}/guests`);
                        if (!response.ok) throw new Error(await readApiError(response));
                        guestsForBooking = await response.json();
                        bookingGuestsByCode.set(code, Array.isArray(guestsForBooking) ? guestsForBooking : []);
                    }
                    openGuestEditor(checkinEntries.find(item => bookingCode(item) === code) || b);
                } catch (error) {
                    showPanelMessage(checkinFeedback, `Scheda ospiti ${code} non disponibile: ${error.message}`);
                } finally { button.disabled = false; }
            });
            tr.querySelector('button[data-checkin-code]').addEventListener('click', async () => {
                const button = tr.querySelector('button[data-checkin-code]');
                button.disabled = true;
                try {
                    const response = await fetch(`${API_BASE_URL}/checkin/${encodeURIComponent(code)}/status`, {
                        method: 'POST', headers: { 'Content-Type': 'application/json' },
                        body: JSON.stringify({ checkinStatus: nextStatus })
                    });
                    if (!response.ok) throw new Error(await readApiError(response));
                    const result = await response.json();
                    const booking = checkinEntries.find(item => bookingCode(item) === code);
                    const savedStatus = result.checkinStatus || nextStatus;
                    checkinStatusOverrides.set(code, savedStatus);
                    if (booking) booking.checkinStatus = savedStatus;
                    showPanelMessage(checkinFeedback, 'Stato check-in aggiornato.', 'success');
                    renderCheckinTab();
                } catch (error) {
                    button.disabled = false;
                    showPanelMessage(checkinFeedback, `Aggiornamento check-in non riuscito: ${error.message}`);
                }
            });

            checkinTbody.appendChild(tr);
        });
    }

    function guestsAreComplete(booking, guests) {
        const expected = Math.max(1, Number(booking.guests ?? 1));
        if (!Array.isArray(guests) || guests.length !== expected) return false;
        return guests.every(guest => {
            const type = String(guest.tipoAlloggiato ?? guest.tipo_alloggiato ?? '');
            const required = ['tipoAlloggiato', 'cognome', 'nome', 'sesso', 'dataNascita', 'statoNascita', 'cittadinanza'];
            if (!required.every(key => String(guest[key] ?? '').trim())) return false;
            if (!['16', '17', '18', '19', '20'].includes(type)) return false;
            return !['16', '17', '18'].includes(type) || ['tipoDocumento', 'numeroDocumento', 'luogoRilascioDocumento']
                .every(key => String(guest[key] ?? '').trim());
        });
    }

    function clearPlannerGhosts() {
        plannerRoot?.querySelectorAll('.planner-ghost').forEach(ghost => ghost.remove());
    }

    const guestCountries = (() => {
        const names = new Intl.DisplayNames(['it'], { type: 'region' });
        const codes = [];
        for (let first = 65; first <= 90; first++) for (let second = 65; second <= 90; second++) {
            const code = String.fromCharCode(first, second);
            if (names.of(code) !== code) codes.push(code);
        }
        return codes.map(code => ({ value: code, label: names.of(code) })).sort((a,b) => a.label.localeCompare(b.label, 'it'));
    })();
    const guestProvinces = 'AG AL AN AO AP AQ AR AT AV BA BG BI BL BN BO BR BS BT BZ CA CB CE CH CI CL CN CO CR CS CT CZ EN FC FE FG FI FM FO FR GE GO GR IM IS KR LC LE LI LO LT LU MB MC ME MI MN MO MS MT NA NO NU OG OR OT PA PC PD PE PG PI PN PO PR PT PU PV PZ RA RC RE RG RI RM RN RO SA SI SO SP SR SS SV TA TE TN TO TP TR TS TV UD VA VB VC VE VI VR VS VT VV'.split(' ');
    // Common municipality shortcuts; any other Italian municipality can also be entered freely.
    const guestCityProvinces = new Map(Object.entries({
        'Agrigento':'AG','Alessandria':'AL','Ancona':'AN','Aosta':'AO','Arezzo':'AR','Ascoli Piceno':'AP','Asti':'AT','Avellino':'AV','Aversa':'CE','Bari':'BA','Bergamo':'BG','Bologna':'BO','Bolzano':'BZ','Brescia':'BS','Cagliari':'CA','Capua':'CE','Catania':'CT','Catanzaro':'CZ','Como':'CO','Cosenza':'CS','Firenze':'FI','Foggia':'FG','Forlì':'FC','Genova':'GE','Lecce':'LE','Livorno':'LI','Lucca':'LU','Milano':'MI','Modena':'MO','Napoli':'NA','Padova':'PD','Palermo':'PA','Parma':'PR','Perugia':'PG','Pescara':'PE','Pisa':'PI','Ravenna':'RA','Reggio Calabria':'RC','Rimini':'RN','Roma':'RM','Salerno':'SA','Sassari':'SS','Siena':'SI','Torino':'TO','Trento':'TN','Trieste':'TS','Udine':'UD','Venezia':'VE','Verona':'VR'
    }));
    const guestCities = [...guestCityProvinces.keys()];

    function fillGuestSelect(input, options, value, listId) {
        const datalist = document.createElement('datalist');
        datalist.id = listId;
        options.forEach(item => datalist.appendChild(new Option(item.label ?? item, item.value ?? item)));
        input.setAttribute('list', listId);
        input.after(datalist);
        input.value = String(value ?? '').trim();
        input.placeholder = 'Digita per cercare...';
    }

    function openGuestEditor(booking) {
        activeGuestBooking = booking;
        const code = bookingCode(booking);
        const expected = Math.max(1, Number(booking.guests ?? 1));
        const existing = bookingGuestsByCode.get(code) || [];
        if (guestEditorCaption) guestEditorCaption.textContent = `${code}: inserisci i dati di ${expected} ospit${expected === 1 ? 'e' : 'i'} previsti.`;
        if (guestEditorList) {
            guestEditorList.innerHTML = '';
            for (let index = 0; index < expected; index++) {
                const guest = existing[index] || {};
                const defaultType = index === 0 ? '16' : '19';
                const value = (key) => escapeHtml(guest[key] ?? '');
                const section = document.createElement('fieldset');
                section.className = 'section-card guest-editor-entry';
                section.dataset.guestIndex = String(index);
                section.style.margin = '12px 0';
                section.innerHTML = `
                    <legend style="color:#d9c4af; font-weight:700;">Ospite ${index + 1}</legend>
                    <div class="edit-form active" style="margin:0;">
                        <label>Tipo alloggiato<select data-field="tipoAlloggiato" required>
                            <option value="16">16 — Ospite singolo</option><option value="17">17 — Capofamiglia</option><option value="18">18 — Capogruppo</option><option value="19">19 — Membro della famiglia</option><option value="20">20 — Membro del gruppo</option>
                        </select></label>
                        <label>Cognome<input data-field="cognome" maxlength="50" required value="${value('cognome')}"></label>
                        <label>Nome<input data-field="nome" maxlength="30" required value="${value('nome')}"></label>
                        <label>Sesso<select data-field="sesso" required><option value="">Seleziona</option><option value="1">1 — Maschio</option><option value="2">2 — Femmina</option></select></label>
                        <label>Data di nascita<input data-field="dataNascita" type="date" required value="${value('dataNascita')}"></label>
                        <label>Comune di nascita<input data-field="comuneNascita"></label>
                        <label>Provincia di nascita<input data-field="provinciaNascita"></label>
                        <label>Stato di nascita<input data-field="statoNascita" required></label>
                        <label>Cittadinanza<input data-field="cittadinanza" required></label>
                        <label>Tipo documento<input data-field="tipoDocumento" autocomplete="off"><datalist class="guest-document-types"><option value="CI">Carta d'identità</option><option value="PAS">Passaporto</option><option value="PAT">Patente</option><option value="ALTRO">Altro documento</option></datalist></label>
                        <label>Numero documento<input data-field="numeroDocumento" maxlength="20" value="${value('numeroDocumento')}"></label>
                        <label>Luogo rilascio documento<input data-field="luogoRilascioDocumento"></label>
                    </div>`;
                const type = section.querySelector('[data-field="tipoAlloggiato"]');
                const documentInput = section.querySelector('[data-field="tipoDocumento"]');
                const documentList = section.querySelector('.guest-document-types');
                documentList.id = `guest-document-types-${index}`;
                documentInput.setAttribute('list', documentList.id);
                type.value = String(guest.tipoAlloggiato ?? defaultType);
                section.querySelector('[data-field="sesso"]').value = String(guest.sesso ?? '');
                fillGuestSelect(section.querySelector('[data-field="statoNascita"]'), guestCountries, guest.statoNascita, `guest-countries-${index}`);
                fillGuestSelect(section.querySelector('[data-field="cittadinanza"]'), guestCountries, guest.cittadinanza, `guest-citizenships-${index}`);
                fillGuestSelect(section.querySelector('[data-field="provinciaNascita"]'), guestProvinces, guest.provinciaNascita, `guest-provinces-${index}`);
                fillGuestSelect(section.querySelector('[data-field="comuneNascita"]'), guestCities, guest.comuneNascita, `guest-cities-${index}`);
                section.querySelector('[data-field="comuneNascita"]').placeholder = 'Cerca o inserisci un comune italiano';
                fillGuestSelect(section.querySelector('[data-field="luogoRilascioDocumento"]'), guestCities, guest.luogoRilascioDocumento, `guest-issue-${index}`);
                const savedDocumentType = String(guest.tipoDocumento ?? '');
                const documentTypeInput = section.querySelector('[data-field="tipoDocumento"]');
                const documentTypeOptions = documentList.options;
                if (savedDocumentType && !Array.from(documentTypeOptions).some(option => option.value === savedDocumentType)) {
                    documentList.appendChild(new Option(`${savedDocumentType} (valore salvato)`, savedDocumentType));
                }
                documentTypeInput.value = savedDocumentType;
                section.querySelector('[data-field="statoNascita"]').addEventListener('input', () => updateGuestBirthFields(section));
                section.querySelector('[data-field="comuneNascita"]').addEventListener('change', () => updateGuestBirthFields(section, true));
                section.querySelector('[data-field="comuneNascita"]').addEventListener('input', () => updateGuestBirthFields(section, true));
                section.querySelector('[data-field="cittadinanza"]').addEventListener('change', () => updateGuestIssuePlaces(section));
                section.querySelector('[data-field="tipoDocumento"]').addEventListener('change', () => updateGuestIssuePlaces(section));
                type.addEventListener('change', () => updateGuestDocumentInputs(section));
                type.addEventListener('change', updateGuestRoleRules);
                section.querySelector('[data-field="tipoAlloggiato"]').dataset.initialType = type.value;
                guestEditorList.appendChild(section);
                updateGuestDocumentInputs(section);
                updateGuestBirthFields(section);
                updateGuestIssuePlaces(section);
            }
            updateGuestRoleRules();
        }
        if (guestEditorPanel) {
            guestEditorPanel.style.display = 'block';
            guestEditorPanel.scrollIntoView({ behavior: 'smooth', block: 'start' });
        }
    }

    function updateGuestBirthFields(section, fromCity = false) {
        const state = String(section.querySelector('[data-field="statoNascita"]')?.value ?? '').trim().toUpperCase();
        const italy = ['IT', 'ITALIA', 'ITALY', '100'].includes(state);
        ['provinciaNascita','comuneNascita'].forEach(key => {
            const select = section.querySelector(`[data-field="${key}"]`);
            select.disabled = !italy;
            if (!italy) select.value = '';
        });
        if (italy) {
            const city = section.querySelector('[data-field="comuneNascita"]');
            const province = section.querySelector('[data-field="provinciaNascita"]');
            const cityKey = String(city.value ?? '').trim().normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLocaleLowerCase('it');
            const mappedProvince = [...guestCityProvinces].find(([name]) => name.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLocaleLowerCase('it') === cityKey)?.[1];
            if (mappedProvince) { province.value = mappedProvince; province.disabled = true; }
            else if (fromCity && city.value.trim()) province.value = '';
            if (!mappedProvince) province.disabled = false;
        }
    }

    function updateGuestIssuePlaces(section) {
        const select = section.querySelector('[data-field="luogoRilascioDocumento"]');
        const foreign = section.querySelector('[data-field="cittadinanza"]')?.value !== 'IT';
        const datalist = select.list;
        if (datalist) datalist.replaceChildren(...(foreign ? guestCountries : guestCities).map(item => new Option(item.label ?? item, item.value ?? item)));
    }

    function updateGuestRoleRules() {
        if (!guestEditorList) return;
        const sections = [...guestEditorList.querySelectorAll('.guest-editor-entry')];
        const firstType = sections[0]?.querySelector('[data-field="tipoAlloggiato"]');
        sections.forEach((section, index) => {
            const select = section.querySelector('[data-field="tipoAlloggiato"]');
            const count = sections.length;
            const allowed = count === 1 ? ['16'] : index === 0 ? ['17', '18'] : [firstType?.value === '17' ? '19' : '20'];
            const current = select.value;
            select.replaceChildren(...[
                ['16', 'Ospite singolo'], ['17', 'Capofamiglia'], ['18', 'Capogruppo'], ['19', 'Membro della famiglia'], ['20', 'Membro del gruppo']
            ].map(([value, label]) => { const option = new Option(`${value} — ${label}`, value); option.disabled = !allowed.includes(value); return option; }));
            select.value = allowed.includes(current) ? current : allowed[0];
            select.disabled = count === 1;
        });
        sections.forEach(updateGuestDocumentInputs);
        if (guestEditorCaption && activeGuestBooking) guestEditorCaption.textContent = `${bookingCode(activeGuestBooking)}: ${sections.length} ospit${sections.length === 1 ? 'e' : 'i'} previsti dalla prenotazione.`;
    }

    function updateGuestDocumentInputs(section) {
        const type = section.querySelector('[data-field="tipoAlloggiato"]')?.value;
        const required = ['16', '17', '18'].includes(type);
        ['tipoDocumento', 'numeroDocumento', 'luogoRilascioDocumento'].forEach(key => {
            const input = section.querySelector(`[data-field="${key}"]`);
            input.required = required;
            input.disabled = !required;
            if (!required) input.value = '';
        });
    }

    function closeGuestEditor() {
        activeGuestBooking = null;
        if (guestEditorPanel) guestEditorPanel.style.display = 'none';
    }

    document.getElementById('guest-editor-close')?.addEventListener('click', closeGuestEditor);
    document.getElementById('guest-editor-cancel')?.addEventListener('click', closeGuestEditor);
    if (guestEditorForm) guestEditorForm.addEventListener('submit', async event => {
        event.preventDefault();
        if (!activeGuestBooking || !guestEditorList || !guestEditorForm.reportValidity()) return;
        const code = bookingCode(activeGuestBooking);
        const saveButton = guestEditorSave;
        saveButton.disabled = true;
        const guestPayload = [...guestEditorList.querySelectorAll('.guest-editor-entry')].map(section => {
            const get = key => section.querySelector(`[data-field="${key}"]`)?.value?.trim() || '';
            const type = get('tipoAlloggiato');
            const needsDocument = ['16', '17', '18'].includes(type);
            return {
                tipoAlloggiato: type,
                cognome: get('cognome'),
                nome: get('nome'),
                sesso: get('sesso'),
                dataNascita: get('dataNascita'),
                comuneNascita: get('comuneNascita'),
                provinciaNascita: get('provinciaNascita'),
                statoNascita: get('statoNascita'),
                cittadinanza: get('cittadinanza'),
                tipoDocumento: needsDocument ? get('tipoDocumento') : '',
                numeroDocumento: needsDocument ? get('numeroDocumento') : '',
                luogoRilascioDocumento: needsDocument ? get('luogoRilascioDocumento') : ''
            };
        });
        try {
            const response = await fetch(`${API_BASE_URL}/bookings/${encodeURIComponent(code)}/guests`, {
                method: 'PUT', headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ guests: guestPayload })
            });
            if (!response.ok) throw new Error(await readApiError(response));
            const savedGuests = await response.json();
            bookingGuestsByCode.set(code, Array.isArray(savedGuests) ? savedGuests : guestPayload);
            activeGuestBooking.guests = guestPayload.length;
            allBookings = allBookings.map(booking => bookingCode(booking) === code
                ? { ...booking, guests: guestPayload.length }
                : booking);
            checkinEntries = checkinEntries.map(booking => bookingCode(booking) === code
                ? { ...booking, guests: guestPayload.length }
                : booking);
            const complete = guestsAreComplete(activeGuestBooking, bookingGuestsByCode.get(code));
            const priorStatus = checkinStatusOf(activeGuestBooking);
            const nextStatus = complete ? (priorStatus === 'CHECKED_IN' ? 'CHECKED_IN' : 'DOCUMENTS_VERIFIED') : 'NOT_CHECKED_IN';
            const statusResponse = await fetch(`${API_BASE_URL}/checkin/${encodeURIComponent(code)}/status`, {
                method: 'POST', headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ checkinStatus: nextStatus })
            });
            if (!statusResponse.ok) throw new Error(`Ospiti salvati, ma aggiornamento stato fallito: ${await readApiError(statusResponse)}`);
            const statusResult = await statusResponse.json();
            activeGuestBooking.checkinStatus = statusResult.checkinStatus || nextStatus;
            checkinStatusOverrides.set(code, activeGuestBooking.checkinStatus);
            await fetchData();
            await loadCheckinBookings();
            closeGuestEditor();
            showPanelMessage(checkinFeedback, complete ? 'Ospiti salvati; prenotazione, importi e stato aggiornati.' : 'Ospiti salvati; prenotazione e conteggio aggiornati. Completa i campi obbligatori per verificare i documenti.', complete ? 'success' : 'loading');
        } catch (error) {
            showPanelMessage(checkinFeedback, `Salvataggio ospiti non riuscito: ${error.message}`);
        } finally {
            saveButton.disabled = false;
        }
    });

    if (checkinSearch) checkinSearch.addEventListener('input', renderCheckinTab);
    if (checkinStatusFilter) checkinStatusFilter.addEventListener('change', renderCheckinTab);
    [checkinYearFilter, checkinMonthFilter, checkinDayFilter, checkinExactDateFilter].forEach(control => control?.addEventListener('change', renderCheckinTab));

    if (downloadAlloggiatiFileBtn) {
        downloadAlloggiatiFileBtn.addEventListener('click', async () => {
            const dateVal = alloggiatiDate?.value;
            if (!dateVal) {
                showPanelMessage(checkinFeedback, 'Seleziona la data degli arrivi da esportare.');
                return;
            }
            downloadAlloggiatiFileBtn.disabled = true;
            showPanelMessage(checkinFeedback, 'Preparazione del file Alloggiati Web…', 'loading');
            try {
                const response = await fetch(`${API_BASE_URL}/checkin/export-txt?date=${encodeURIComponent(dateVal)}`);
                if (!response.ok) throw new Error(await readApiError(response));
                const file = await response.blob();
                const objectUrl = URL.createObjectURL(file);
                const link = document.createElement('a');
                link.href = objectUrl;
                link.download = `alloggiati_${dateVal}.txt`;
                document.body.appendChild(link);
                link.click();
                link.remove();
                URL.revokeObjectURL(objectUrl);
                showPanelMessage(checkinFeedback, `File alloggiati_${dateVal}.txt scaricato.`, 'success');
            } catch (error) {
                showPanelMessage(checkinFeedback, `Download Alloggiati Web non riuscito: ${error.message}`);
            } finally {
                downloadAlloggiatiFileBtn.disabled = false;
            }
        });
    }

    function readIcalFeeds() {
        try {
            const parsed = JSON.parse(localStorage.getItem(ICAL_FEEDS_KEY) || '[]');
            return Array.isArray(parsed) ? parsed : [];
        } catch (_) { return []; }
    }

    function renderIcalFeeds() {
        if (!icalFeedList) return;
        const feeds = readIcalFeeds();
        icalFeedList.innerHTML = '';
        if (!feeds.length) {
            icalFeedList.textContent = 'Nessun feed iCal configurato in questo browser.';
            return;
        }
        feeds.forEach((feed, index) => {
            const row = document.createElement('div');
            row.style.cssText = 'display:flex; justify-content:space-between; align-items:center; gap:12px; flex-wrap:wrap; padding:10px; border:1px solid #373b3d; border-radius:6px;';
            const description = document.createElement('span');
            const roomName = roomsMap.get(Number(feed.roomId))?.name || `Camera ${feed.roomId}`;
            description.textContent = `${feed.channel} · ${roomName} · ${feed.url}`;
            const remove = document.createElement('button');
            remove.type = 'button'; remove.className = 'btn-action'; remove.textContent = 'Rimuovi';
            remove.addEventListener('click', () => {
                const updated = readIcalFeeds(); updated.splice(index, 1);
                localStorage.setItem(ICAL_FEEDS_KEY, JSON.stringify(updated)); renderIcalFeeds();
            });
            row.append(description, remove); icalFeedList.appendChild(row);
        });
    }

    if (icalFeedForm) icalFeedForm.addEventListener('submit', event => {
        event.preventDefault();
        const url = icalFeedUrl?.value.trim();
        try {
            const parsedUrl = new URL(url);
            if (!['http:', 'https:'].includes(parsedUrl.protocol) || !/\.ics(?:$|[?#])/i.test(parsedUrl.pathname + parsedUrl.search)) {
                throw new Error('Inserisci un URL iCal .ics valido.');
            }
            const feeds = readIcalFeeds();
            feeds.push({ roomId: Number(icalRoomSelect.value), channel: icalChannelSelect.value, url });
            localStorage.setItem(ICAL_FEEDS_KEY, JSON.stringify(feeds));
            icalFeedForm.reset();
            renderIcalFeeds();
            showPanelMessage(otaFeedback, 'Feed iCal salvato nella configurazione locale del browser.', 'success');
        } catch (error) {
            showPanelMessage(otaFeedback, error.message || 'Non è stato possibile salvare il feed iCal.');
        }
    });

    oooForm?.addEventListener('submit', async event => {
        event.preventDefault(); const start=document.getElementById('ooo-start').value, end=document.getElementById('ooo-end').value;
        const feedback = document.getElementById('ooo-feedback');
        feedback.textContent = ''; feedback.hidden = true;
        try { const response=await fetch(`${API_BASE_URL}/ota/import`,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({roomId:Number(oooRoom.value),checkInDate:start,checkOutDate:end,source:'OUT_OF_ORDER',externalId:`OOO:${document.getElementById('ooo-note').value.trim()}`})});
            if(!response.ok) throw new Error(await readApiError(response)); await loadOtaBlocks(); renderPlanner(); oooDialog.close(); oooForm.reset(); showPanelMessage(plannerFeedback,'Camera bloccata nel planning.','success');
        } catch(error) { feedback.textContent = `Blocco non creato: ${error.message}`; feedback.hidden = false; }
    });

    // OTA / iCal Tab Logic
    async function loadOtaBlocks() {
        try {
            const response = await fetch(`${API_BASE_URL}/ota`);
            if (!response.ok) throw new Error(await readApiError(response));
            otaRecords = await response.json();
            if (!Array.isArray(otaRecords)) otaRecords = [];
            const imported = otaRecords.filter(record => Number(record.id) === 0).length;
            showPanelMessage(otaFeedback, `Stato aggiornato: ${imported} prenotazioni OTA presenti nel backend e gestite nella dashboard.`, 'success');
            return true;
        } catch (error) {
            showPanelMessage(otaFeedback, `Impossibile aggiornare lo stato OTA/iCal: ${error.message}`);
            return false;
        }
    }

    if (syncNowBtn) {
        syncNowBtn.addEventListener('click', async () => {
            syncNowBtn.textContent = 'Sincronizzazione in corso...';
            syncNowBtn.disabled = true;
            try {
                const loaded = await loadOtaBlocks();
                if (!loaded) return;
                await fetchData();
                await loadCheckinBookings();
                syncNowBtn.textContent = 'Sincronizza Tutti i Canali Ora';
                if (lastSyncTime) {
                    const now = new Date();
                    lastSyncTime.textContent = `Oggi alle ${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`;
                }
            } finally {
                syncNowBtn.textContent = 'Sincronizza Tutti i Canali Ora';
                syncNowBtn.disabled = false;
            }
        });
    }

    if (otaBlockForm) {
        otaBlockForm.addEventListener('submit', async (e) => {
            e.preventDefault();
            const submitButton = otaBlockForm.querySelector('[type="submit"]');
            const source = otaChannelSelect?.value === 'Booking.com' ? 'BOOKING' : 'AIRBNB';
            submitButton.disabled = true;
            showPanelMessage(otaFeedback, 'Creazione prenotazione OTA e controllo date in corso…', 'loading');
            try {
                const response = await fetch(`${API_BASE_URL}/ota/import`, {
                    method: 'POST', headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify({
                        source,
                        roomId: Number(otaRoomSelect?.value),
                        checkInDate: otaStartDate?.value,
                        checkOutDate: otaEndDate?.value,
                        externalId: otaGuestRef?.value?.trim() || null
                    })
                });
                if (!response.ok) throw new Error(await readApiError(response));
                const created = await response.json();
                otaBlockForm.reset();
                await fetchData();
                await loadCheckinBookings();
                showPanelMessage(otaFeedback, `Prenotazione OTA creata (${created.source || source}) e aggiunta alla dashboard Prenotazioni.`, 'success');
            } catch (error) {
                showPanelMessage(otaFeedback, `Creazione prenotazione OTA non riuscita: ${error.message}`);
            } finally {
                submitButton.disabled = false;
            }
        });
    }

    function openDetailModal(b) {
        const code = bookingCode(b) || '-';
        activeBookingCode = code;
        activeBooking = b;
        const roomName = bookingRoomDisplay(b);
        const guestName = bookingGuestDisplay(b);
        const email = displayableBookingEmail(b);
        const telefono = cleanContact(b.guestTelefono ?? b.telefono) || 'Non indicato';
        const guests = b.guests ?? 1;
        const checkIn = formatDate(b.checkInDate ?? b.check_in_date);
        const checkOut = formatDate(b.checkOutDate ?? b.check_out_date);
        const nights = b.nights ?? 0;
        const orario = b.orarioArrivo ?? b.orario_arrivo ?? 'Non specificato';
        const note = b.note ?? b.notes ?? 'Nessuna nota';
        const channel = sourceInfo(b.source ?? b.source_channel);
        
        const rInfo = roomsMap.get(Number(b.roomId ?? b.room_id));
        const roomTotal = Number(b.roomTotal ?? nights * (rInfo ? rInfo.pricePerNight : Number(b.pricePerNight ?? 0)));
        const savedTax = Number(b.touristTax ?? b.tourist_tax ?? 0);
        const directBooking = ['DIRECT', 'SITO'].includes(String(b.source ?? b.source_channel ?? 'DIRECT').toUpperCase());
        const suggestedTax = Number((Number(guests) * Number(nights) * 4.5).toFixed(2));
        const tax = directBooking ? suggestedTax : savedTax;
        const price = roomTotal + tax;

        const safeCode = escapeHtml(code), safeRoom = escapeHtml(roomName);
        const arrivalRaw = b.checkInDate ?? b.check_in_date ?? '';
        const departureRaw = b.checkOutDate ?? b.check_out_date ?? '';

        modalDetailsContainer.innerHTML = `
            <div><strong>Codice Prenotazione:</strong> <span>${safeCode}</span></div>
            <div><strong>Camera:</strong> <span>${safeRoom}</span></div>
            <div><strong>Canale:</strong> <span><span class="booking-status ${channel.className}">${escapeHtml(channel.label)}</span></span></div>
            <div><strong>Stato:</strong> ${statusInfo(b.status)}</div>
            <div><strong>Nome Ospite:</strong> <span>${escapeHtml(guestName)}</span></div>
            ${bookingNeedsCompletion(b) ? `<div><strong>Dati ospite:</strong> ${completionBadge(b)}</div>` : ''}
            ${email ? `<div><strong>Email:</strong> <span>${escapeHtml(email)}</span></div>` : ''}
            <div><strong>Telefono:</strong> <span>${escapeHtml(telefono)}</span></div>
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
        modalActions.innerHTML = currentStatus === 'CANCELLED'
            ? '<button class="btn-action" data-action="edit">Modifica prenotazione</button><button class="btn-action" data-action="restore">Ripristina prenotazione</button><button class="btn-action btn-danger" data-action="delete-permanent">Cancella definitivamente</button><button class="modal-close-btn" data-action="close">Chiudi</button>'
            : `${currentStatus === 'PAYMENT_PENDING' ? '<button class="btn-action" data-action="confirm">Confermato / Pagato</button>' : ''}${['PENDING','PAYMENT_PENDING'].includes(currentStatus) ? '<button class="btn-action" data-action="payment">Manda link di pagamento Stripe</button>' : ''}<button class="btn-action" data-action="edit">Modifica prenotazione</button><button class="btn-action btn-danger" data-action="delete">Cancella prenotazione</button><button class="modal-close-btn" data-action="close">Chiudi</button>`;
        const roomSelect = document.getElementById('edit-room');
        roomSelect.innerHTML = '<option value="0">Non assegnata</option>' + allRooms.map(room => `<option value="${Number(room.roomId ?? room.id)}">${escapeHtml(room.roomName ?? room.name ?? room.roomCode)}</option>`).join('');
        editForm.elements.roomId.value = Number(b.roomId ?? b.room_id ?? 0);
        const statusSelect = editForm.elements.status;
        statusSelect.querySelector('option[value="CONFIRMED"]')?.remove();
        statusSelect.querySelector('option[value="PAYMENT_PENDING"]')?.remove();
        if (currentStatus === 'CONFIRMED') statusSelect.add(new Option('Confermato / Pagato', 'CONFIRMED'));
        if (currentStatus === 'PAYMENT_PENDING') statusSelect.add(new Option('In attesa di pagamento', 'PAYMENT_PENDING'));
        statusSelect.value = currentStatus;
        editForm.elements.checkInDate.value = arrivalRaw;
        editForm.elements.checkOutDate.value = departureRaw;
        editForm.elements.source.value = b.source ?? b.source_channel ?? 'DIRECT';
        editForm.elements.guests.value = guests;
        editForm.elements.guestNome.value = b.guestNome ?? b.nome ?? '';
        editForm.elements.guestCognome.value = b.guestCognome ?? b.cognome ?? '';
        editForm.elements.guestEmail.value = b.guestEmail ?? b.email ?? '';
        editForm.elements.guestTelefono.value = b.guestTelefono ?? b.telefono ?? '';
        editForm.elements.orarioArrivo.value = b.orarioArrivo ?? b.orario_arrivo ?? '';
        editForm.elements.note.value = b.note ?? b.notes ?? '';
        editForm.elements.pricePerNight.value = Number(b.pricePerNight ?? b.price_per_night ?? rInfo?.pricePerNight ?? 0).toFixed(2);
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
        const roomTotal = nights * (Number(editForm.elements.pricePerNight.value) || 0);
        const directBooking = ['DIRECT', 'SITO'].includes(String(editForm.elements.source.value || '').toUpperCase());
        if (directBooking) {
            if (editForm.elements.touristTax.dataset.edited !== 'true') {
                editForm.elements.touristTax.value = (Number(editForm.elements.guests.value || 1) * nights * 4.5).toFixed(2);
            }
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
        payload.guests = Number(payload.guests);
        payload.pricePerNight = Number(payload.pricePerNight);
        payload.touristTax = Number(payload.touristTax);
        return payload;
    }

    async function saveAdminBooking() {
        actionError.style.display = 'none';
        if (!editForm.reportValidity()) return;
        const payload = paymentPayload();
        const save = allowAdminOverride => fetch(`${API_BASE_URL}/bookings/${encodeURIComponent(activeBookingCode)}`, {
            method: 'PUT', headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ ...payload, ...(allowAdminOverride ? { allowAdminOverride: true } : {}) })
        });
        try {
            let response = await save(false);
            if (!response.ok) {
                const warning = await readApiError(response);
                if (await showConfirmDialog({
                    title: 'Avviso: verifica richiesta', message: `${warning}\n\nSei sicuro di volerlo fare?`,
                    confirmLabel: 'Procedi comunque', cancelLabel: 'Annulla'
                }) !== 'confirm') return;
                response = await save(true);
            }
            const updated = await response.json();
            if (!response.ok) throw new Error(updated.error || `Errore salvataggio: HTTP ${response.status}`);
            closeDetailModal();
            await fetchData();
        } catch (error) {
            actionError.textContent = error.message || 'Impossibile salvare la prenotazione.';
            actionError.style.display = 'block';
        }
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
        if (action === 'delete') runBookingAction('', 'DELETE');
        if (action === 'restore') runBookingAction('/status', 'PATCH', { status: 'PENDING' });
        if (action === 'delete-permanent') showConfirmDialog({
            title: 'Cancellazione definitiva',
            message: `Sicuro di voler eliminare definitivamente la prenotazione ${activeBookingCode}? Questa operazione non è reversibile.`,
            confirmLabel: 'Elimina definitivamente', cancelLabel: 'Annulla'
        }).then(result => { if (result === 'confirm') runBookingAction('/permanent', 'DELETE'); });
    });
    document.getElementById('cancel-edit').addEventListener('click', () => editForm.classList.remove('active'));
    editForm.addEventListener('submit', event => {
        event.preventDefault();
        saveAdminBooking();
    });
    editForm.elements.touristTax.addEventListener('input', () => {
        editForm.elements.touristTax.dataset.edited = 'true';
        updatePricePreview();
    });
    ['pricePerNight', 'guests', 'source', 'checkInDate', 'checkOutDate'].forEach(name => {
        editForm.elements[name].addEventListener('input', () => updatePricePreview());
        editForm.elements[name].addEventListener('change', () => updatePricePreview());
    });
    editForm.elements.roomId.addEventListener('change', () => {
        const room = roomsMap.get(Number(editForm.elements.roomId.value));
        if (room) editForm.elements.pricePerNight.value = Number(room.pricePerNight).toFixed(2);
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
    bookingStatusFilter?.addEventListener('change', renderDashboard);
    bookingChannelFilter?.addEventListener('change', renderDashboard);
    bookingPeriodFilter?.addEventListener('change', renderDashboard);
    [kpiPeriodMode, kpiFromDate, kpiToDate, kpiMonth, kpiYear].forEach(control => {
        control?.addEventListener('change', renderKpis);
    });
    plannerStartDate?.addEventListener('change', () => { renderPlanner(); renderDashboard(); });
    plannerDayCount?.addEventListener('change', () => { renderPlanner(); renderDashboard(); });
    plannerPrev?.addEventListener('click', () => {
        if (plannerStartDate?.value) plannerStartDate.value = addIsoDays(plannerStartDate.value, -Number(plannerDayCount?.value || 14));
        renderPlanner();
        renderDashboard();
    });
    plannerNext?.addEventListener('click', () => {
        if (plannerStartDate?.value) plannerStartDate.value = addIsoDays(plannerStartDate.value, Number(plannerDayCount?.value || 14));
        renderPlanner();
        renderDashboard();
    });

    const plannerRefreshRates = document.getElementById('planner-refresh-rates');
    if (plannerRefreshRates) {
        plannerRefreshRates.addEventListener('click', async () => {
            const loaded = await loadPricingRates();
            if (loaded) {
                buildDailyRatesMap();
                renderPlanner();
                showPanelMessage(plannerFeedback, 'Tariffe ricaricate e planner aggiornato.', 'success');
            }
        });
    }

    resetFiltersBtn.addEventListener('click', () => {
        searchInput.value = '';
        roomFilter.value = '';
        if (bookingStatusFilter) bookingStatusFilter.value = '';
        if (bookingChannelFilter) bookingChannelFilter.value = '';
        if (bookingPeriodFilter) bookingPeriodFilter.value = '';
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

    document.getElementById('add-booking-btn')?.addEventListener('click', () => manualDialog?.showModal());
    document.getElementById('manual-booking-cancel')?.addEventListener('click', () => manualDialog?.close());
    manualForm?.addEventListener('submit', async event => {
        event.preventDefault();
        const feedback = document.getElementById('manual-booking-feedback');
        const data = Object.fromEntries(new FormData(manualForm).entries());
        data.roomId = Number(data.roomId); data.guests = Number(data.guests);
        Object.keys(data).forEach(key => { if (typeof data[key] === 'string' && !data[key].trim()) data[key] = null; });
        feedback.style.display = 'none';
        try {
            const response = await fetch(`${API_BASE_URL}/bookings`, { method:'POST', headers:{'Content-Type':'application/json'}, body:JSON.stringify(data) });
            if (!response.ok) throw new Error(await readApiError(response));
            manualDialog.close(); manualForm.reset(); await fetchData();
        } catch (error) { feedback.textContent = error.message; feedback.style.display = 'block'; }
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

    // ─────────────────────────────────────────────────────────────────────────────
    // Gestione Tariffe & Sconti (unificato)
    // ─────────────────────────────────────────────────────────────────────────────
    const pricingRoomCards = document.getElementById('pricing-room-cards');
    const pricingDate = document.getElementById('pricing-date');
    const pricingPrice = document.getElementById('pricing-price');
    const pricingMinus = document.getElementById('pricing-minus');
    const pricingPlus = document.getElementById('pricing-plus');
    const pricingSave = document.getElementById('pricing-save');
    const pricingStatus = document.getElementById('pricing-status');
    const pricingFeedback = document.getElementById('pricing-feedback');
    const pricingRatesList = document.getElementById('pricing-rates-list');
    const pricingLoadAll = document.getElementById('pricing-load-all');

    let ratesCache = [];
    let selectedPricingDate = null;
    let selectedPricingRoomId = null;

    // Render the active daily rates list for the selected room
    function renderPricingRatesList() {
        if (!pricingRatesList) return;
        if (!selectedPricingRoomId) {
            pricingRatesList.innerHTML = '<p style="color:#777; font-size:.85rem;">Seleziona una camera per vedere le tariffe giornaliere.</p>';
            return;
        }
        const filtered = ratesCache.filter(r => Number(r.roomId ?? r.room_id) === Number(selectedPricingRoomId));
        if (!filtered.length) {
            pricingRatesList.innerHTML = '<p style="color:#777; font-size:.85rem;">Nessuna tariffa giornaliera per questa camera.</p>';
            return;
        }
        filtered.sort((a, b) => (a.date || '').localeCompare(b.date || ''));
        pricingRatesList.innerHTML = '';
        filtered.forEach(rate => {
            const row = document.createElement('div');
            row.style.cssText = 'display:flex; justify-content:space-between; align-items:center; gap:12px; padding:8px 12px; border:1px solid #373b3d; border-radius:6px; margin-bottom:6px;';
            const info = document.createElement('span');
            info.style.cssText = 'color:#d9c4af; font-size:.9rem;';
            info.textContent = `${formatDate(rate.date)} — ${formatCurrency(rate.price)}`;
            const actions = document.createElement('div');
            actions.style.cssText = 'display:flex; gap:6px;';
            const loadBtn = document.createElement('button');
            loadBtn.className = 'btn-action';
            loadBtn.textContent = 'Carica';
            loadBtn.addEventListener('click', () => {
                pricingDate.value = rate.date || '';
                pricingPrice.value = rate.price || '';
                selectedPricingDate = rate.date || '';
                showPanelMessage(pricingFeedback, `Tariffa del ${formatDate(rate.date)} caricata.`, 'success');
            });
            const delBtn = document.createElement('button');
            delBtn.className = 'btn-action btn-danger';
            delBtn.textContent = 'Elimina';
            delBtn.addEventListener('click', async () => {
                const roomId = selectedPricingRoomId;
                const date = rate.date || '';
                if (!roomId || !date) return;
                const confirmed = await showConfirmDialog({
                    title: 'Eliminare la tariffa?',
                    message: `${getBookingRoomInfo(Number(roomId))} · ${formatDate(date)}`,
                    confirmLabel: 'Elimina',
                    cancelLabel: 'Annulla'
                });
                if (confirmed !== 'confirm') return;
                try {
                    const response = await fetch(`${API_BASE_URL}/daily-rates`, {
                        method: 'DELETE',
                        headers: { 'Content-Type': 'application/json' },
                        body: JSON.stringify({ roomId: Number(roomId), date })
                    });
                    if (!response.ok) throw new Error(await readApiError(response));
                    showPanelMessage(pricingFeedback, `Tariffa del ${formatDate(date)} eliminata.`, 'success');
                    selectedPricingDate = null;
                    pricingDate.value = '';
                    pricingPrice.value = '';
                    loadPricingRates();
                } catch (error) {
                    showPanelMessage(pricingFeedback, `Eliminazione non riuscita: ${error.message}.`, 'error');
                }
            });
            actions.append(loadBtn, delBtn);
            row.append(info, actions);
            pricingRatesList.appendChild(row);
        });
    }

    // Fetch all daily rates from the API
    function loadPricingRates() {
        return fetch(`${API_BASE_URL}/daily-rates`)
            .then(res => {
                if (!res.ok) throw new Error(`HTTP ${res.status}`);
                return res.json();
            })
            .then(data => {
                ratesCache = Array.isArray(data) ? data : [];
                renderPricingRatesList();
                return true;
            })
            .catch(error => {
                if (pricingFeedback) {
                    showPanelMessage(pricingFeedback, `Endpoint /daily-rates non disponibile (${error.message}).`, 'error');
                }
                ratesCache = [];
                return false;
            });
    }

    // Render one dark card per room: name, current base price and inline base-price editor
    function renderPricingRoomCards() {
        if (!pricingRoomCards) return;
        pricingRoomCards.innerHTML = '';
        allRooms.forEach(room => {
            const id = Number(room.roomId ?? room.id);
            const name = room.roomName ?? room.name ?? room.roomCode ?? `Camera ${id}`;
            const basePrice = Number(roomsMap.get(id)?.pricePerNight ?? 0);
            const isSelected = Number(selectedPricingRoomId) === id;

            const card = document.createElement('div');
            card.className = 'pricing-room-card' + (isSelected ? ' active' : '');
            card.dataset.roomId = String(id);
            card.setAttribute('role', 'option');
            card.setAttribute('aria-selected', String(isSelected));
            card.tabIndex = 0;

            const nameEl = document.createElement('div');
            nameEl.className = 'pricing-room-card-name';
            nameEl.textContent = name;

            const priceEl = document.createElement('div');
            priceEl.className = 'pricing-room-card-price';
            priceEl.textContent = `${formatCurrency(basePrice)} / notte`;

            const actions = document.createElement('div');
            actions.className = 'pricing-room-card-actions';
            const input = document.createElement('input');
            input.type = 'number';
            input.min = '0';
            input.step = '0.50';
            input.value = basePrice.toFixed(2);
            input.setAttribute('aria-label', `Nuovo prezzo base per ${name}`);
            const saveBtn = document.createElement('button');
            saveBtn.className = 'btn-action';
            saveBtn.type = 'button';
            saveBtn.textContent = 'Salva';

            actions.append(input, saveBtn);
            card.append(nameEl, priceEl, actions);
            pricingRoomCards.appendChild(card);

            const chooseRoom = () => selectPricingRoom(id);
            card.addEventListener('click', chooseRoom);
            card.addEventListener('keydown', (e) => {
                if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); chooseRoom(); }
            });
            // Gli interni della card non devono cambiare la selezione
            input.addEventListener('click', (e) => e.stopPropagation());
            input.addEventListener('keydown', (e) => e.stopPropagation());
            saveBtn.addEventListener('click', (e) => {
                e.stopPropagation();
                saveRoomBasePrice(id, input);
            });
        });
    }

    // Select a room card: refresh the daily rates list and reset the rate form
    function selectPricingRoom(roomId) {
        const id = Number(roomId);
        if (!id) return;
        selectedPricingRoomId = id;
        if (pricingRoomCards) {
            pricingRoomCards.querySelectorAll('.pricing-room-card').forEach(card => {
                const active = Number(card.dataset.roomId) === id;
                card.classList.toggle('active', active);
                card.setAttribute('aria-selected', String(active));
            });
        }
        selectedPricingDate = null;
        if (pricingDate) pricingDate.value = '';
        if (pricingPrice) pricingPrice.value = '';
        setPricingStatus('Imposta una tariffa per la data selezionata');
        loadPricingRates();
    }

    // Persist the room base price via PUT /rooms/{id}/price
    async function saveRoomBasePrice(roomId, input) {
        const newPrice = Number(input.value);
        if (!Number.isFinite(newPrice) || newPrice < 0) {
            showPanelMessage(pricingFeedback, 'Inserisci un prezzo base valido (>= 0).', 'error');
            return;
        }
        try {
            const response = await fetch(`${API_BASE_URL}/rooms/${roomId}/price`, {
                method: 'PUT',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ newPrice })
            });
            if (!response.ok) throw new Error(await readApiError(response));
            const room = roomsMap.get(roomId);
            if (room) room.pricePerNight = newPrice;
            showPanelMessage(pricingFeedback, `Prezzo base aggiornato per ${getBookingRoomInfo(roomId)}: ${formatCurrency(newPrice)}.`, 'success');
            renderPricingRoomCards();
            renderPlanner();
        } catch (error) {
            showPanelMessage(pricingFeedback, `Aggiornamento prezzo base non riuscito: ${error.message}.`, 'error');
        }
    }

    // Update the status message
    function setPricingStatus(message) {
        if (!pricingStatus) return;
        pricingStatus.textContent = message;
    }

    // Adjust price by +/- delta
    function adjustPricingPrice(delta) {
        if (!pricingPrice) return;
        const current = Number(pricingPrice.value) || 0;
        const newValue = Math.max(0, current + delta);
        pricingPrice.value = newValue.toFixed(2);
        if (selectedPricingRoomId) {
            setPricingStatus(`Prezzo: ${newValue.toFixed(2)} €`);
        }
    }

    // Validate common fields
    function getPricingFields() {
        const roomId = selectedPricingRoomId;
        const date = pricingDate?.value;
        const price = pricingPrice?.value;
        if (!roomId || !date || !price) {
            showPanelMessage(pricingFeedback, 'Seleziona una camera e compila data e prezzo.', 'error');
            return null;
        }
        return { roomId: Number(roomId), date, price: Number(price) };
    }

    // Salva tariffa (POST: il backend esegue upsert, crea o aggiorna)
    if (pricingSave) {
        pricingSave.addEventListener('click', async () => {
            const fields = getPricingFields();
            if (!fields) return;
            const existing = ratesCache.find(r => Number(r.roomId ?? r.room_id) === fields.roomId && (r.date || '') === fields.date);
            if (existing) {
                const confirmed = await showConfirmDialog({
                    title: 'Tariffa già presente',
                    message: `Esiste già una tariffa (${formatCurrency(existing.price)}) per il ${formatDate(fields.date)}: sovrascriverla?`,
                    confirmLabel: 'Sovrascrivi',
                    cancelLabel: 'Annulla'
                });
                if (confirmed !== 'confirm') return;
            }
            try {
                const response = await fetch(`${API_BASE_URL}/daily-rates`, {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify(fields)
                });
                if (!response.ok) throw new Error(await readApiError(response));
                showPanelMessage(pricingFeedback, `Tariffa salvata per il ${formatDate(fields.date)}.`, 'success');
                setPricingStatus(`Tariffa salvata: ${formatDate(fields.date)} — ${formatCurrency(fields.price)}`);
                selectedPricingDate = null;
                pricingDate.value = '';
                pricingPrice.value = '';
                loadPricingRates();
            } catch (error) {
                showPanelMessage(pricingFeedback, `Salvataggio non riuscito: ${error.message}.`, 'error');
            }
        });
    }

    // Load all rates button
    if (pricingLoadAll) {
        pricingLoadAll.addEventListener('click', async () => {
            if (!selectedPricingRoomId) {
                showPanelMessage(pricingFeedback, 'Seleziona una camera.', 'error');
                return;
            }
            const loaded = await loadPricingRates();
            if (loaded) {
                showPanelMessage(pricingFeedback, 'Tariffe ricaricate.', 'success');
            }
        });
    }

    // +/- buttons
    if (pricingMinus) {
        pricingMinus.addEventListener('click', () => adjustPricingPrice(-5));
    }
    if (pricingPlus) {
        pricingPlus.addEventListener('click', () => adjustPricingPrice(5));
    }

    // Price input → update status live
    if (pricingPrice) {
        pricingPrice.addEventListener('input', () => {
            if (selectedPricingRoomId) {
                setPricingStatus(`Prezzo: ${Number(pricingPrice.value || 0).toFixed(2)} €`);
            }
        });
    }

    // Load pricing rates on init
    loadPricingRates();

    // Initial load
    fetchData();
});
