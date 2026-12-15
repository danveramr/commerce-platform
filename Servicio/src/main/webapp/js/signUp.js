import {
    attachPasswordToggles,
    authRequest,
    setAuthMessage,
    setButtonBusy
} from "./auth.js?v=5";

const form = document.getElementById("signup-form");
const submitButton = document.getElementById("signup-submit");
const message = document.getElementById("signup-message");

attachPasswordToggles(form);

form.addEventListener("submit", async event => {
    event.preventDefault();
    setAuthMessage(message, "", "info");

    if (!form.reportValidity()) {
        return;
    }

    const password = document.getElementById("signup-password").value;
    const confirmation = document.getElementById("signup-confirm-password").value;
    if (password !== confirmation) {
        setAuthMessage(message, "Las contraseñas no coinciden.", "error");
        document.getElementById("signup-confirm-password").focus();
        return;
    }

    setButtonBusy(submitButton, true, "Crear cuenta");
    try {
        await authRequest("register", {
            nombre: document.getElementById("signup-name").value.trim(),
            apellido: document.getElementById("signup-surname").value.trim(),
            correo: document.getElementById("signup-email").value.trim(),
            password
        });

        const email = encodeURIComponent(document.getElementById("signup-email").value.trim());
        window.location.assign(`verifyEmail.html?email=${email}`);
    } catch (error) {
        setAuthMessage(message, error.message, "error");
    } finally {
        setButtonBusy(submitButton, false, "Crear cuenta");
    }
});
