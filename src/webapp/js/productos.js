import { appUrl, crearCliente, getElemento, escaparHTML } from "./config.js?v=5";
import { redirectToLogin } from "./auth.js?v=5";

function consulta() {
    crearCliente().postJson("consulta_articulo", {
        email: getElemento("consulta_articulo").value
    }, (code, result) => {
        if (code !== 200) {
            alert(JSON.stringify(result));
            return;
        }

        if (!Array.isArray(result) || result.length === 0) {
            alert("No se encontraron artículos.");
            return;
        }

        const contenedor = getElemento("resultado_articulos");
        contenedor.innerHTML = "";

        result.forEach(articulo => {
            const id = escaparHTML(articulo.id);
            const nombre = escaparHTML(articulo.nombre);
            const descripcion = escaparHTML(articulo.descripcion);
            const precio = escaparHTML(Number(articulo.precio).toFixed(2));
            const imagen = articulo.foto
                ? `data:image/jpeg;base64,${articulo.foto}`
                : appUrl("svg/imgDefault.webp");
            const tarjeta = document.createElement("div");

            tarjeta.className = "articulo";
            tarjeta.dataset.articuloId = id;
            tarjeta.innerHTML = `
                <img class="product-image" src="${imagen}" alt="${nombre}">
                <div class="product-content">
                    <h3>${nombre}</h3>
                    <p class="product-description">${descripcion}</p>
                    <p class="product-price">$${precio}</p>
                    <div class="product-actions">
                        <label>
                            Cantidad
                            <input type="number" min="1" value="1" class="cantidad-compra">
                        </label>
                        <button type="button" data-action="comprar">
                            Agregar al carrito
                        </button>
                    </div>
                </div>
            `;
            contenedor.appendChild(tarjeta);
        });
    });
}

function comprar(id, cantidad) {
    crearCliente().postJson("consulta_cantidad", {
        usuario: { id, cantidad }
    }, (code, result) => {
        if (code === 200) {
            alert("Artículo agregado al carrito.");
        } else if (code === 401) {
            redirectToLogin();
        } else {
            alert(JSON.stringify(result));
        }
    });
}

const searchForm = document.getElementById("search-form");
const results = getElemento("resultado_articulos");

searchForm.addEventListener("submit", event => {
    event.preventDefault();
    consulta();
});

results.addEventListener("click", event => {
    const button = event.target.closest('[data-action="comprar"]');
    if (!button) {
        return;
    }

    const card = button.closest(".articulo");
    const quantity = card.querySelector(".cantidad-compra").value;
    if (!Number.isInteger(Number(quantity)) || Number(quantity) < 1) {
        alert("Ingresa una cantidad válida.");
        return;
    }

    comprar(card.dataset.articuloId, quantity);
});
consulta();