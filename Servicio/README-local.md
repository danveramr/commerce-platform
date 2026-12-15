# Ejecución local en Windows

El HTML puede servirse desde Apache de XAMPP. El servicio REST Java se ejecuta en Tomcat 9 y MySQL en XAMPP.

## Requisitos

- JDK 8 o posterior y Maven.
- Tomcat 9.
- XAMPP con MySQL iniciado.
- Una cuenta de Resend, una API key y un dominio de envío verificado.

## Preparación

1. En phpMyAdmin (`http://localhost/phpmyadmin`), importa `database/schema.sql`. El esquema usa la base `DIPAC`, igual que `src/main/webapp/META-INF/context.xml`.
2. Si ya habías creado `tokens_verificacion` y `tokens_recuperacion` con el DDL anterior, ejecuta una sola vez `database/auth-migration.sql` para agregar el contador de intentos.
3. Si la tabla existente `carrito_compra` no tiene la columna `id_carrito` (el esquema anterior usaba un carrito global), ejecuta `database/session-cart-migration.sql`. La migración se detiene si encuentra artículos en ese carrito para evitar perder datos o ajustar mal el inventario. Si ya existen `carritos` y `carrito_compra.id_carrito`, no es necesario ejecutarla.
4. En Resend, crea una API key y verifica el dominio que usarás como remitente. Configura estas variables en el entorno del proceso/servicio de Tomcat y reinícialo:
   - `RESEND_API_KEY`: API key de Resend. No la guardes en el repositorio ni la compartas.
   - `RESEND_FROM`: remitente verificado, por ejemplo `Carri <no-reply@tudominio.com>`.
   - `AUTH_TOKEN_PEPPER`: secreto aleatorio de al menos 32 bytes para proteger los códigos en la base de datos. No lo guardes en el repositorio.
   - `AUTH_ALLOWED_ORIGINS`: opcional, lista separada por comas de orígenes exactos. En desarrollo HTTP se permiten por omisión `localhost` y `127.0.0.1` con cualquier puerto.

   Puedes generar un pepper en PowerShell y guardarlo como variable de entorno del sistema:

   ```powershell
   $bytes = New-Object byte[] 32
   $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
   $rng.GetBytes($bytes)
   [Convert]::ToBase64String($bytes)
   $rng.Dispose()
   ```

   Conserva el mismo valor entre reinicios; cambiarlo invalida los códigos pendientes.
5. Ejecuta `mvn clean package` desde esta carpeta.
6. Copia `target/Servicio.war` a `webapps` de Tomcat 9.
7. Copia `mysql-connector-j-8.0.33.jar` desde `%USERPROFILE%\.m2\repository\com\mysql\mysql-connector-j\8.0.33\` a `lib` de Tomcat. Reinicia Tomcat después de copiar el driver.
8. Si MySQL no usa `root` sin contraseña, edita `src/main/webapp/META-INF/context.xml`.
9. Inicia Tomcat y abre `http://localhost/Carri/index.html`.

El servicio REST está en `http://localhost:8080/Servicio/rest`. La API key de Resend y el pepper deben estar disponibles para la cuenta de Windows que inicia Tomcat. Los códigos de verificación y recuperación vencen y solo se aceptan una vez; las contraseñas se almacenan con BCrypt.

## Rutas de autenticación

- `POST /auth/register`: crea una cuenta pendiente y envía el código.
- `POST /auth/verify-email` y `POST /auth/resend-verification`: verifica o reenvía el código.
- `POST /auth/login`, `GET /auth/session` y `POST /auth/logout`: administra la sesión.
- `POST /auth/forgot-password` y `POST /auth/reset-password`: solicita y aplica la recuperación.

El login crea una sesión `HttpSession` de 30 minutos, identificada con una cookie `HttpOnly` y `SameSite=Lax`; el cierre de sesión la invalida. El catálogo se puede consultar sin iniciar sesión. La captura de artículos y las operaciones del carrito requieren sesión, y cada carrito se guarda separado por usuario. El esquema no define roles, por lo que cualquier cuenta autenticada puede registrar artículos.

Las rutas `POST /ws/consulta_cantidad`, `POST /ws/carrito`, `POST /ws/eliminar` y `POST /ws/eliminarCarrito`, además de `POST /ws/alta_articulo`, requieren sesión. Para producción se requiere HTTPS, cookie `Secure`, orígenes CORS explícitos y gestión de secretos fuera del repositorio.

## Páginas del frontend

- `index.html`: inicio.
- `pages/productos.html`: búsqueda pública del catálogo y acciones para agregar al carrito.
- `pages/captura.html`: alta de artículos para usuarios autenticados.
- `pages/cart.html`: consulta, eliminación y vaciado del carrito del usuario.
- `pages/payment.html`: selección visual de método; no procesa transacciones ni recopila datos financieros.
- Las páginas de autenticación siguen en `pages/`.

El encabezado se carga desde `partials/header.html` mediante `js/header.js`. Este consulta `GET /auth/session` al cargar cada página y muestra el menú de cuenta o el enlace de inicio de sesión según la sesión del servidor. Los enlaces y recursos internos se resuelven desde la URL del módulo, de modo que no dependen de que la aplicación esté desplegada en la raíz.

El contenido del carrito permanece en MySQL asociado a la cuenta. Cada visita a `pages/cart.html` vuelve a consultar `POST /ws/carrito`; no depende de variables en memoria ni de `localStorage`.
