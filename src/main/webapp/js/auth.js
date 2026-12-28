import { AUTH_URL, appUrl } from "./config.js?v=5";

export async function authRequest(endpoint, payload) {
    const options = {
        method: payload === undefined ? "GET" : "POST",
        credentials: "include",
        headers: {}
    };

    if (payload !== undefined) {
        options.headers["Content-Type"] = "application/json";
        options.body = JSON.stringify(payload);
    }

    let response;
    try {
        response = await fetch(`${AUTH_URL}/${endpoint}`, options);
    } catch (error) {
        const networkError = new Error("No fue posible conectar con el servicio de autenticación.");
        networkError.cause = error;
        throw networkError;
    }
    const body = await response.text();
    let result = {};

    if (body) {
        try {
            result = JSON.parse(body);
        } catch {
            throw new Error(`El servicio respondió con un formato inválido (HTTP ${response.status}).`);
        }
    }

    if (!response.ok) {
        const requestError = new Error(result.message || `Error de autenticación (HTTP ${response.status}).`);
        requestError.status = response.status;
        throw requestError;
    }

    return result;
}

export async function getAuthSession() {
    try {
        const result = await authRequest("session");
        return result.usuario;
    } catch (error) {
        if (error.status === 401) {
            return null;
        }
        throw error;
    }
}

export function redirectToLogin() {
    window.location.assign(appUrl("pages/login.html"));
}

export function attachPasswordToggles(root) {
    root.querySelectorAll("[data-password-toggle]").forEach(button => {
        const password = document.getElementById(
            button.dataset.passwordToggle
        );

        const icon = button.querySelector("i");

        const updateToggle = () => {
            const visible = password.type === "text";

            if (icon) {
                icon.classList.toggle("fa-eye", !visible);
                icon.classList.toggle("fa-eye-slash", visible);
            } else {
                button.textContent = visible ? "Ocultar" : "Mostrar";
            }

            button.setAttribute("aria-pressed", visible);
            button.setAttribute(
                "aria-label",
                visible ? "Ocultar contraseña" : "Mostrar contraseña"
            );
        };

        button.addEventListener("click", () => {
            password.type = password.type === "password" ? "text" : "password";
            updateToggle();
        });

        updateToggle();
    });
}

export function setAuthMessage(element, message, state) {
    element.textContent = message;
    element.dataset.state = state || "info";
}

export function setButtonBusy(button, busy, idleLabel) {
    button.disabled = busy;
    button.textContent = busy ? "Procesando..." : idleLabel;
}
