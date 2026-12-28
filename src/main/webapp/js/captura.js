import { appUrl, crearCliente, getElemento } from "./config.js?v=5";
import { redirectToLogin } from "./auth.js?v=5";
import { sessionReady } from "./header.js?v=1";

let foto = null;

function alta(form) {
    const usuario = {
        nombre: getElemento("nombre_articulo").value,
        descripcion: getElemento("descripcion_articulo").value,
        precio: getElemento("precio_articulo").value,
        cantidad: getElemento("cantidad_articulo").value,
        foto
    };

    crearCliente().postJson("alta_articulo", { usuario }, (code, result) => {
        if (code === 200) {
            form.reset();
            foto = null;
            getElemento("alta_imagen").src = appUrl("img/imgDefault.webp");
            alert("Artículo registrado correctamente.");
        } else if (code === 401) {
            redirectToLogin();
        } else {
            alert(JSON.stringify(result));
        }
    });
}

function readSingleFile(files, image) {
    const file = files[0];
    if (!file) {
        return;
    }

    if (!file.type.startsWith("image/")) {
        alert("Selecciona un archivo de imagen válido.");
        return;
    }

    const reader = new FileReader();
    reader.onload = () => {
        image.src = reader.result;
        foto = reader.result.split(",")[1];
    };
    reader.readAsDataURL(file);
}

async function inicializarCaptura() {
    const { user, error } = await sessionReady;
    if (error) {
        return;
    }
    if (!user) {
        redirectToLogin();
        return;
    }

    const form = getElemento("form-articulo");
    const inputImagen = getElemento("imagen_articulo");
    const vistaPrevia = getElemento("alta_imagen");
    getElemento("CapturaArticulo").style.display = "grid";

    form.addEventListener("submit", event => {
        event.preventDefault();
        alta(form);
    });

    inputImagen.addEventListener("change", () => {
        readSingleFile(inputImagen.files, vistaPrevia);
    });
}

inicializarCaptura();
