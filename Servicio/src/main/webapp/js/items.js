
import { crearCliente, getElemento, escaparHTML } from "./config.js";

let foto = null;

// Registrar un artículo.
export function alta() {
    const cliente = crearCliente();

    const usuario = {
        nombre: getElemento("nombre_articulo").value,
        descripcion: getElemento("descripcion_articulo").value,
        precio: getElemento("precio_articulo").value,
        cantidad: getElemento("cantidad_articulo").value,
        foto: foto
    };

    cliente.postJson("alta_articulo", { usuario }, (code, result) => {
        if (code === 200) {
            alert("Artículo registrado correctamente.");
        } else {
            alert(JSON.stringify(result));
        }
    });
}

// Leer la imagen seleccionada.
export function readSingleFile(files, imagen) {
    const archivo = files[0];

    if (!archivo) return;

    if (!archivo.type.startsWith("image/")) {
        alert("Selecciona un archivo de imagen válido.");
        return;
    }

    const lector = new FileReader();

    lector.onload = () => {
        imagen.src = lector.result;
        foto = lector.result.split(",")[1];
    };

    lector.readAsDataURL(archivo);
}

// Consultar artículos.
export function consulta() {
    const cliente = crearCliente();

    cliente.postJson("consulta_articulo", {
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
            const precio = escaparHTML(articulo.precio);

            const imagen = articulo.foto
                ? `data:image/jpeg;base64,${articulo.foto}`
                : "svg/imgDefault.webp";

            const tarjeta = document.createElement("div");

            tarjeta.className = "articulo";
            tarjeta.dataset.articuloId = id;

            tarjeta.innerHTML = `
                <p style="display:none;">${id}</p>
                <p>Nombre: ${nombre}</p>
                <p>Descripción: ${descripcion}</p>
                <p>Precio: $${precio}</p>

                <img src="${imagen}" alt="Imagen del artículo">

                <div style="text-align:center;">
                    <label>
                        Cantidad:
                        <input
                            type="number"
                            min="1"
                            value="1"
                            class="cantidad-compra"
                        >
                    </label>

                    <button type="button" data-action="comprar">
                        Comprar
                    </button>
                </div>

                <br><hr><br>
            `;

            contenedor.appendChild(tarjeta);
        });
    });
}

// Comprar un artículo.
export function comprar(id, cantidad) {
    const cliente = crearCliente();

    const usuario = {
        id: id,
        cantidad: cantidad
    };

    cliente.postJson("consulta_cantidad", { usuario }, (code, result) => {
        if (code === 200) {
            alert("Artículo agregado al carrito.");
        } else {
            alert(JSON.stringify(result));
        }
    });
}

// Asociar eventos a los elementos de consulta.
export function inicializarArticulos() {
    const contenedor = getElemento("resultado_articulos");

    contenedor.addEventListener("click", event => {
        const boton = event.target.closest('[data-action="comprar"]');

        if (!boton) return;

        const tarjeta = boton.closest(".articulo");

        const id = tarjeta.dataset.articuloId;
        const cantidad = tarjeta.querySelector(".cantidad-compra").value;

        if (!Number.isInteger(Number(cantidad)) || Number(cantidad) < 1) {
            alert("Ingresa una cantidad válida.");
            return;
        }

        comprar(id, cantidad);
    });

    const inputImagen = document.getElementById("imagen_articulo");

    if (inputImagen) {
        inputImagen.addEventListener("change", () => {
            readSingleFile(
                inputImagen.files,
                getElemento("imagenContainer").querySelector("img")
            );
        });
    }
}
