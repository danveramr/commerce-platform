import { appUrl, CARDS_URL, crearCliente, escaparHTML, getElemento } from "./config.js?v=5";
import { redirectToLogin } from "./auth.js?v=5";
import { sessionReady } from "./header.js?v=1";

let publicKey = null;
let submitConektaPayment = null;
let replaceCardId = null;
let conektaInitialized = false;

async function cardRequest(endpoint, payload) {
    const options = {
        method: payload === undefined ? "GET" : "POST",
        credentials: "include",
        headers: {}
    };

    if (payload !== undefined) {
        options.headers["Content-Type"] = "application/json";
        options.body = JSON.stringify(payload);
    }

    const url = endpoint ? `${CARDS_URL}/${endpoint}` : CARDS_URL;
    let response;
    try {
        response = await fetch(url, options);
    } catch (error) {
        throw new Error("No fue posible conectar con el servicio de tarjetas.", { cause: error });
    }

    const body = await response.text();
    let result = {};
    if (body) {
        try {
            result = JSON.parse(body);
        } catch {
            throw new Error(`El servicio de tarjetas respondió con un formato inválido (HTTP ${response.status}).`);
        }
    }

    if (!response.ok) {
        throw new Error(result.message || `No se pudo procesar la tarjeta (HTTP ${response.status}).`);
    }

    return result;
}

function setCardMessage(message, state) {
    const element = getElemento("saved-card-message");
    element.textContent = message;
    element.dataset.state = state || "info";
}

function setModalMessage(message, state) {
    const element = getElemento("card-modal-message");
    element.textContent = message;
    element.dataset.state = state || "info";
}

function cardExpiration(card) {
    if (card.expMonth == null || card.expYear == null) {
        return "Fecha de vencimiento no disponible";
    }
    return `Vence ${String(card.expMonth).padStart(2, "0")}/${card.expYear}`;
}

function renderCards(cards) {
    const list = getElemento("saved-card-list");
    list.replaceChildren();

    if (!Array.isArray(cards) || cards.length === 0) {
        const panel = document.createElement("article");
        panel.className = "saved-card-panel saved-card-panel-empty";
        panel.innerHTML = `
            <div class="saved-card-panel-header">
                <div>
                    <h4>Sin tarjeta registrada</h4>
                    <p>Agrega una tarjeta para verla aquí.</p>
                </div>
                <button type="button" class="saved-card-action" data-card-action="add">Agregar</button>
            </div>
        `;
        panel.querySelector("[data-card-action]").addEventListener("click", () => openCardModal(null));
        list.appendChild(panel);
        return;
    }

    cards.forEach(card => {
        const panel = document.createElement("article");
        panel.className = "saved-card-panel";
        panel.innerHTML = `
            <div class="saved-card-panel-header">
                <div>
                    <h4>${escaparHTML(card.brand)} •••• ${escaparHTML(card.last4)}</h4>
                    <p>${escaparHTML(cardExpiration(card))}</p>
                </div>
                <button type="button" class="saved-card-action" data-card-action="change">Cambiar</button>
            </div>
            <div class="saved-card-details">
                <span>Marca: ${escaparHTML(card.brand)}</span>
                <span>Terminación: ${escaparHTML(card.last4)}</span>
                <span>${escaparHTML(cardExpiration(card))}</span>
            </div>
            <button type="button" class="saved-card-delete" data-card-delete>Eliminar tarjeta</button>
        `;

        panel.querySelector("[data-card-action]").addEventListener("click", () => openCardModal(card.id));
        panel.querySelector("[data-card-delete]").addEventListener("click", () => deleteCard(card.id));
        list.appendChild(panel);
    });
}

async function loadCards() {
    try {
        const cards = await cardRequest("");
        renderCards(cards);
        setCardMessage(
            cards.length === 0
                ? "Aún no tienes una tarjeta registrada."
                : "Tus tarjetas están listas para administrarse.",
            "success"
        );
    } catch (error) {
        setCardMessage(error.message, "error");
    }
}

async function deleteCard(cardId) {
    if (!window.confirm("¿Quieres eliminar esta tarjeta?")) {
        return;
    }

    try {
        setCardMessage("Eliminando tarjeta...", "info");
        await cardRequest("delete", { card_id: cardId });
        await loadCards();
        setCardMessage("Tarjeta eliminada.", "success");
    } catch (error) {
        setCardMessage(error.message, "error");
    }
}

async function saveCard(tokenId) {
    const submit = getElemento("card-submit");
    submit.disabled = true;
    setModalMessage("Guardando tarjeta...", "info");

    try {
        const payload = { token_id: tokenId };
        if (replaceCardId != null) {
            payload.replace_card_id = replaceCardId;
        }

        const result = await cardRequest("", payload);
        closeCardModal();
        await loadCards();
        setCardMessage(result.warning || "Tarjeta agregada correctamente.", result.warning ? "warning" : "success");
    } catch (error) {
        setModalMessage(error.message, "error");
        submit.disabled = false;
    }
}

function initializeConekta() {
    if (conektaInitialized) {
        getElemento("card-submit").disabled = false;
        return;
    }

    if (!publicKey) {
        throw new Error("No se pudo obtener la llave pública de Conekta.");
    }

    const components = window.ConektaCheckoutComponents;
    if (!components || typeof components.Card !== "function") {
        throw new Error("No se pudo cargar el tokenizador de Conekta.");
    }

    const callbacks = {
        onCreateTokenSucceeded: token => saveCard(token.id),
        onCreateTokenError: () => {
            setModalMessage("No se pudo validar la tarjeta. Revisa los datos e inténtalo otra vez.", "error");
            getElemento("card-submit").disabled = false;
        },
        onGetInfoSuccess: () => {
            getElemento("card-submit").disabled = false;
            setModalMessage("Formulario de tarjeta listo.", "success");
        },
        onUpdateSubmitTrigger: submitFunction => {
            submitConektaPayment = submitFunction;
        }
    };

    components.Card({
        config: {
            targetIFrame: "#conektaIframeContainer",
            publicKey,
            locale: "es",
            useExternalSubmit: true
        },
        callbacks,
        options: {
            backgroundMode: "lightMode",
            colorPrimary: "#345eea",
            colorText: "#202735",
            colorLabel: "#626c7d",
            hideLogo: false,
            inputType: "minimalMode",
            excludeCardNetworks: []
        }
    });
    conektaInitialized = true;
}

function openCardModal(cardId) {
    replaceCardId = cardId;
    const modal = getElemento("card-modal");
    getElemento("card-modal-title").textContent = cardId == null ? "Agregar tarjeta" : "Cambiar tarjeta";
    getElemento("card-submit").disabled = true;
    setModalMessage("Cargando formulario seguro...", "info");

    modal.showModal();
    try {
        initializeConekta();
    } catch (error) {
        setModalMessage(error.message, "error");
    }
}

function closeCardModal() {
    const modal = getElemento("card-modal");
    if (modal.open) {
        modal.close();
    }
}

async function initializeCards() {
    let configError = null;
    try {
        const config = await cardRequest("config");
        publicKey = config.publicKey;
    } catch (error) {
        configError = error;
    }

    await loadCards();
    if (configError) {
        setCardMessage(configError.message, "error");
    }
}

async function validarCarrito(message) {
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
        document.querySelectorAll('input[name="payment-method"]').forEach(method => {
            method.disabled = false;
        });
        message.textContent =
            "Puedes seleccionar un método, pero por ahora el sitio no procesa pagos ni solicita datos financieros.";
    });
}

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
    document.querySelectorAll('input[name="payment-method"]').forEach(method => {
        method.disabled = true;
    });

    getElemento("card-modal-close").addEventListener("click", closeCardModal);
    getElemento("card-submit").addEventListener("click", () => {
        if (submitConektaPayment) {
            submitConektaPayment();
        }
    });

    await Promise.all([
        validarCarrito(message),
        initializeCards()
    ]);
}

inicializarPago();
