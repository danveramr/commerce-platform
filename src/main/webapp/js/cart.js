
import { appUrl, crearCliente, getElemento, escaparHTML } from "./config.js?v=5";
import { redirectToLogin } from "./auth.js?v=5";
import { sessionReady } from "./header.js?v=1";

// Consultar el contenido del carrito.
export function CarritoCompra() {
    const cliente = crearCliente();

    cliente.postJson("carrito", {}, (code, result) => {

        const contenedor = getElemento("ShoppingCart_art");
        const totalCompra = getElemento("total_compra");
        const proceedButton = getElemento("btnProcederPago");
        proceedButton.disabled = true;

        if (code !== 200) {
            if (code === 401) {
                redirectToLogin();
                return;
            }
            alert(JSON.stringify(result));
            totalCompra.textContent = "Total de compra: $0.00";
            contenedor.innerHTML = "";
            return;
        }

        if (!Array.isArray(result) || result.length === 0) {
            contenedor.innerHTML = '<p class="cart-empty">Tu carrito está vacío. Explora los artículos disponibles para empezar.</p>';
            totalCompra.textContent = "Total de compra: $0.00";
            return;
        }

        let precioTotal = 0;

        contenedor.innerHTML = "";

        result.forEach(articulo => {
            const id = escaparHTML(articulo.id);
            const nombre = escaparHTML(articulo.nombre);
            const cantidad = Number(articulo.cantidad);
            const precio = Number(articulo.precio);

            const costo = precio * cantidad;

            precioTotal += costo;

            // Validar el contenido de la imagen Base64.
            const fotoValida = articulo.foto &&
                /^[A-Za-z0-9+/=]+$/.test(articulo.foto);

            const imagen = fotoValida
                ? `data:image/jpeg;base64,${articulo.foto}`
                : appUrl("img/imgDefault.webp");

            const tarjeta = document.createElement("div");

            tarjeta.className = "articulo-carrito";
            tarjeta.dataset.articuloId = id;

            tarjeta.innerHTML = `
                <div class="cart-item-details">
                    <h3>${nombre}</h3>
                    <p>Cantidad: ${cantidad}</p>
                    <p>Precio unitario: $${precio.toFixed(2)}</p>
                    <p class="cart-item-subtotal">Subtotal: $${costo.toFixed(2)}</p>
                    <button
                        type="button"
                        class="button-danger"
                        data-action="eliminar"
                    >
                        Eliminar artículo
                    </button>
                </div>
                <img class="cart-item-image" src="${imagen}" alt="${nombre}">
            `;

            contenedor.appendChild(tarjeta);
        });

        totalCompra.textContent =
            `Total de compra: $${precioTotal.toFixed(2)}`;
        proceedButton.disabled = false;
    });
}

// Eliminar un artículo del carrito.
export function eliminar(id) {
    const cliente = crearCliente();

    const usuario = { id: id };

    cliente.postJson("eliminar", { usuario }, (code, result) => {
        if (code === 200) {
            alert("Artículo eliminado del carrito.");
            CarritoCompra();
        } else if (code === 401) {
            redirectToLogin();
        } else {
            alert(JSON.stringify(result));
        }
    });
}

// Eliminar el carrito completo.
export function eliminarCarrito() {
    const cliente = crearCliente();

    cliente.postJson("eliminarCarrito", {}, (code, result) => {
        if (code === 200) {
            alert("Carrito eliminado.");

            getElemento("ShoppingCart_art").innerHTML = "";
            getElemento("total_compra").textContent =
                "Total de compra: $0.00";
            getElemento("btnProcederPago").disabled = true;
        } else if (code === 401) {
            redirectToLogin();
        } else {
            alert(JSON.stringify(result));
        }
    });
}

// Asociar eventos de eliminación.
export function inicializarCarrito() {
    const contenedor = getElemento("ShoppingCart_art");

    contenedor.addEventListener("click", event => {
        const boton = event.target.closest('[data-action="eliminar"]');

        if (!boton) return;

        const tarjeta = boton.closest(".articulo-carrito");

        if (tarjeta) {
            eliminar(tarjeta.dataset.articuloId);
        }
    });
}

async function inicializarPaginaCarrito() {
    const { user, error } = await sessionReady;
    if (error) {
        return;
    }
    if (!user) {
        redirectToLogin();
        return;
    }

    inicializarCarrito();
    getElemento("btnEliminarCarrito").addEventListener("click", eliminarCarrito);
    getElemento("btnProcederPago").addEventListener("click", () => {
        window.location.assign(appUrl("pages/payment.html"));
    });
    CarritoCompra();
}

inicializarPaginaCarrito();
