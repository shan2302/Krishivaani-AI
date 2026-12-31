const BASE_URL =
    import.meta.env.VITE_API_BASE_URL?.replace(/\/+$/, '') || 'http://localhost:8080';
const API_BASE = `${BASE_URL}/api/auth`;

export async function loginUser(email, password) {
    const res = await fetch(`${API_BASE}/login`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ email, password }),
    });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) throw new Error(data.message || 'Login failed');
    return data; // { token, name, email, message }
}

export async function registerUser(name, email, password) {
    const res = await fetch(`${API_BASE}/register`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ name, email, password }),
    });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) throw new Error(data.message || 'Registration failed');
    return data;
}

export function saveToken(token) {
    localStorage.setItem('kv_token', token);
}

export function saveUser(user) {
    if (user && (user.name || user.email)) {
        localStorage.setItem('kv_user', JSON.stringify({ name: user.name || '', email: user.email || '' }));
    }
}

export function getUser() {
    try {
        const raw = localStorage.getItem('kv_user');
        return raw ? JSON.parse(raw) : null;
    } catch {
        return null;
    }
}

export function getToken() {
    return localStorage.getItem('kv_token');
}

export function removeToken() {
    localStorage.removeItem('kv_token');
    localStorage.removeItem('kv_user');
}

export function isLoggedIn() {
     return !!localStorage.getItem('kv_token');
}
