import {
    attachPasswordToggles,
    authRequest,
    setAuthMessage,
    setButtonBusy
} from "./auth.js";

const form = document.getElementById("login-form");
const submitButton = document.getElementById("login-submit");
const message = document.getElementById("login-message");
const emailInput = document.getElementById("login-email");

attachPasswordToggles(form);

const search = new URLSearchParams(window.location.search);
if (search.has("verified")) {
    setAuthMessage(message, "Correo verificado. Ya puedes iniciar sesión.", "success");
} else if (search.has("reset")) {
    setAuthMessage(message, "Contraseña actualizada. Inicia sesión con la nueva contraseña.", "success");
}

form.addEventListener("submit", async event => {
    event.preventDefault();
    setAuthMessage(message, "", "info");

    if (!form.reportValidity()) {
        return;
    }

    setButtonBusy(submitButton, true, "Iniciar sesión");
    try {
        await authRequest("login", {
            correo: emailInput.value.trim(),
            password: document.getElementById("login-password").value
        });
        window.location.assign("../index.html");
    } catch (error) {
        setAuthMessage(message, error.message, "error");
    } finally {
        setButtonBusy(submitButton, false, "Iniciar sesión");
    }
});
