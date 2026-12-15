import { appUrl, crearCliente, getElemento } from "./config.js?v=5";
import { redirectToLogin } from "./auth.js?v=5";
import { sessionReady } from "./header.js?v=1";

async function inicializarPago() {
    const { user, error } = await sessionReady;
    if (error) {
        return;
    }
    if (!user) {
        redirectToLogin();
        return;
    }

    const message = getElemento("payment-message");
    const paymentMethods = document.querySelectorAll('input[name="payment-method"]');
    paymentMethods.forEach(method => {
        method.disabled = true;
    });

    crearCliente().postJson("carrito", {}, (code, result) => {
        if (code === 401) {
            redirectToLogin();
            return;
        }
        if (code !== 200) {
            message.textContent = `No se pudo validar el carrito (HTTP ${code}). Vuelve al carrito e inténtalo otra vez.`;
            return;
        }
        if (!Array.isArray(result) || result.length === 0) {
            window.location.replace(appUrl("pages/cart.html"));
            return;
        }

        const total = result.reduce((sum, item) => {
            return sum + Number(item.precio) * Number(item.cantidad);
        }, 0);
        getElemento("checkout-total").textContent = `Total a pagar: $${total.toFixed(2)}`;
        paymentMethods.forEach(method => {
            method.disabled = false;
        });
        message.textContent =
            "Puedes seleccionar un método, pero por ahora el sitio no procesa pagos ni solicita datos financieros.";
    });
}

inicializarPago();
