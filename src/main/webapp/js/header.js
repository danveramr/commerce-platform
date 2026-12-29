import { authRequest, getAuthSession } from "./auth.js?v=5";
import { appUrl } from "./config.js?v=5";

const routes = {
    home: "index.html",
    products: "pages/productos.html",
    capture: "pages/captura.html",
    cart: "pages/cart.html",
    orders: "pages/orders.html",
    login: "pages/login.html"
};

export const sessionReady = initializeHeader();

async function initializeHeader() {
    const header = document.querySelector("[data-shared-header]");
    if (!header) {
        return {
            user: null,
            error: new Error("No se encontró el contenedor del encabezado.")
        };
    }

    try {
        const response = await fetch(new URL("../pages/partials/header.html", import.meta.url));
        if (!response.ok) {
            throw new Error(`HTTP ${response.status}`);
        }

        header.innerHTML = await response.text();

        document.querySelectorAll("[data-app-route]").forEach(link => {
            const route = routes[link.dataset.appRoute];
            if (route) {
                link.href = appUrl(route);
            }
        });

        const pageTitle = document.getElementById("titulo");
        pageTitle.textContent = document.body.dataset.pageTitle || document.title;

        const loginLink = document.getElementById("login-link");
        const captureLink = document.getElementById("btnCaptura");
        const accountMenu = document.getElementById("account-menu");
        const accountButton = document.getElementById("auth-user");
        const accountDropdown = document.getElementById("account-dropdown");
        const logoutButton = document.getElementById("btnLogout");
        const ordersLink = document.getElementById("btnOrders");
        const authMessage = document.getElementById("auth-message");

        accountButton.addEventListener("click", () => {
            const expanded = accountButton.getAttribute("aria-expanded") === "true";
            accountDropdown.hidden = expanded;
            accountButton.setAttribute("aria-expanded", String(!expanded));
        });

        document.addEventListener("click", event => {
            if (!accountMenu.contains(event.target)) {
                accountDropdown.hidden = true;
                accountButton.setAttribute("aria-expanded", "false");
            }
        });

        document.addEventListener("keydown", event => {
            if (event.key === "Escape" && !accountDropdown.hidden) {
                accountDropdown.hidden = true;
                accountButton.setAttribute("aria-expanded", "false");
                accountButton.focus();
            }
        });

        logoutButton.addEventListener("click", async () => {
            logoutButton.disabled = true;
            try {
                await authRequest("logout", {});
                window.location.assign(appUrl("index.html"));
            } catch (error) {
                authMessage.textContent = `No se pudo cerrar la sesión: ${error.message}`;
                logoutButton.disabled = false;
            }
        });

        const user = await getAuthSession();
        loginLink.hidden = Boolean(user);
        accountMenu.hidden = !user;
        captureLink.hidden = !user;
        logoutButton.hidden = !user;
        ordersLink.hidden = !user;

        if (user) {
            const fullName = [user.nombre, user.apellido].filter(Boolean).join(" ");
            document.getElementById("auth-user-name").textContent = fullName;
            document.getElementById("auth-user-avatar").textContent =
                fullName.charAt(0).toLocaleUpperCase("es");
        }

        return { user, error: null };
    } catch (error) {
        const authMessage = document.getElementById("auth-message");
        if (authMessage) {
            authMessage.textContent = `No se pudo cargar el encabezado o la sesión: ${error.message}`;
        }
        console.error("No se pudo inicializar el encabezado compartido.", error);
        return { user: null, error };
    }
}
