const AUTH_TOKEN_KEY = "resolveflow_jwt";
const AUTH_USER_KEY = "resolveflow_user";

function getToken() {
    return localStorage.getItem(AUTH_TOKEN_KEY);
}

function getStoredUser() {
    const raw = localStorage.getItem(AUTH_USER_KEY);
    if (!raw) return null;
    try {
        return JSON.parse(raw);
    } catch {
        return null;
    }
}

function saveSession(token, user) {
    localStorage.setItem(AUTH_TOKEN_KEY, token);
    localStorage.setItem(AUTH_USER_KEY, JSON.stringify(user));
}

function clearSession() {
    localStorage.removeItem(AUTH_TOKEN_KEY);
    localStorage.removeItem(AUTH_USER_KEY);
}

function logout() {
    clearSession();
    window.location.href = "/index.html";
}

async function apiFetch(url, options = {}) {
    const token = getToken();
    const headers = {
        "Content-Type": "application/json",
        ...(options.headers || {})
    };
    if (token) {
        headers["Authorization"] = `Bearer ${token}`;
    }

    const response = await fetch(url, {
        ...options,
        headers
    });

    if (response.status === 401 && !url.startsWith("/api/auth/login") && !url.startsWith("/api/auth/register")) {
        clearSession();
        window.location.href = "/index.html";
        throw new Error("Session expired. Redirecting to login.");
    }

    const contentType = response.headers.get("content-type") || "";
    const payload = contentType.includes("application/json")
        ? await response.json()
        : await response.text();

    if (!response.ok) {
        const msg = typeof payload === "object" && payload !== null
            ? (payload.message || payload.error || "Request failed")
            : "Request failed";
        const err = new Error(msg);
        err.status = response.status;
        err.payload = payload;
        throw err;
    }

    return payload;
}

async function requireAuth() {
    if (!getToken()) {
        window.location.href = "/index.html";
        return null;
    }
    try {
        const user = await apiFetch("/api/auth/me");
        localStorage.setItem(AUTH_USER_KEY, JSON.stringify(user));
        return user;
    } catch {
        clearSession();
        window.location.href = "/index.html";
        return null;
    }
}

function escapeHtml(value) {
    if (value === null || value === undefined) return "";
    return String(value)
        .replace(/&/g, "&amp;")
        .replace(/</g, "&lt;")
        .replace(/>/g, "&gt;")
        .replace(/"/g, "&quot;")
        .replace(/'/g, "&#39;");
}

function formatDateTime(iso) {
    if (!iso) return "—";
    const dt = new Date(iso);
    if (Number.isNaN(dt.getTime())) return iso;
    return dt.toLocaleString("en-IN", {
        day: "2-digit",
        month: "short",
        year: "numeric",
        hour: "2-digit",
        minute: "2-digit",
        hour12: true
    });
}

function formatDurationMinutes(minutes) {
    if (minutes === null || minutes === undefined) return "—";
    if (minutes < 60) return `${minutes}m`;
    const hrs = Math.floor(minutes / 60);
    const rem = minutes % 60;
    return rem === 0 ? `${hrs}h` : `${hrs}h ${rem}m`;
}

/**
 * Computes live SLA badge state from ticket status and slaDueAt timestamp.
 */
function computeSlaDisplay(ticket) {
    if (ticket.status === "RESOLVED" || ticket.status === "CLOSED") {
        return {
            text: ticket.status === "RESOLVED" ? "RESOLVED" : "CLOSED",
            cssClass: "sla-done"
        };
    }
    if (ticket.status === "PENDING_USER") {
        return {
            text: "PAUSED (User Info)",
            cssClass: "sla-paused"
        };
    }
    const dueMs = new Date(ticket.slaDueAt).getTime();
    const diffMs = dueMs - Date.now();
    if (diffMs <= 0) {
        const overdueMins = Math.floor(Math.abs(diffMs) / 60000);
        return {
            text: `BREACHED (-${formatDurationMinutes(overdueMins)})`,
            cssClass: "sla-breached"
        };
    }
    const totalSecs = Math.floor(diffMs / 1000);
    const hrs = Math.floor(totalSecs / 3600);
    const mins = Math.floor((totalSecs % 3600) / 60);
    const secs = totalSecs % 60;
    const pad = (n) => String(n).padStart(2, "0");
    const label = hrs > 0
        ? `${pad(hrs)}h ${pad(mins)}m remaining`
        : `${pad(mins)}m ${pad(secs)}s remaining`;

    const cssClass = totalSecs <= 15 * 60 ? "sla-warn" : "sla-ok";
    return { text: label, cssClass };
}

function showToast(message, type = "info") {
    let container = document.getElementById("toastContainer");
    if (!container) {
        container = document.createElement("div");
        container.id = "toastContainer";
        container.className = "toast-container";
        document.body.appendChild(container);
    }
    const toast = document.createElement("div");
    toast.className = `toast ${type === "error" ? "toast-error" : type === "success" ? "toast-success" : ""}`;
    toast.textContent = message;
    container.appendChild(toast);
    setTimeout(() => toast.remove(), 3800);
}
