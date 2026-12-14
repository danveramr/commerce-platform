
import { crearCliente, getElemento, escaparHTML } from "./config.js";

// Consultar el contenido del carrito.
export function CarritoCompra() {
    const cliente = crearCliente();

    cliente.postJson("carrito", {}, (code, result) => {

        const contenedor = getElemento("ShoppingCart_art");
        const totalCompra = getElemento("total_compra");

        if (code !== 200) {
            alert(JSON.stringify(result));
            totalCompra.textContent = "Total de compra: 0";
            contenedor.innerHTML = "";
            return;
        }

        if (!Array.isArray(result) || result.length === 0) {
            contenedor.innerHTML = "<p>El carrito está vacío.</p>";
            totalCompra.textContent = "Total de compra: 0";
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
                : "svg/imgDefault.webp";

            const tarjeta = document.createElement("div");

            tarjeta.className = "articulo-carrito";
            tarjeta.dataset.articuloId = id;

            tarjeta.innerHTML = `
                <div>
                    <p>Nombre: ${nombre}</p>
                    <p>Cantidad: ${cantidad}</p>
                    <p>Precio: $${precio.toFixed(2)}</p>
                    <p>Costo: $${costo.toFixed(2)}</p>

                    <button
                        type="button"
                        data-action="eliminar"
                    >
                        Eliminar artículo
                    </button>
                </div>

                <div class="captura">
                    <img src="${imagen}" alt="Imagen del artículo">
                </div>
            `;

            contenedor.appendChild(tarjeta);
        });

        totalCompra.textContent =
            `Total de compra: $${precioTotal.toFixed(2)}`;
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
                "Total de compra: 0";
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
