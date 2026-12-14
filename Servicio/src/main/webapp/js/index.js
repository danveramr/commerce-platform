
import { alta, consulta, inicializarArticulos } from "./items.js";
import {
    CarritoCompra,
    eliminarCarrito,
    inicializarCarrito
} from "./cart.js";
import { authRequest, getAuthSession } from "./auth.js";

document.addEventListener("DOMContentLoaded", () => {

    // ==========================================
    // Inicialización de módulos
    // ==========================================

    inicializarArticulos();
    inicializarCarrito();

    // ==========================================
    // Referencias a elementos de la interfaz
    // ==========================================

    const capturaArticulo = document.getElementById("CapturaArticulo");
    const compraArticulo = document.getElementById("CompraArticulo");
    const shoppingCart = document.getElementById("ShoppingCart");

    const titulo = document.getElementById("titulo");
    const menu = document.getElementById("menu");

    const consultaArticulo = document.getElementById("consulta_articulo");
    const loginLink = document.getElementById("login-link");
    const authUser = document.getElementById("auth-user");
    const logoutButton = document.getElementById("btnLogout");
    const authMessage = document.getElementById("auth-message");
    // ==========================================
    // Funciones auxiliares
    // ==========================================

    function mostrarSeccion(seccion, textoTitulo) {

        capturaArticulo.style.display = "none";
        compraArticulo.style.display = "none";
        shoppingCart.style.display = "none";

        seccion.style.display = "grid";

        titulo.textContent = textoTitulo;
    }

    // ==========================================
    // Navegación entre secciones
    // ==========================================

    // Mostrar captura de artículos
    function mostrarCaptura() {

        mostrarSeccion(
            capturaArticulo,
            "Captura de artículos"
        );

    }

    // Mostrar compra de artículos
    function mostrarCompra() {

        mostrarSeccion(
            compraArticulo,
            "Compra de artículos"
        );

        consultaArticulo.value = "";

    }

    // Mostrar carrito de compras
    function mostrarCarritoCompra() {

        mostrarSeccion(
            shoppingCart,
            "Carrito de compra"
        );

        menu.style.display = "none";

        // Consultar el contenido actualizado del carrito
        CarritoCompra();

    }

    // Regresar a la sección de compra
    function seguirComprando() {

        mostrarSeccion(
            compraArticulo,
            "Compra de artículos"
        );

        menu.style.display = "grid";

        consultaArticulo.value = "";

    }

    // ==========================================
    // Eventos de navegación
    // ==========================================

    document
        .getElementById("btnCaptura")
        .addEventListener("click", mostrarCaptura);

    document
        .getElementById("btnCompra")
        .addEventListener("click", mostrarCompra);

    document
        .getElementById("btnCarrito")
        .addEventListener("click", mostrarCarritoCompra);

    document
        .getElementById("btnSeguirComprando")
        .addEventListener("click", seguirComprando);

    document
        .getElementById("btnAlta")
        .addEventListener("click", alta);

    document
        .getElementById("btnConsulta")
        .addEventListener("click", consulta);

    document
        .getElementById("btnEliminarCarrito")
        .addEventListener("click", eliminarCarrito);

    getAuthSession()
        .then(user => {
            if (!user) {
                return;
            }

            loginLink.hidden = true;
            authUser.textContent = `Hola, ${user.nombre}`;
            authUser.hidden = false;
            logoutButton.hidden = false;
        })
        .catch(error => {
            authMessage.textContent = `No se pudo consultar la sesión: ${error.message}`;
        });

    logoutButton.addEventListener("click", async () => {
        logoutButton.disabled = true;
        try {
            await authRequest("logout", {});
            window.location.reload();
        } catch (error) {
            authMessage.textContent = `No se pudo cerrar la sesión: ${error.message}`;
            logoutButton.disabled = false;
        }
    });

});