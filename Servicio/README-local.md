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
3. En Resend, crea una API key y verifica el dominio que usarás como remitente. Configura estas variables en el entorno del proceso/servicio de Tomcat y reinícialo:
   - `RESEND_API_KEY`: API key de Resend. No la guardes en el repositorio ni la compartas.
   - `RESEND_FROM`: remitente verificado, por ejemplo `Carri <no-reply@tudominio.com>`.
   - `AUTH_TOKEN_PEPPER`: secreto aleatorio de al menos 32 bytes para proteger los códigos en la base de datos. No lo guardes en el repositorio.
   - `AUTH_ALLOWED_ORIGINS`: opcional, lista separada por comas de orígenes exactos. Por omisión se permiten `http://localhost` y `http://127.0.0.1`.

   Puedes generar un pepper en PowerShell y guardarlo como variable de entorno del sistema:

   ```powershell
   $bytes = New-Object byte[] 32
   $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
   $rng.GetBytes($bytes)
   [Convert]::ToBase64String($bytes)
   $rng.Dispose()
   ```

   Conserva el mismo valor entre reinicios; cambiarlo invalida los códigos pendientes.
4. Ejecuta `mvn clean package` desde esta carpeta.
5. Copia `target/Servicio.war` a `webapps` de Tomcat 9.
6. Copia `mysql-connector-j-8.0.33.jar` desde `%USERPROFILE%\.m2\repository\com\mysql\mysql-connector-j\8.0.33\` a `lib` de Tomcat. Reinicia Tomcat después de copiar el driver.
7. Si MySQL no usa `root` sin contraseña, edita `src/main/webapp/META-INF/context.xml`.
8. Inicia Tomcat y abre `http://localhost/Carri/index.html`.

El servicio REST está en `http://localhost:8080/Servicio/rest`. La API key de Resend y el pepper deben estar disponibles para la cuenta de Windows que inicia Tomcat. Los códigos de verificación y recuperación vencen y solo se aceptan una vez; las contraseñas se almacenan con BCrypt.

## Rutas de autenticación

- `POST /auth/register`: crea una cuenta pendiente y envía el código.
- `POST /auth/verify-email` y `POST /auth/resend-verification`: verifica o reenvía el código.
- `POST /auth/login`, `GET /auth/session` y `POST /auth/logout`: administra la sesión.
- `POST /auth/forgot-password` y `POST /auth/reset-password`: solicita y aplica la recuperación.

Las cookies de sesión son `HttpOnly` y `SameSite=Lax`. Para producción se requiere HTTPS, cookie `Secure`, orígenes CORS explícitos y gestión de secretos fuera del repositorio.
