document.addEventListener("DOMContentLoaded", async () => {
    if (getToken()) {
        try {
            await apiFetch("/api/auth/me");
            window.location.href = "/dashboard.html";
            return;
        } catch {
            clearSession();
        }
    }

    const tabLogin = document.getElementById("tabLogin");
    const tabRegister = document.getElementById("tabRegister");
    const loginForm = document.getElementById("loginForm");
    const registerForm = document.getElementById("registerForm");
    const authError = document.getElementById("authError");

    function showError(message) {
        authError.textContent = message;
        authError.classList.remove("hidden");
    }

    function clearError() {
        authError.textContent = "";
        authError.classList.add("hidden");
    }

    function switchTab(mode) {
        clearError();
        if (mode === "login") {
            tabLogin.classList.add("active");
            tabRegister.classList.remove("active");
            loginForm.classList.remove("hidden");
            registerForm.classList.add("hidden");
        } else {
            tabRegister.classList.add("active");
            tabLogin.classList.remove("active");
            registerForm.classList.remove("hidden");
            loginForm.classList.add("hidden");
        }
    }

    tabLogin.addEventListener("click", () => switchTab("login"));
    tabRegister.addEventListener("click", () => switchTab("register"));

    document.querySelectorAll(".demo-btn").forEach((btn) => {
        btn.addEventListener("click", () => {
            switchTab("login");
            document.getElementById("loginEmail").value = btn.dataset.email;
            document.getElementById("loginPassword").value = "Demo@123";
            document.getElementById("loginEmail").focus();
        });
    });

    loginForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        clearError();
        const btn = document.getElementById("loginSubmitBtn");
        btn.disabled = true;
        try {
            const payload = {
                email: document.getElementById("loginEmail").value.trim(),
                password: document.getElementById("loginPassword").value
            };
            const res = await apiFetch("/api/auth/login", {
                method: "POST",
                body: JSON.stringify(payload)
            });
            saveSession(res.token, res.user);
            window.location.href = "/dashboard.html";
        } catch (err) {
            showError(err.message || "Sign in failed");
        } finally {
            btn.disabled = false;
        }
    });

    registerForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        clearError();
        const btn = document.getElementById("registerSubmitBtn");
        btn.disabled = true;
        try {
            const payload = {
                fullName: document.getElementById("regName").value.trim(),
                email: document.getElementById("regEmail").value.trim(),
                department: document.getElementById("regDept").value.trim(),
                role: document.getElementById("regRole").value,
                password: document.getElementById("regPassword").value
            };
            const res = await apiFetch("/api/auth/register", {
                method: "POST",
                body: JSON.stringify(payload)
            });
            saveSession(res.token, res.user);
            window.location.href = "/dashboard.html";
        } catch (err) {
            if (err.payload && err.payload.fieldErrors) {
                const details = Object.values(err.payload.fieldErrors).join(" · ");
                showError(details);
            } else {
                showError(err.message || "Registration failed");
            }
        } finally {
            btn.disabled = false;
        }
    });
});
