const footerSlot = document.querySelector("[data-shared-footer]");

if (footerSlot) {
    const footerUrl = new URL("../pages/partials/footer.html", import.meta.url);

    fetch(footerUrl)
        .then(response => {
            if (!response.ok) {
                throw new Error(`HTTP ${response.status}`);
            }

            return response.text();
        })
        .then(markup => {
            footerSlot.innerHTML = markup;
        })
        .catch(error => {
            console.error("No se pudo cargar el footer compartido.", error);
        });
}
