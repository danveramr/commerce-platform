import { AUTH_URL } from "./config.js";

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

export function attachPasswordToggles(root) {
    root.querySelectorAll("[data-password-toggle]").forEach(button => {
        const input = document.getElementById(button.dataset.passwordToggle);
        if (!input) {
            throw new Error(`No se encontró el campo de contraseña: ${button.dataset.passwordToggle}`);
        }

        button.addEventListener("click", () => {
            const showPassword = input.type === "password";
            input.type = showPassword ? "text" : "password";
            button.textContent = showPassword ? "Ocultar" : "Mostrar";
            button.setAttribute("aria-pressed", String(showPassword));
            button.setAttribute("aria-label", showPassword ? "Ocultar contraseña" : "Mostrar contraseña");
        });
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
