
const apiHost = window.location.hostname || "localhost";
const apiProtocol = window.location.protocol === "https:" ? "https:" : "http:";
const appRootUrl = new URL("../", import.meta.url);
export const API_URL = `${apiProtocol}//${apiHost}:8080/Servicio/rest/ws`;
export const AUTH_URL = API_URL.replace(/\/ws$/, "/auth");
export const CARDS_URL = API_URL.replace(/\/ws$/, "/cards");
export const CHECKOUT_URL = API_URL.replace(/\/ws$/, "/checkout");

export function appUrl(path) {
    return new URL(path, appRootUrl).href;
}

export function crearCliente() {
    const Cliente = globalThis.WSClient;

    if (typeof Cliente !== "function") {
        throw new Error("No se pudo cargar WSClient.js");
    }

    return new Cliente(API_URL);
}

// Obtiene un elemento HTML por su ID.
export function getElemento(id) {
    const elemento = document.getElementById(id);

    if (!elemento) {
        throw new Error(`No se encontró el elemento: ${id}`);
    }

    return elemento;
}

// Evita insertar directamente contenido HTML proveniente del servidor.
export function escaparHTML(valor) {
    return String(valor ?? "").replace(/[&<>"']/g, caracter => ({
        "&": "&amp;",
        "<": "&lt;",
        ">": "&gt;",
        '"': "&quot;",
        "'": "&#39;"
    })[caracter]);
}
