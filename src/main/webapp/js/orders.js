import { CHECKOUT_URL, appUrl, escaparHTML, getElemento } from "./config.js?v=6";
import { redirectToLogin } from "./auth.js?v=5";
import { sessionReady } from "./header.js?v=1";

const statusLabels = {
    paid: "Pagado",
    declined: "Pago rechazado",
    pending: "Pendiente",
    error: "Error"
};

function statusLabel(status) {
    return statusLabels[status] || status || "Sin estado";
}

function formatMoney(value) {
    const number = Number(value);
    return Number.isFinite(number) ? `$${number.toFixed(2)} MXN` : "$0.00 MXN";
}

function formatDate(value) {
    if (!value) {
        return "Fecha no disponible";
    }

    const date = new Date(value);
    if (Number.isNaN(date.getTime())) {
        return String(value);
    }

    return new Intl.DateTimeFormat("es-MX", {
        dateStyle: "medium",
        timeStyle: "short"
    }).format(date);
}

function imageSource(item) {
    if (item.image) {
        return `data:image/jpeg;base64,${item.image}`;
    }
    return appUrl("img/imgDefault.webp");
}

function renderOrder(order) {
    const article = document.createElement("article");
    article.className = "order-card";
    const status = String(order.status || "error");
    const items = Array.isArray(order.items) ? order.items : [];

    const itemMarkup = items.map(item => `
        <div class="order-item">
            <img src="${imageSource(item)}" alt="${escaparHTML(item.name)}">
            <div>
                <h4>${escaparHTML(item.name)}</h4>
                <p>${escaparHTML(item.description || "")}</p>
                <p>Cantidad: ${Number(item.quantity) || 0}</p>
                <p>Precio pagado: ${formatMoney(item.paidPrice)}</p>
                <p>Subtotal: ${formatMoney(item.subtotal)}</p>
            </div>
        </div>
    `).join("");

    article.innerHTML = `
        <div class="order-card-heading">
            <div>
                <h3>Pedido #${escaparHTML(order.id)}</h3>
                <p>${escaparHTML(formatDate(order.createdAt))}</p>
            </div>
            <span class="order-status order-status-${escaparHTML(status)}">
                ${escaparHTML(statusLabel(status))}
            </span>
        </div>
        <div class="order-card-summary">
            <span>Total pagado: <strong>${formatMoney(order.total)}</strong></span>
            <span>Conekta: ${escaparHTML(order.conektaOrderId || "Sin identificador")}</span>
        </div>
        <p class="order-message">${escaparHTML(order.message || "")}</p>
        <div class="order-items">${itemMarkup}</div>
    `;

    return article;
}

async function loadOrders() {
    const message = getElemento("orders-message");
    const list = getElemento("orders-list");

    try {
        const response = await fetch(`${CHECKOUT_URL}/orders`, {
            method: "GET",
            credentials: "include"
        });

        const body = await response.text();
        let result = {};
        if (body) {
            result = JSON.parse(body);
        }

        if (response.status === 401) {
            redirectToLogin();
            return;
        }
        if (!response.ok) {
            throw new Error(result.message || "No se pudieron consultar tus pedidos.");
        }

        list.replaceChildren();
        if (!Array.isArray(result) || result.length === 0) {
            message.textContent = "Aún no tienes pedidos registrados.";
            return;
        }

        result.forEach(order => list.appendChild(renderOrder(order)));
        message.textContent = `${result.length} pedido${result.length === 1 ? "" : "s"} encontrado${result.length === 1 ? "" : "s"}.`;
    } catch (error) {
        message.textContent = error.message;
        message.dataset.state = "error";
    }
}

async function initializeOrders() {
    const { user, error } = await sessionReady;
    if (error) {
        getElemento("orders-message").textContent = error.message;
        return;
    }
    if (!user) {
        redirectToLogin();
        return;
    }

    await loadOrders();
}

initializeOrders();
