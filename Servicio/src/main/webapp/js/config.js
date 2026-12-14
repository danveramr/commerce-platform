
export const API_URL = "http://localhost:8080/Servicio/rest/ws";
export const AUTH_URL = API_URL.replace(/\/ws$/, "/auth");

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
