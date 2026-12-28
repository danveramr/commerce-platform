import {
    attachPasswordToggles,
    authRequest,
    getAuthSession,
    setAuthMessage,
    setButtonBusy
} from "./auth.js?v=5";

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
        const result = await authRequest("login", {
            correo: emailInput.value.trim(),
            password: document.getElementById("login-password").value
        });

        console.log("LOGIN:", result);

        const user = await getAuthSession();

        console.log("SESSION:", user);
        if (!user) {
            throw new Error("El inicio de sesión fue aceptado, pero no se pudo conservar la sesión en el navegador.");
        }
        window.location.replace(new URL("../pages/productos.html", window.location.href).href);
    } catch (error) {
        setAuthMessage(message, error.message, "error");
    } finally {
        setButtonBusy(submitButton, false, "Iniciar sesión");
    }
});
