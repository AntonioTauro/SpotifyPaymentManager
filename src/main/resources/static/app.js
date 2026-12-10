const TOKEN_STORAGE_KEY = 'spotipay_session_token';

const AVATAR_GRADIENTS = [
    'linear-gradient(135deg, #4ade80, #16a34a)',
    'linear-gradient(135deg, #60a5fa, #2563eb)',
    'linear-gradient(135deg, #c084fc, #9333ea)',
    'linear-gradient(135deg, #fbbf24, #d97706)',
    'linear-gradient(135deg, #fb7185, #e11d48)',
    'linear-gradient(135deg, #2dd4bf, #0d9488)'
];

const state = {
    token: null,
    me: null,
    adminOverview: null,
    previewFriend: null // MeResponse quando l'admin è in modalità "Vedi come amico"
};

const $ = (id) => document.getElementById(id);

function showToast(message, isError = false) {
    const toast = $('toast');
    toast.textContent = message;
    toast.classList.toggle('error', isError);
    toast.classList.remove('hidden');
    clearTimeout(showToast._timer);
    showToast._timer = setTimeout(() => toast.classList.add('hidden'), 3400);
}

function formatEur(value) {
    const num = Number(value || 0);
    return num.toLocaleString('it-IT', { minimumFractionDigits: 2, maximumFractionDigits: 2 }) + ' €';
}

function formatDate(iso) {
    if (!iso) return '';
    return new Date(iso).toLocaleDateString('it-IT', { day: '2-digit', month: 'short', year: 'numeric' });
}

function translateTxType(type) {
    switch (type) {
        case 'MONTHLY_FEE': return 'Quota mensile';
        case 'PAYMENT': return 'Pagamento';
        case 'ADJUSTMENT': return 'Rettifica saldo';
        default: return type;
    }
}

function escapeHtml(str) {
    return String(str || '')
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;');
}

function getInitials(name) {
    const parts = String(name || '?').trim().split(/\s+/);
    if (parts.length >= 2) {
        return (parts[0][0] + parts[1][0]).toUpperCase();
    }
    return parts[0].slice(0, 2).toUpperCase();
}

function getAvatarGradient(name) {
    let hash = 0;
    const s = String(name || '');
    for (let i = 0; i < s.length; i++) {
        hash = s.charCodeAt(i) + ((hash << 5) - hash);
    }
    return AVATAR_GRADIENTS[Math.abs(hash) % AVATAR_GRADIENTS.length];
}

function parseAmount(raw) {
    const normalized = String(raw || '').trim().replace(',', '.');
    const num = Number(normalized);
    if (!Number.isFinite(num)) {
        throw new Error('Inserisci un numero valido (es. 3,50)');
    }
    return normalized;
}

// --- Modale custom ---
function openModal(title, contentHtml, onMount) {
    $('modal-title').textContent = title;
    $('modal-body').innerHTML = contentHtml;
    $('modal-backdrop').classList.remove('hidden');
    if (onMount) onMount($('modal-body'));
}

function closeModal() {
    $('modal-backdrop').classList.add('hidden');
    $('modal-body').innerHTML = '';
}

$('modal-close').addEventListener('click', closeModal);
$('modal-backdrop').addEventListener('click', (e) => {
    if (e.target === $('modal-backdrop')) closeModal();
});

// --- API Client ---
async function apiFetch(path, options = {}) {
    const headers = Object.assign({ 'Content-Type': 'application/json' }, options.headers || {});
    if (state.token) {
        headers['X-Access-Token'] = state.token;
    }
    const response = await fetch(path, Object.assign({}, options, { headers }));
    const data = await response.json().catch(() => ({}));
    if (!response.ok) {
        if (response.status === 401) {
            clearSession();
        }
        throw new Error(data.error || `Errore HTTP ${response.status}`);
    }
    return data;
}

function clearSession() {
    localStorage.removeItem(TOKEN_STORAGE_KEY);
    state.token = null;
    state.me = null;
    state.adminOverview = null;
    state.previewFriend = null;
    renderLoginView();
}

// --- Rendering ---
function renderLoginView() {
    $('view-login').classList.remove('hidden');
    $('view-app').classList.add('hidden');
    $('btn-logout').classList.add('hidden');
    $('btn-refresh').classList.add('hidden');
    $('btn-change-pin').classList.add('hidden');
    $('topbar-role').classList.add('hidden');
}

function renderApp() {
    $('view-login').classList.add('hidden');
    $('view-app').classList.remove('hidden');
    $('btn-logout').classList.remove('hidden');
    $('btn-refresh').classList.remove('hidden');
    $('btn-change-pin').classList.toggle('hidden', Boolean(state.previewFriend));
    $('topbar-role').classList.remove('hidden');
    $('topbar-role').textContent = state.me.admin ? 'Amministratore' : 'Membro del gruppo';

    if (state.previewFriend) {
        $('preview-banner').classList.remove('hidden');
        $('preview-name').textContent = state.previewFriend.name;
        $('section-admin').classList.add('hidden');
        $('section-me').classList.remove('hidden');
        $('push-banner').classList.add('hidden');
        renderFriendView(state.previewFriend, true);
        return;
    }

    $('preview-banner').classList.add('hidden');
    renderPushBanner();

    if (state.me.admin) {
        $('section-me').classList.add('hidden');
        $('section-admin').classList.remove('hidden');
        renderAdminSection();
    } else {
        $('section-admin').classList.add('hidden');
        $('section-me').classList.remove('hidden');
        renderFriendView(state.me, false);
    }
}

function renderFriendView(profile, isPreview) {
    $('me-name').textContent = profile.name;
    const avatar = $('me-avatar');
    avatar.textContent = getInitials(profile.name);
    avatar.style.background = getAvatarGradient(profile.name);

    const badge = $('me-status-badge');
    badge.textContent = profile.active ? 'Attivo' : 'Disattivato';
    badge.className = 'pill ' + (profile.active ? 'pill-ok' : 'pill-muted');

    const balNum = Number(profile.balance);
    const heroCard = $('balance-card');
    heroCard.className = 'hero-card ' + (balNum < 0 ? 'negative' : 'positive');

    $('me-balance').textContent = formatEur(balNum);
    $('me-monthly-fee').textContent = formatEur(profile.monthlyFee);
    $('me-balance-hint').textContent = balNum < 0
        ? `Sei in debito di ${formatEur(Math.abs(balNum))}.`
        : 'Sei in pari con le quote!';

    $('me-payment-info').textContent = profile.paymentInfo;

    // Chip importi rapidi (1, 2, 3 mensilità)
    const fee = Number(profile.monthlyFee || 3.5);
    const chipsBox = $('quick-amounts');
    chipsBox.innerHTML = '';
    [1, 2, 3].forEach((months) => {
        const val = (fee * months).toFixed(2);
        const btn = document.createElement('button');
        btn.type = 'button';
        btn.className = 'chip-btn';
        btn.textContent = `${months} ${months === 1 ? 'mese' : 'mesi'} · ${formatEur(val)}`;
        btn.disabled = isPreview;
        btn.addEventListener('click', () => {
            $('input-pay-amount').value = val.replace('.', ',');
            $('input-pay-amount').focus();
        });
        chipsBox.appendChild(btn);
    });

    $('input-pay-amount').disabled = isPreview;
    $('btn-send-payment').disabled = isPreview;
    $('btn-send-payment').textContent = isPreview ? 'Anteprima' : 'Invia';

    // Richieste in attesa
    const pendingBox = $('me-pending-list');
    pendingBox.innerHTML = '';
    if (profile.pendingRequests && profile.pendingRequests.length > 0) {
        profile.pendingRequests.forEach((req) => {
            const div = document.createElement('div');
            div.className = 'pending-item';
            div.innerHTML = `
                <div class="friend-top">
                    <strong>In attesa: ${formatEur(req.amount)}</strong>
                    <span class="pill pill-warn">In verifica</span>
                </div>
                <span class="muted small">Inviata il ${formatDate(req.createdAt)}</span>
            `;
            pendingBox.appendChild(div);
        });
    }

    // Ultimi movimenti
    const txBox = $('me-transactions');
    txBox.innerHTML = '';
    if (!profile.recentTransactions || profile.recentTransactions.length === 0) {
        txBox.innerHTML = '<p class="muted small">Nessun movimento registrato.</p>';
        return;
    }

    profile.recentTransactions.forEach((tx) => {
        const num = Number(tx.amount);
        const div = document.createElement('div');
        div.className = 'tx-item';
        div.innerHTML = `
            <div>
                <div><strong>${translateTxType(tx.type)}</strong></div>
                <div class="muted small">${formatDate(tx.date)}</div>
            </div>
            <div class="tx-amount ${num < 0 ? 'negative' : 'positive'}">
                ${num > 0 ? '+' : ''}${formatEur(num)}
            </div>
        `;
        txBox.appendChild(div);
    });
}

function renderAdminSection() {
    const overview = state.adminOverview;
    if (!overview) return;

    $('admin-total-debt').textContent = formatEur(overview.totalDebtToRecover);
    $('admin-active-count').textContent = String(overview.activeMembersCount);
    $('admin-pending-count').textContent = String(overview.pendingRequests.length);

    const pendingBox = $('admin-pending-requests');
    pendingBox.innerHTML = '';
    if (overview.pendingRequests.length === 0) {
        pendingBox.innerHTML = '<p class="muted small">Nessuna richiesta in attesa.</p>';
    } else {
        overview.pendingRequests.forEach((req) => {
            const item = document.createElement('div');
            item.className = 'pending-item';
            item.innerHTML = `
                <div class="friend-top">
                    <strong>${escapeHtml(req.friendName)}</strong>
                    <strong class="tx-amount positive">${formatEur(req.amount)}</strong>
                </div>
                <span class="muted small">Inviata il ${formatDate(req.createdAt)}</span>
                <div class="actions-row">
                    <button class="btn-primary small-btn" data-approve="${req.id}">✓ Approva</button>
                    <button class="btn-danger small-btn" data-reject="${req.id}">✕ Rifiuta</button>
                </div>
            `;
            pendingBox.appendChild(item);
        });
    }

    const friendsBox = $('admin-friends-list');
    friendsBox.innerHTML = '';
    overview.friends.forEach((f) => {
        const balNum = Number(f.balance);
        const card = document.createElement('div');
        card.className = 'friend-card';
        card.innerHTML = `
            <div class="friend-top">
                <div class="friend-identity">
                    <div class="avatar" style="background:${getAvatarGradient(f.name)}">${getInitials(f.name)}</div>
                    <div style="min-width:0">
                        <div class="friend-name">${escapeHtml(f.name)}</div>
                        <div class="badges-row" style="margin-top:4px">
                            ${f.admin ? '<span class="pill pill-indigo">Admin</span>' : ''}
                            <span class="pill ${f.active ? 'pill-ok' : 'pill-muted'}">${f.active ? 'Attivo' : 'Disattivato'}</span>
                            ${f.hasTelegram ? '<span class="pill pill-muted">Telegram</span>' : '<span class="pill pill-warn">Solo WebApp</span>'}
                            ${f.pushSubscribed ? '<span class="pill pill-ok">Push</span>' : ''}
                        </div>
                    </div>
                </div>
                <div class="friend-balance tx-amount ${balNum < 0 ? 'negative' : 'positive'}">${formatEur(balNum)}</div>
            </div>
            <div class="actions-row">
                <button class="btn-primary small-btn" data-pay-friend="${f.id}" data-friend-name="${escapeHtml(f.name)}">+ Pagamento</button>
                <button class="btn-secondary" data-preview-friend="${f.id}">👁️ Vedi come</button>
                <button class="btn-secondary" data-remind-friend="${f.id}" data-friend-name="${escapeHtml(f.name)}">🔔 Sollecita</button>
                <button class="btn-secondary" data-set-balance="${f.id}" data-friend-name="${escapeHtml(f.name)}" data-current="${f.balance}">Saldo</button>
                <button class="btn-secondary" data-edit-friend="${f.id}" data-friend-name="${escapeHtml(f.name)}" data-tg="${f.telegramUserId || ''}">Modifica</button>
                <button class="btn-secondary" data-set-password="${f.id}" data-friend-name="${escapeHtml(f.name)}">PIN</button>
                <button class="btn-secondary" data-toggle-active="${f.id}" data-next-active="${!f.active}">${f.active ? 'Disattiva' : 'Attiva'}</button>
                <button class="btn-danger" data-delete-friend="${f.id}" data-friend-name="${escapeHtml(f.name)}" data-balance="${f.balance}">Elimina</button>
            </div>
        `;
        friendsBox.appendChild(card);
    });
}

// --- Notifiche Web Push ---
function isIosDevice() {
    return /iPad|iPhone|iPod/.test(navigator.userAgent) && !window.MSStream;
}

function isStandaloneMode() {
    return window.matchMedia('(display-mode: standalone)').matches || window.navigator.standalone === true;
}

function renderPushBanner() {
    const banner = $('push-banner');
    const btn = $('btn-enable-push');
    const title = $('push-title');
    const subtitle = $('push-subtitle');

    if (!state.me.pushConfigured) {
        banner.classList.add('hidden');
        return;
    }

    if (state.me.pushSubscribed && Notification.permission === 'granted') {
        banner.classList.add('hidden');
        return;
    }

    banner.classList.remove('hidden');

    if (isIosDevice() && !isStandaloneMode()) {
        title.textContent = 'Installa SpotiPay su iPhone';
        subtitle.textContent = 'Premi Condividi → "Aggiungi alla schermata Home", poi apri l\'app dall\'icona per attivare le notifiche.';
        btn.classList.add('hidden');
        return;
    }

    if (!('serviceWorker' in navigator) || !('PushManager' in window)) {
        banner.classList.add('hidden');
        return;
    }

    title.textContent = 'Attiva le notifiche';
    subtitle.textContent = 'Ricevi conferme e promemoria direttamente sul telefono.';
    btn.classList.remove('hidden');
}

function urlBase64ToUint8Array(base64String) {
    const padding = '='.repeat((4 - (base64String.length % 4)) % 4);
    const base64 = (base64String + padding).replace(/-/g, '+').replace(/_/g, '/');
    const rawData = window.atob(base64);
    const outputArray = new Uint8Array(rawData.length);
    for (let i = 0; i < rawData.length; ++i) {
        outputArray[i] = rawData.charCodeAt(i);
    }
    return outputArray;
}

async function enableWebPush() {
    try {
        const permission = await Notification.requestPermission();
        if (permission !== 'granted') {
            showToast('Permesso notifiche negato', true);
            return;
        }
        const reg = await navigator.serviceWorker.register('/sw.js');
        await navigator.serviceWorker.ready;

        const keyRes = await apiFetch('/api/push/vapid-public-key');
        if (!keyRes.configured || !keyRes.publicKey) {
            showToast('Chiavi VAPID non configurate sul server', true);
            return;
        }

        let sub = await reg.pushManager.getSubscription();
        if (!sub) {
            sub = await reg.pushManager.subscribe({
                userVisibleOnly: true,
                applicationServerKey: urlBase64ToUint8Array(keyRes.publicKey)
            });
        }

        const subJson = sub.toJSON();
        await apiFetch('/api/push/subscribe', {
            method: 'POST',
            body: JSON.stringify({
                endpoint: subJson.endpoint,
                p256dh: subJson.keys.p256dh,
                auth: subJson.keys.auth
            })
        });

        showToast('Notifiche Push attivate!');
        await refreshAll();
    } catch (err) {
        showToast(err.message || 'Errore attivazione notifiche', true);
    }
}

// --- Caricamento dati ---
let isRefreshing = false;

async function refreshAll() {
    if (!state.token) {
        renderLoginView();
        return;
    }
    if (isRefreshing) {
        return;
    }
    isRefreshing = true;
    try {
        state.me = await apiFetch('/api/me');
        if (state.me.admin) {
            state.adminOverview = await apiFetch('/api/admin/overview');
            if (state.previewFriend) {
                state.previewFriend = await apiFetch(`/api/admin/friends/${state.previewFriend.id}/preview`);
            }
        }
        renderApp();
    } catch (err) {
        showToast(err.message, true);
        if (!state.token) {
            renderLoginView();
        }
    } finally {
        isRefreshing = false;
    }
}

// --- Event Listeners ---
$('login-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const name = $('input-login-name').value.trim();
    const password = $('input-login-password').value;
    if (!name || !password) return;

    const btn = $('btn-login-submit');
    btn.disabled = true;
    btn.textContent = 'Accesso in corso...';

    try {
        const res = await apiFetch('/api/auth/login', {
            method: 'POST',
            body: JSON.stringify({ name, password })
        });
        state.token = res.token;
        localStorage.setItem(TOKEN_STORAGE_KEY, res.token);
        $('input-login-password').value = '';
        await refreshAll();
    } catch (err) {
        showToast(err.message, true);
    } finally {
        btn.disabled = false;
        btn.textContent = 'Entra';
    }
});

$('btn-logout').addEventListener('click', () => {
    clearSession();
    showToast('Disconnesso');
});

$('btn-refresh').addEventListener('click', () => refreshAll());
$('btn-enable-push').addEventListener('click', () => enableWebPush());

$('btn-exit-preview').addEventListener('click', () => {
    state.previewFriend = null;
    renderApp();
});

$('btn-change-pin').addEventListener('click', () => {
    openModal('Cambia il tuo PIN / Password', `
        <form id="modal-own-pin-form" class="stack">
            <label class="field">
                <span>PIN / Password attuale</span>
                <input id="m-cur-pass" type="password" required autofocus>
            </label>
            <label class="field">
                <span>Nuovo PIN / Password (min. 4 caratteri)</span>
                <input id="m-new-own-pass" type="password" required>
            </label>
            <button type="submit" class="btn-primary btn-full">Aggiorna PIN</button>
        </form>
    `, (container) => {
        container.querySelector('#modal-own-pin-form').addEventListener('submit', async (ev) => {
            ev.preventDefault();
            try {
                const currentPassword = container.querySelector('#m-cur-pass').value;
                const newPassword = container.querySelector('#m-new-own-pass').value.trim();
                const res = await apiFetch('/api/me/password', {
                    method: 'PUT',
                    body: JSON.stringify({ currentPassword, newPassword })
                });
                if (res.token) {
                    state.token = res.token;
                    localStorage.setItem(TOKEN_STORAGE_KEY, res.token);
                }
                closeModal();
                showToast('PIN aggiornato con successo!');
            } catch (err) {
                showToast(err.message, true);
            }
        });
    });
});

$('payment-request-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    if (state.previewFriend) return;
    try {
        const amount = parseAmount($('input-pay-amount').value);
        await apiFetch('/api/me/payment-requests', {
            method: 'POST',
            body: JSON.stringify({ amount })
        });
        $('input-pay-amount').value = '';
        showToast('Richiesta inviata ad Antonio!');
        await refreshAll();
    } catch (err) {
        showToast(err.message, true);
    }
});

// Addebito mensile manuale (idempotente)
$('btn-run-monthly').addEventListener('click', () => {
    openModal('Addebita quota mensile', `
        <p class="muted small">Addebita la quota del mese corrente a tutti i membri attivi che non l'hanno ancora ricevuta. Chi ha già la quota di questo mese verrà saltato automaticamente.</p>
        <button id="btn-confirm-monthly" type="button" class="btn-primary btn-full">Esegui controllo e addebito</button>
    `, (container) => {
        container.querySelector('#btn-confirm-monthly').addEventListener('click', async () => {
            try {
                const res = await apiFetch('/api/admin/monthly-fee/run', { method: 'POST' });
                closeModal();
                showToast(`Mese ${res.month}: addebitati ${res.chargedCount}, già coperti ${res.skippedCount}`);
                await refreshAll();
            } catch (err) {
                showToast(err.message, true);
            }
        });
    });
});

// Modale: Nuovo membro (PIN casuale a 4 cifre pre-generato)
$('btn-open-add-friend').addEventListener('click', () => {
    const randomPin = String(Math.floor(1000 + Math.random() * 9000));
    openModal('Nuovo membro', `
        <form id="modal-add-friend-form" class="stack">
            <label class="field">
                <span>Nome</span>
                <input id="m-name" type="text" placeholder="Es. Marco" required>
            </label>
            <label class="field">
                <span>PIN o Password iniziale (generato a caso, modificabile)</span>
                <input id="m-pass" type="text" value="${randomPin}" placeholder="Almeno 4 caratteri" required>
            </label>
            <label class="field">
                <span>Saldo iniziale (€)</span>
                <input id="m-balance" type="text" inputmode="decimal" value="0">
            </label>
            <label class="field">
                <span>ID Telegram (opzionale)</span>
                <input id="m-tg" type="number" placeholder="Lascia vuoto se non ha Telegram">
            </label>
            <button type="submit" class="btn-primary btn-full">Aggiungi membro</button>
        </form>
    `, (container) => {
        container.querySelector('#modal-add-friend-form').addEventListener('submit', async (e) => {
            e.preventDefault();
            try {
                const name = container.querySelector('#m-name').value.trim();
                const password = container.querySelector('#m-pass').value.trim();
                const initialBalance = parseAmount(container.querySelector('#m-balance').value || '0');
                const tgRaw = container.querySelector('#m-tg').value.trim();

                await apiFetch('/api/admin/friends', {
                    method: 'POST',
                    body: JSON.stringify({
                        name,
                        password,
                        initialBalance,
                        telegramUserId: tgRaw ? Number(tgRaw) : null
                    })
                });
                closeModal();
                showToast(`${name} aggiunto!`);
                await refreshAll();
            } catch (err) {
                showToast(err.message, true);
            }
        });
    });
});

// Azioni Admin (delegazione eventi)
$('section-admin').addEventListener('click', async (e) => {
    const btn = e.target.closest('button');
    if (!btn) return;

    try {
        if (btn.dataset.approve) {
            await apiFetch(`/api/admin/payment-requests/${btn.dataset.approve}/approve`, { method: 'POST' });
            showToast('Pagamento approvato!');
            await refreshAll();
        } else if (btn.dataset.reject) {
            await apiFetch(`/api/admin/payment-requests/${btn.dataset.reject}/reject`, { method: 'POST' });
            showToast('Richiesta rifiutata');
            await refreshAll();
        } else if (btn.dataset.previewFriend) {
            state.previewFriend = await apiFetch(`/api/admin/friends/${btn.dataset.previewFriend}/preview`);
            renderApp();
        } else if (btn.dataset.payFriend) {
            const friendId = btn.dataset.payFriend;
            const name = btn.dataset.friendName;
            openModal(`Registra pagamento · ${name}`, `
                <form id="modal-pay-form" class="stack">
                    <label class="field">
                        <span>Importo ricevuto (€)</span>
                        <input id="m-amount" type="text" inputmode="decimal" placeholder="Es. 3,50" required autofocus>
                    </label>
                    <button type="submit" class="btn-primary btn-full">Conferma pagamento</button>
                </form>
            `, (container) => {
                container.querySelector('#modal-pay-form').addEventListener('submit', async (ev) => {
                    ev.preventDefault();
                    try {
                        const amount = parseAmount(container.querySelector('#m-amount').value);
                        await apiFetch(`/api/admin/friends/${friendId}/payments`, {
                            method: 'POST',
                            body: JSON.stringify({ amount })
                        });
                        closeModal();
                        showToast('Pagamento registrato!');
                        await refreshAll();
                    } catch (err) {
                        showToast(err.message, true);
                    }
                });
            });
        } else if (btn.dataset.setBalance) {
            const friendId = btn.dataset.setBalance;
            const name = btn.dataset.friendName;
            const current = btn.dataset.current;
            openModal(`Imposta saldo · ${name}`, `
                <form id="modal-bal-form" class="stack">
                    <label class="field">
                        <span>Nuovo saldo (€)</span>
                        <input id="m-bal" type="text" inputmode="decimal" value="${escapeHtml(current)}" required autofocus>
                    </label>
                    <button type="submit" class="btn-primary btn-full">Aggiorna saldo</button>
                </form>
            `, (container) => {
                container.querySelector('#modal-bal-form').addEventListener('submit', async (ev) => {
                    ev.preventDefault();
                    try {
                        const balance = parseAmount(container.querySelector('#m-bal').value);
                        await apiFetch(`/api/admin/friends/${friendId}/balance`, {
                            method: 'PUT',
                            body: JSON.stringify({ balance })
                        });
                        closeModal();
                        showToast('Saldo aggiornato!');
                        await refreshAll();
                    } catch (err) {
                        showToast(err.message, true);
                    }
                });
            });
        } else if (btn.dataset.setPassword) {
            const friendId = btn.dataset.setPassword;
            const name = btn.dataset.friendName;
            openModal(`Cambia PIN / Password · ${name}`, `
                <form id="modal-pin-form" class="stack">
                    <label class="field">
                        <span>Nuovo PIN o Password (min. 4 caratteri)</span>
                        <input id="m-new-pass" type="text" placeholder="Es. 4321" required autofocus>
                    </label>
                    <button type="submit" class="btn-primary btn-full">Salva nuovo PIN</button>
                </form>
            `, (container) => {
                container.querySelector('#modal-pin-form').addEventListener('submit', async (ev) => {
                    ev.preventDefault();
                    try {
                        const password = container.querySelector('#m-new-pass').value.trim();
                        await apiFetch(`/api/admin/friends/${friendId}/password`, {
                            method: 'PUT',
                            body: JSON.stringify({ password })
                        });
                        closeModal();
                        showToast('PIN/Password aggiornato!');
                    } catch (err) {
                        showToast(err.message, true);
                    }
                });
            });
        } else if (btn.dataset.toggleActive) {
            const active = btn.dataset.nextActive === 'true';
            await apiFetch(`/api/admin/friends/${btn.dataset.toggleActive}/active`, {
                method: 'PATCH',
                body: JSON.stringify({ active })
            });
            showToast(active ? 'Utente attivato' : 'Utente disattivato');
            await refreshAll();
        } else if (btn.dataset.remindFriend) {
            const name = btn.dataset.friendName;
            await apiFetch(`/api/admin/friends/${btn.dataset.remindFriend}/remind`, { method: 'POST' });
            showToast(`Sollecito inviato a ${name}!`);
        } else if (btn.dataset.editFriend) {
            const friendId = btn.dataset.editFriend;
            const currentName = btn.dataset.friendName;
            const currentTg = btn.dataset.tg || '';
            openModal(`Modifica · ${currentName}`, `
                <form id="modal-edit-friend-form" class="stack">
                    <label class="field">
                        <span>Nome</span>
                        <input id="m-edit-name" type="text" value="${escapeHtml(currentName)}" required autofocus>
                    </label>
                    <label class="field">
                        <span>ID Telegram (lascia vuoto per rimuoverlo)</span>
                        <input id="m-edit-tg" type="number" value="${escapeHtml(currentTg)}" placeholder="Opzionale">
                    </label>
                    <button type="submit" class="btn-primary btn-full">Salva modifiche</button>
                </form>
            `, (container) => {
                container.querySelector('#modal-edit-friend-form').addEventListener('submit', async (ev) => {
                    ev.preventDefault();
                    try {
                        const name = container.querySelector('#m-edit-name').value.trim();
                        const tgRaw = container.querySelector('#m-edit-tg').value.trim();
                        await apiFetch(`/api/admin/friends/${friendId}`, {
                            method: 'PUT',
                            body: JSON.stringify({
                                name,
                                telegramUserId: tgRaw ? Number(tgRaw) : null
                            })
                        });
                        closeModal();
                        showToast('Membro aggiornato!');
                        await refreshAll();
                    } catch (err) {
                        showToast(err.message, true);
                    }
                });
            });
        } else if (btn.dataset.deleteFriend) {
            const friendId = btn.dataset.deleteFriend;
            const name = btn.dataset.friendName;
            const balance = Number(btn.dataset.balance || 0);
            const debtWarning = balance < 0
                ? `<p class="info-box" style="border-color:rgba(244,63,94,0.5);color:#fda4af">⚠️ Attenzione: <strong>${escapeHtml(name)}</strong> ha ancora un debito di <strong>${formatEur(Math.abs(balance))}</strong>!</p>`
                : '';
            openModal(`Elimina ${name}`, `
                ${debtWarning}
                <p class="muted small">Questa operazione elimina definitivamente <strong>${escapeHtml(name)}</strong>, il suo storico movimenti e le sue notifiche dal database. Non è reversibile.</p>
                <div class="actions-row" style="justify-content:flex-end">
                    <button id="btn-cancel-delete" type="button" class="btn-secondary">Annulla</button>
                    <button id="btn-confirm-delete" type="button" class="btn-danger">Elimina definitivamente</button>
                </div>
            `, (container) => {
                container.querySelector('#btn-cancel-delete').addEventListener('click', closeModal);
                container.querySelector('#btn-confirm-delete').addEventListener('click', async () => {
                    try {
                        await apiFetch(`/api/admin/friends/${friendId}`, { method: 'DELETE' });
                        closeModal();
                        showToast(`${name} eliminato dal database`);
                        await refreshAll();
                    } catch (err) {
                        showToast(err.message, true);
                    }
                });
            });
        }
    } catch (err) {
        showToast(err.message, true);
    }
});

// --- Bootstrap ---
if ('serviceWorker' in navigator) {
    navigator.serviceWorker.register('/sw.js').catch(() => {});
    navigator.serviceWorker.addEventListener('message', (event) => {
        if (event.data && event.data.type === 'PUSH_RECEIVED' && state.token) {
            refreshAll();
        }
    });
}

document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'visible' && state.token) {
        refreshAll();
    }
});

state.token = localStorage.getItem(TOKEN_STORAGE_KEY);
refreshAll();
