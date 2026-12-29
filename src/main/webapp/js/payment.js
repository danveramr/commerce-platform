import {
    appUrl,
    CARDS_URL,
    CHECKOUT_URL,
    crearCliente,
    escaparHTML,
    getElemento
} from "./config.js?v=6";
import { redirectToLogin } from "./auth.js?v=5";
import { sessionReady } from "./header.js?v=1";

let publicKey = null;
let submitConektaPayment = null;
let replaceCardId = null;
let conektaInitialized = false;
let selectedCardId = null;
let selectedCard = null;
let savedCards = [];

async function requestJson(url, payload) {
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
        response = await fetch(url, options);
    } catch (error) {
        throw new Error("No fue posible conectar con el servicio.", { cause: error });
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
        throw new Error(result.message || `No se pudo procesar la solicitud (HTTP ${response.status}).`);
    }

    return result;
}

function cardRequest(endpoint, payload) {
    const url = endpoint ? `${CARDS_URL}/${endpoint}` : CARDS_URL;
    return requestJson(url, payload);
}

function checkoutRequest(endpoint, payload) {
    return requestJson(`${CHECKOUT_URL}/${endpoint}`, payload);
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
                    <p>Agrega una tarjeta para continuar con el pago.</p>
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
            <label class="saved-card-choice">
                <input type="radio" name="saved-card" value="${card.id}">
                <span>
                    <strong>${escaparHTML(card.brand)} •••• ${escaparHTML(card.last4)}</strong>
                    <small>${escaparHTML(cardExpiration(card))}</small>
                </span>
            </label>
            <div class="saved-card-panel-actions">
                <button type="button" class="saved-card-change" data-card-change>Cambiar</button>
                <button type="button" class="saved-card-delete" data-card-delete>Eliminar</button>
            </div>
        `;

        const radio = panel.querySelector('input[name="saved-card"]');
        radio.addEventListener("change", () => {
            selectedCardId = card.id;
            selectedCard = card;
            getElemento("btnUseCard").disabled = false;
        });
        panel.querySelector("[data-card-change]").addEventListener("click", () => openCardModal(card.id));
        panel.querySelector("[data-card-delete]").addEventListener("click", () => deleteCard(card.id));
        list.appendChild(panel);
    });

    const addPanel = document.createElement("article");
    addPanel.className = "saved-card-panel saved-card-panel-add";
    addPanel.innerHTML = `
        <div>
            <h4>Agregar otra tarjeta</h4>
            <p>Captura una tarjeta nueva mediante Conekta.</p>
        </div>
        <button type="button" class="saved-card-action" data-card-action="add">Agregar</button>
    `;
    addPanel.querySelector("[data-card-action]").addEventListener("click", () => openCardModal(null));
    list.appendChild(addPanel);
}

async function loadCards() {
    try {
        savedCards = await cardRequest("");
        renderCards(savedCards);
        setCardMessage(
            savedCards.length === 0
                ? "Aún no tienes una tarjeta registrada."
                : "Selecciona una tarjeta para continuar.",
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
        if (selectedCardId === cardId) {
            selectedCardId = null;
            selectedCard = null;
            getElemento("btnUseCard").disabled = true;
        }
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

        await cardRequest("", payload);
        closeCardModal();
        await loadCards();
        const firstCard = savedCards[0];
        if (firstCard) {
            selectedCardId = firstCard.id;
            selectedCard = firstCard;
            useSelectedCard();
        }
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

    components.Card({
        config: {
            targetIFrame: "#conektaIframeContainer",
            publicKey,
            locale: "es",
            useExternalSubmit: true
        },
        callbacks: {
            onCreateTokenSucceeded: token => saveCard(token.id),
            onCreateTokenError: () => {
                setModalMessage("No se pudo validar la tarjeta. Revisa los datos.", "error");
                getElemento("card-submit").disabled = false;
            },
            onGetInfoSuccess: () => {
                getElemento("card-submit").disabled = false;
                setModalMessage("Formulario de tarjeta listo.", "success");
            },
            onUpdateSubmitTrigger: submitFunction => {
                submitConektaPayment = submitFunction;
            }
        },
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
    getElemento("card-modal-title").textContent =
        cardId == null ? "Agregar tarjeta" : "Cambiar tarjeta";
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

function showMethodStep() {
    getElemento("payment-step-card").hidden = true;
    getElemento("payment-step-method").hidden = false;
}

function showCardStep() {
    getElemento("payment-step-method").hidden = true;
    getElemento("payment-step-card").hidden = false;
    loadCards();
}

function useSelectedCard() {
    if (!selectedCard || selectedCardId == null) {
        return;
    }

    getElemento("selected-card-name").textContent =
        `${selectedCard.brand} •••• ${selectedCard.last4}`;
    getElemento("selected-card-expiration").textContent =
        cardExpiration(selectedCard);
    getElemento("selected-card-summary").hidden = false;
    getElemento("btnComprar").hidden = false;
    showMethodStep();
}

async function initializeCards() {
    try {
        const config = await cardRequest("config");
        publicKey = config.publicKey;
    } catch (error) {
        setCardMessage(error.message, "error");
    }
}

function showPaymentResult(status, message) {
    const result = getElemento("payment-result");
    const title = getElemento("payment-result-title");
    result.hidden = false;
    result.dataset.state = status;
    title.textContent =
        status === "paid"
            ? "Compra realizada"
            : status === "pending"
                ? "Pago pendiente"
                : "Pago no realizado";
    getElemento("payment-result-message").textContent = message;
}

async function buy() {
    if (selectedCardId == null) {
        showPaymentResult("error", "Selecciona una tarjeta antes de comprar.");
        return;
    }

    const button = getElemento("btnComprar");
    button.disabled = true;
    button.textContent = "Procesando...";
    showPaymentResult("pending", "Procesando el pago con Conekta...");

    try {
        const result = await checkoutRequest("pay", {
            card_id: selectedCardId,
            idempotency_key: crypto.randomUUID()
        });
        showPaymentResult(result.status, result.message);
        if (result.status === "paid") {
            getElemento("btnComprar").hidden = true;
            getElemento("selected-card-summary").hidden = true;
        }
    } catch (error) {
        showPaymentResult("error", error.message);
    } finally {
        button.disabled = false;
        button.textContent = "Comprar ahora";
    }
}

async function validarCarrito(message) {
    crearCliente().postJson("carrito", {}, (code, result) => {
        if (code === 401) {
            redirectToLogin();
            return;
        }
        if (code !== 200) {
            message.textContent = `No se pudo validar el carrito (HTTP ${code}).`;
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
            method.disabled = method.value !== "card";
        });
        message.textContent =
            "El pago con tarjeta se realiza en modo Sandbox. No se procesarán cargos reales.";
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

    document.querySelectorAll('input[name="payment-method"]').forEach(method => {
        method.addEventListener("change", () => {
            getElemento("btnPaymentNext").disabled = method.value !== "card";
        });
    });

    getElemento("btnPaymentNext").addEventListener("click", showCardStep);
    getElemento("btnCardBack").addEventListener("click", showMethodStep);
    getElemento("btnUseCard").addEventListener("click", useSelectedCard);
    getElemento("btnComprar").addEventListener("click", buy);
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
