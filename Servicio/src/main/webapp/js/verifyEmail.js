import { authRequest, setAuthMessage, setButtonBusy } from "./auth.js?v=5";

const form = document.getElementById("verify-form");
const emailInput = document.getElementById("verify-email");
const codeInput = document.getElementById("verify-code");
const submitButton = document.getElementById("verify-submit");
const resendButton = document.getElementById("resend-code");
const message = document.getElementById("verify-message");

emailInput.value = new URLSearchParams(window.location.search).get("email") || "";

form.addEventListener("submit", async event => {
    event.preventDefault();
    setAuthMessage(message, "", "info");

    if (!form.reportValidity()) {
        return;
    }

    setButtonBusy(submitButton, true, "Verificar correo");
    try {
        await authRequest("verify-email", {
            correo: emailInput.value.trim(),
            codigo: codeInput.value.trim()
        });
        setAuthMessage(message, "Correo verificado. Te llevaremos al inicio de sesión.", "success");
        window.setTimeout(() => window.location.assign("login.html?verified=1"), 900);
    } catch (error) {
        setAuthMessage(message, error.message, "error");
    } finally {
        setButtonBusy(submitButton, false, "Verificar correo");
    }
});

resendButton.addEventListener("click", async () => {
    setAuthMessage(message, "", "info");
    if (!emailInput.reportValidity()) {
        return;
    }

    setButtonBusy(resendButton, true, "Reenviar código");
    try {
        const result = await authRequest("resend-verification", {
            correo: emailInput.value.trim()
        });
        setAuthMessage(message, result.message, "success");
        codeInput.focus();
    } catch (error) {
        setAuthMessage(message, error.message, "error");
    } finally {
        setButtonBusy(resendButton, false, "Reenviar código");
    }
});
