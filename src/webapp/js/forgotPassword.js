import {
    attachPasswordToggles,
    authRequest,
    setAuthMessage,
    setButtonBusy
} from "./auth.js?v=5";

const requestForm = document.getElementById("recovery-request-form");
const resetForm = document.getElementById("recovery-reset-form");
const requestButton = document.getElementById("recovery-request-submit");
const resetButton = document.getElementById("recovery-reset-submit");
const emailInput = document.getElementById("recovery-email");
const message = document.getElementById("recovery-message");

attachPasswordToggles(resetForm);

requestForm.addEventListener("submit", async event => {
    event.preventDefault();
    setAuthMessage(message, "", "info");

    if (!requestForm.reportValidity()) {
        return;
    }

    setButtonBusy(requestButton, true, "Enviar código");
    try {
        const result = await authRequest("forgot-password", {
            correo: emailInput.value.trim()
        });
        setAuthMessage(message, result.message, "success");
        resetForm.hidden = false;
        document.getElementById("recovery-code").focus();
    } catch (error) {
        setAuthMessage(message, error.message, "error");
    } finally {
        setButtonBusy(requestButton, false, "Enviar código");
    }
});

resetForm.addEventListener("submit", async event => {
    event.preventDefault();
    setAuthMessage(message, "", "info");

    if (!resetForm.reportValidity()) {
        return;
    }

    const password = document.getElementById("new-password").value;
    const confirmation = document.getElementById("confirm-new-password").value;
    if (password !== confirmation) {
        setAuthMessage(message, "Las contraseñas no coinciden.", "error");
        document.getElementById("confirm-new-password").focus();
        return;
    }

    setButtonBusy(resetButton, true, "Cambiar contraseña");
    try {
        await authRequest("reset-password", {
            correo: emailInput.value.trim(),
            codigo: document.getElementById("recovery-code").value.trim(),
            password
        });
        window.location.assign("login.html?reset=1");
    } catch (error) {
        setAuthMessage(message, error.message, "error");
    } finally {
        setButtonBusy(resetButton, false, "Cambiar contraseña");
    }
});
