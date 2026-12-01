const state = {
    token: localStorage.getItem('tickethub_token') || null,
    user: JSON.parse(localStorage.getItem('tickethub_user') || 'null')
};

async function api(path, { method = 'GET', body, token = state.token } = {}) {
    const headers = {
        'Content-Type': 'application/json',
        'ngrok-skip-browser-warning': 'true'
    };

    if (token) {
        headers.Authorization = 'Bearer ' + token;
    }

    const res = await fetch(path, {
        method,
        headers,
        body: body !== undefined ? JSON.stringify(body) : undefined
    });

    const text = await res.text();
    let data = null;
    try {
        data = text ? JSON.parse(text) : null;
    } catch (e) {
    }

    if (!res.ok) {
        if (res.status === 401 && token === state.token && state.token && !path.startsWith('/api/auth/')) {
            logout('Session expired or token rejected - please log in again.');
        }
        const defaultMessages = {
            401: 'Unauthorized',
            403: 'Forbidden',
            409: 'Conflict'
        };
        const message = (data && data.message) || defaultMessages[res.status] || ('HTTP ' + res.status);
        const err = new Error(message);
        err.status = res.status;
        err.data = data;
        throw err;
    }

    return data;
}

function showToast(message, type = 'info') {
    const toast = document.getElementById('toast');
    toast.textContent = message;
    toast.className = 'toast ' + type;
    clearTimeout(toast._timer);
    toast._timer = setTimeout(() => {
        toast.classList.add('hidden');
    }, 4000);
}

function setAuth(authData) {
    state.token = authData.token;
    state.user = {
        username: authData.username,
        fullName: authData.fullName,
        role: authData.role
    };
    localStorage.setItem('tickethub_token', state.token);
    localStorage.setItem('tickethub_user', JSON.stringify(state.user));
    renderApp();
}

function logout(message) {
    state.token = null;
    state.user = null;
    localStorage.removeItem('tickethub_token');
    localStorage.removeItem('tickethub_user');
    renderApp();
    if (message) {
        showToast(message, 'error');
    }
}

function openModal(title, html) {
    document.getElementById('modalTitle').textContent = title;
    document.getElementById('modalBody').innerHTML = html;
    document.getElementById('modalOverlay').classList.remove('hidden');
}

function closeModal() {
    document.getElementById('modalOverlay').classList.add('hidden');
}

function escapeHtml(str) {
    return String(str ?? '')
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;');
}

function renderApp() {
    const authSection = document.getElementById('authSection');
    const appSection = document.getElementById('appSection');
    const userControls = document.getElementById('userControls');

    if (!state.token || !state.user) {
        authSection.classList.remove('hidden');
        appSection.classList.add('hidden');
        userControls.classList.add('hidden');
        return;
    }

    authSection.classList.add('hidden');
    appSection.classList.remove('hidden');
    userControls.classList.remove('hidden');
    document.getElementById('userBadge').textContent = `${state.user.username} (${state.user.role})`;

    const isAdmin = state.user.role === 'ADMIN';
    const isStaff = isAdmin || state.user.role === 'ORGANIZER';

    document.querySelectorAll('.admin-only').forEach(el => el.classList.toggle('hidden', !isAdmin));
    document.querySelectorAll('.staff-only').forEach(el => el.classList.toggle('hidden', !isStaff));

    switchView('events');
}

function switchView(viewName) {
    document.querySelectorAll('.nav-tab').forEach(tab => {
        tab.classList.toggle('active', tab.dataset.view === viewName);
    });
    document.querySelectorAll('.view').forEach(view => {
        view.classList.toggle('hidden', view.id !== viewName + 'View');
    });

    if (viewName === 'events') loadEvents();
    if (viewName === 'reservations') loadReservations();
    if (viewName === 'users') loadUsers();
    if (viewName === 'stats') loadStats();
    if (viewName === 'jwt') renderJwt();
}

async function loadEvents(keyword = '') {
    try {
        const query = keyword ? `?keyword=${encodeURIComponent(keyword)}` : '';
        const events = await api('/api/events' + query);
        const grid = document.getElementById('eventsGrid');
        if (!events.length) {
            grid.innerHTML = '<div class="card">No events found.</div>';
            return;
        }

        const isAdmin = state.user.role === 'ADMIN';
        const isOrganizer = state.user.role === 'ORGANIZER';
        const isCustomer = state.user.role === 'CUSTOMER';

        grid.innerHTML = events.map(ev => {
            const booked = ev.totalSeats - ev.availableSeats;
            const pct = ev.totalSeats > 0 ? Math.round((booked / ev.totalSeats) * 100) : 0;
            const canEdit = isAdmin || (isOrganizer && ev.organizerUsername === state.user.username);
            const dateStr = ev.dateTime ? new Date(ev.dateTime).toLocaleString() : '';

            return `
                <div class="card event-card">
                    <div class="event-header">
                        <h3>${escapeHtml(ev.eventName)}</h3>
                        <span class="pill ${ev.availableSeats === 0 ? 'sold-out' : ''}">
                            ${ev.availableSeats} available
                        </span>
                    </div>
                    <div class="meta">${escapeHtml(ev.venue)}</div>
                    <div class="meta">${escapeHtml(dateStr)}</div>
                    <div class="meta">Organizer: ${escapeHtml(ev.organizerUsername)}</div>
                    <p>${escapeHtml(ev.description || '')}</p>
                    <div class="meter"><div class="meter-fill" style="width:${pct}%"></div></div>
                    <div class="meta">${booked}/${ev.totalSeats} booked &bull; Rs. ${Number(ev.ticketPrice).toFixed(2)}</div>
                    <div class="card-footer">
                        <div class="actions">
                            ${isCustomer && ev.availableSeats > 0 ? `<button class="btn btn-primary btn-sm" onclick='openBookModal(${JSON.stringify(ev)})'>Book</button>` : ''}
                            ${canEdit ? `<button class="btn btn-secondary btn-sm" onclick='openEventModal(${JSON.stringify(ev)})'>Edit</button>` : ''}
                            ${isAdmin ? `<button class="btn btn-danger btn-sm" onclick="deleteEvent('${ev.id}')">Delete</button>` : ''}
                        </div>
                    </div>
                </div>
            `;
        }).join('');
    } catch (err) {
        showToast(err.message, 'error');
    }
}

function openBookModal(ev) {
    openModal(`Book: ${ev.eventName}`, `
        <form id="bookForm" class="form">
            <div class="form-group">
                <label>Number of Seats (1-10)</label>
                <input id="bookSeats" type="number" min="1" max="10" value="1" required>
            </div>
            <button class="btn btn-primary" type="submit">Confirm Booking</button>
        </form>
    `);
    document.getElementById('bookForm').onsubmit = async (e) => {
        e.preventDefault();
        try {
            const numberOfSeats = parseInt(document.getElementById('bookSeats').value, 10);
            await api('/api/reservations', {
                method: 'POST',
                body: { eventId: ev.id, numberOfSeats }
            });
            closeModal();
            showToast('Reservation confirmed', 'success');
            loadEvents(document.getElementById('searchInput').value.trim());
        } catch (err) {
            showToast(err.message, 'error');
        }
    };
}

function openEventModal(ev = null) {
    const isEdit = Boolean(ev);
    const dtVal = ev && ev.dateTime ? ev.dateTime.slice(0, 16) : '';
    openModal(isEdit ? 'Edit Event' : 'New Event', `
        <form id="eventForm" class="form">
            <div class="form-group">
                <label>Event Name</label>
                <input id="evTitle" type="text" value="${escapeHtml(ev?.eventName || '')}" required>
            </div>
            <div class="form-group">
                <label>Description</label>
                <textarea id="evDesc" rows="2">${escapeHtml(ev?.description || '')}</textarea>
            </div>
            <div class="form-group">
                <label>Venue</label>
                <input id="evVenue" type="text" value="${escapeHtml(ev?.venue || '')}" required>
            </div>
            <div class="form-group">
                <label>Date & Time</label>
                <input id="evDate" type="datetime-local" value="${escapeHtml(dtVal)}" required>
            </div>
            <div class="form-group">
                <label>Total Seats</label>
                <input id="evSeats" type="number" min="1" value="${ev?.totalSeats || 50}" required>
            </div>
            <div class="form-group">
                <label>Ticket Price</label>
                <input id="evPrice" type="number" min="0" step="0.01" value="${ev?.ticketPrice || 1000}" required>
            </div>
            <button class="btn btn-primary" type="submit">${isEdit ? 'Save Changes' : 'Create Event'}</button>
        </form>
    `);
    document.getElementById('eventForm').onsubmit = async (e) => {
        e.preventDefault();
        const body = {
            eventName: document.getElementById('evTitle').value.trim(),
            description: document.getElementById('evDesc').value.trim(),
            venue: document.getElementById('evVenue').value.trim(),
            dateTime: document.getElementById('evDate').value,
            totalSeats: parseInt(document.getElementById('evSeats').value, 10),
            ticketPrice: parseFloat(document.getElementById('evPrice').value)
        };
        try {
            if (isEdit) {
                await api(`/api/events/${ev.id}`, { method: 'PUT', body });
                showToast('Event updated', 'success');
            } else {
                await api('/api/events', { method: 'POST', body });
                showToast('Event created', 'success');
            }
            closeModal();
            loadEvents(document.getElementById('searchInput').value.trim());
        } catch (err) {
            showToast(err.message, 'error');
        }
    };
}

async function deleteEvent(id) {
    try {
        await api(`/api/events/${id}`, { method: 'DELETE' });
        showToast('Event deleted', 'success');
        loadEvents(document.getElementById('searchInput').value.trim());
    } catch (err) {
        showToast(err.message, 'error');
    }
}

async function loadReservations() {
    try {
        const endpoint = state.user.role === 'CUSTOMER' ? '/api/reservations/my' : '/api/reservations';
        const reservations = await api(endpoint);
        const list = document.getElementById('reservationsList');
        if (!reservations.length) {
            list.innerHTML = '<div class="card">No reservations found.</div>';
            return;
        }
        const canManage = state.user.role === 'CUSTOMER' || state.user.role === 'ADMIN';
        list.innerHTML = reservations.map(r => `
            <div class="card">
                <div class="event-header">
                    <div>
                        <strong>${escapeHtml(r.eventTitle || r.eventId)}</strong>
                        <div class="meta">Customer: ${escapeHtml(r.customerUsername)} &bull; Seats: ${r.numberOfSeats} &bull; Total: Rs. ${Number(r.totalPrice).toFixed(2)}</div>
                    </div>
                    <span class="pill ${r.status === 'CANCELLED' ? 'sold-out' : ''}">${escapeHtml(r.status)}</span>
                </div>
                ${canManage && r.status !== 'CANCELLED' ? `
                    <div class="actions" style="margin-top:0.75rem">
                        <button class="btn btn-secondary btn-sm" onclick="openUpdateReservationModal('${r.id}', ${r.numberOfSeats})">Change Seats</button>
                        <button class="btn btn-danger btn-sm" onclick="cancelReservation('${r.id}')">Cancel</button>
                    </div>
                ` : ''}
            </div>
        `).join('');
    } catch (err) {
        showToast(err.message, 'error');
    }
}

function openUpdateReservationModal(id, currentSeats) {
    openModal('Update Reservation Seats', `
        <form id="updateResForm" class="form">
            <div class="form-group">
                <label>Number of Seats (1-10)</label>
                <input id="newSeats" type="number" min="1" max="10" value="${currentSeats}" required>
            </div>
            <button class="btn btn-primary" type="submit">Update Seats</button>
        </form>
    `);
    document.getElementById('updateResForm').onsubmit = async (e) => {
        e.preventDefault();
        try {
            const numberOfSeats = parseInt(document.getElementById('newSeats').value, 10);
            await api(`/api/reservations/${id}`, {
                method: 'PUT',
                body: { numberOfSeats }
            });
            closeModal();
            showToast('Reservation updated', 'success');
            loadReservations();
        } catch (err) {
            showToast(err.message, 'error');
        }
    };
}

async function cancelReservation(id) {
    try {
        await api(`/api/reservations/${id}`, { method: 'DELETE' });
        showToast('Reservation cancelled', 'success');
        loadReservations();
    } catch (err) {
        showToast(err.message, 'error');
    }
}

async function loadUsers() {
    try {
        const users = await api('/api/admin/users');
        const list = document.getElementById('usersList');
        list.innerHTML = users.map(u => `
            <div class="card">
                <div class="event-header">
                    <div>
                        <strong>${escapeHtml(u.fullName)}</strong> (@${escapeHtml(u.username)})
                        <div class="meta">Role: ${escapeHtml(u.role)}</div>
                    </div>
                    <div class="actions">
                        <button class="btn btn-secondary btn-sm" onclick='openUserModal(${JSON.stringify(u)})'>Edit</button>
                        <button class="btn btn-danger btn-sm" onclick="deleteUser('${u.id}')">Delete</button>
                    </div>
                </div>
            </div>
        `).join('');
    } catch (err) {
        showToast(err.message, 'error');
    }
}

function openUserModal(u = null) {
    const isEdit = Boolean(u);
    openModal(isEdit ? `Edit User: ${u.username}` : 'New User', `
        <form id="userForm" class="form">
            ${!isEdit ? `
                <div class="form-group">
                    <label>Username</label>
                    <input id="uUsername" type="text" required>
                </div>
            ` : ''}
            <div class="form-group">
                <label>Full Name</label>
                <input id="uFullName" type="text" value="${escapeHtml(u?.fullName || '')}" required>
            </div>
            <div class="form-group">
                <label>Role</label>
                <select id="uRole">
                    <option value="CUSTOMER" ${u?.role === 'CUSTOMER' ? 'selected' : ''}>CUSTOMER</option>
                    <option value="ORGANIZER" ${u?.role === 'ORGANIZER' ? 'selected' : ''}>ORGANIZER</option>
                    <option value="ADMIN" ${u?.role === 'ADMIN' ? 'selected' : ''}>ADMIN</option>
                </select>
            </div>
            <div class="form-group">
                <label>${isEdit ? 'New Password (leave blank to keep)' : 'Password'}</label>
                <input id="uPassword" type="password" ${isEdit ? '' : 'required'}>
            </div>
            <button class="btn btn-primary" type="submit">${isEdit ? 'Save' : 'Create User'}</button>
        </form>
    `);
    document.getElementById('userForm').onsubmit = async (e) => {
        e.preventDefault();
        try {
            if (isEdit) {
                const body = {
                    fullName: document.getElementById('uFullName').value.trim(),
                    role: document.getElementById('uRole').value,
                    password: document.getElementById('uPassword').value || undefined
                };
                await api(`/api/admin/users/${u.id}`, { method: 'PUT', body });
                showToast('User updated', 'success');
            } else {
                const body = {
                    username: document.getElementById('uUsername').value.trim(),
                    fullName: document.getElementById('uFullName').value.trim(),
                    role: document.getElementById('uRole').value,
                    password: document.getElementById('uPassword').value
                };
                await api('/api/auth/register', { method: 'POST', body });
                showToast('User created', 'success');
            }
            closeModal();
            loadUsers();
        } catch (err) {
            showToast(err.message, 'error');
        }
    };
}

async function deleteUser(id) {
    try {
        await api(`/api/admin/users/${id}`, { method: 'DELETE' });
        showToast('User deleted', 'success');
        loadUsers();
    } catch (err) {
        showToast(err.message, 'error');
    }
}

async function loadStats() {
    try {
        const s = await api('/api/admin/stats');
        document.getElementById('statsGrid').innerHTML = `
            <div class="card"><div class="meta">Total Users</div><h2>${s.totalUsers}</h2></div>
            <div class="card"><div class="meta">Total Events</div><h2>${s.totalEvents}</h2></div>
            <div class="card"><div class="meta">Tickets Sold</div><h2>${s.totalTicketsSold}</h2></div>
            <div class="card"><div class="meta">Total Revenue</div><h2>Rs. ${Number(s.totalRevenue).toFixed(2)}</h2></div>
        `;
    } catch (err) {
        showToast(err.message, 'error');
    }
}

function renderJwt() {
    document.getElementById('jwtRaw').value = state.token || '';
    try {
        const parts = (state.token || '').split('.');
        const decode = (str) => JSON.stringify(JSON.parse(atob(str.replace(/-/g, '+').replace(/_/g, '/'))), null, 2);
        document.getElementById('jwtHeader').textContent = parts[0] ? decode(parts[0]) : '';
        document.getElementById('jwtPayload').textContent = parts[1] ? decode(parts[1]) : '';
    } catch (e) {
        document.getElementById('jwtHeader').textContent = 'Unable to decode';
        document.getElementById('jwtPayload').textContent = '';
    }
}

document.addEventListener('DOMContentLoaded', () => {
    document.getElementById('showLoginTab').onclick = () => {
        document.getElementById('showLoginTab').classList.add('active');
        document.getElementById('showRegisterTab').classList.remove('active');
        document.getElementById('loginForm').classList.remove('hidden');
        document.getElementById('registerForm').classList.add('hidden');
    };

    document.getElementById('showRegisterTab').onclick = () => {
        document.getElementById('showRegisterTab').classList.add('active');
        document.getElementById('showLoginTab').classList.remove('active');
        document.getElementById('registerForm').classList.remove('hidden');
        document.getElementById('loginForm').classList.add('hidden');
    };

    document.querySelectorAll('[data-demo]').forEach(btn => {
        btn.onclick = () => {
            const role = btn.dataset.demo;
            document.getElementById('loginUsername').value = role;
            document.getElementById('loginPassword').value = role + '123';
        };
    });

    document.getElementById('loginForm').onsubmit = async (e) => {
        e.preventDefault();
        try {
            const data = await api('/api/auth/login', {
                method: 'POST',
                body: {
                    username: document.getElementById('loginUsername').value.trim(),
                    password: document.getElementById('loginPassword').value
                },
                token: null
            });
            setAuth(data);
            showToast('Logged in successfully', 'success');
        } catch (err) {
            showToast(err.message, 'error');
        }
    };

    document.getElementById('registerForm').onsubmit = async (e) => {
        e.preventDefault();
        try {
            const data = await api('/api/auth/register', {
                method: 'POST',
                body: {
                    username: document.getElementById('regUsername').value.trim(),
                    fullName: document.getElementById('regFullName').value.trim(),
                    password: document.getElementById('regPassword').value
                },
                token: null
            });
            setAuth(data);
            showToast('Registered successfully', 'success');
        } catch (err) {
            showToast(err.message, 'error');
        }
    };

    document.getElementById('logoutBtn').onclick = () => logout('Logged out');

    document.querySelectorAll('.nav-tab').forEach(tab => {
        tab.onclick = () => switchView(tab.dataset.view);
    });

    document.getElementById('searchForm').onsubmit = (e) => {
        e.preventDefault();
        loadEvents(document.getElementById('searchInput').value.trim());
    };

    document.getElementById('newEventBtn').onclick = () => openEventModal();
    document.getElementById('newUserBtn').onclick = () => openUserModal();
    document.getElementById('modalClose').onclick = closeModal;

    document.getElementById('tamperJwtBtn').onclick = async () => {
        if (!state.token) return;
        const tampered = state.token.slice(0, -1) + (state.token.endsWith('a') ? 'b' : 'a');
        try {
            await api('/api/events', { token: tampered });
        } catch (err) {
            showToast(`Tampered token rejected: ${err.message} (HTTP ${err.status})`, 'error');
        }
    };

    renderApp();
});
