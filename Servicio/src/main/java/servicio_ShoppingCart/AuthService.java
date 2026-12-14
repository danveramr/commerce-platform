package servicio_ShoppingCart;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.naming.InitialContext;
import javax.sql.DataSource;
import javax.ws.rs.Consumes;
import javax.ws.rs.GET;
import javax.ws.rs.POST;
import javax.ws.rs.Path;
import javax.ws.rs.Produces;
import javax.ws.rs.core.Context;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.resend.ResendException;
import org.mindrot.jbcrypt.BCrypt;

@Path("auth")
@Produces(MediaType.APPLICATION_JSON)
public class AuthService
{
  private static final Logger LOGGER = Logger.getLogger(AuthService.class.getName());
  private static final Gson JSON = new Gson();
  private static final SecureRandom RANDOM = new SecureRandom();
  private static final int MAX_CODE_ATTEMPTS = 5;
  private static final int MAX_CODES_PER_HOUR = 5;
  private static final String VERIFICATION_TABLE = "tokens_verificacion";
  private static final String RECOVERY_TABLE = "tokens_recuperacion";
  private static final String DUMMY_PASSWORD_HASH =
      BCrypt.hashpw("timing-only-password", BCrypt.gensalt(12));
  private static final DataSource POOL = findDataSource();

  @Context
  private HttpServletRequest request;

  @POST
  @Path("register")
  @Consumes(MediaType.APPLICATION_JSON)
  public Response register(String body)
  {
    RegisterRequest input;
    try
    {
      input = parse(body, RegisterRequest.class);
    }
    catch (IllegalArgumentException e)
    {
      return error(400, "Revisa los datos del registro.");
    }

    input.nombre = clean(input.nombre);
    input.apellido = clean(input.apellido);
    input.correo = normalizeEmail(input.correo);
    String passwordError = passwordError(input.password);
    if (input.nombre.isEmpty() || input.nombre.length() > 100 ||
        input.apellido.isEmpty() || input.apellido.length() > 100 ||
        !validEmail(input.correo) || passwordError != null)
      return error(400, passwordError == null
          ? "Ingresa nombre, apellido y un correo válido."
          : passwordError);

    try
    {
      AuthEmailService.ensureConfigured();
      tokenPepper();

      int userId;
      String code;
      try (Connection connection = openConnection())
      {
        connection.setAutoCommit(false);
        try
        {
          if (findUserId(connection, input.correo) != null)
          {
            connection.rollback();
            return message(202, "Si el correo puede registrarse, recibirás un código de verificación.");
          }

          try (PreparedStatement insert = connection.prepareStatement(
              "INSERT INTO usuarios (nombre, apellido, correo, `password`) VALUES (?, ?, ?, ?)",
              Statement.RETURN_GENERATED_KEYS))
          {
            insert.setString(1, input.nombre);
            insert.setString(2, input.apellido);
            insert.setString(3, input.correo);
            insert.setString(4, BCrypt.hashpw(input.password, BCrypt.gensalt(12)));
            insert.executeUpdate();

            try (ResultSet keys = insert.getGeneratedKeys())
            {
              if (!keys.next())
                throw new SQLException("No se obtuvo el identificador de usuario.");
              userId = keys.getInt(1);
            }
          }

          code = createCode(connection, VERIFICATION_TABLE, userId, 10, "verification");
          connection.commit();
        }
        catch (SQLException | RateLimitException | IllegalStateException | IllegalArgumentException e)
        {
          connection.rollback();
          throw e;
        }
      }

      try
      {
        AuthEmailService.sendVerification(input.correo, input.nombre, code);
      }
      catch (ResendException e)
      {
        LOGGER.log(Level.SEVERE, "No se pudo enviar el correo de verificación.", e);
        return error(503, "La cuenta se creó, pero no se pudo enviar el correo. Intenta reenviar el código.");
      }
      catch (RuntimeException e)
      {
        LOGGER.log(Level.SEVERE, "Falló la conexión con Resend al enviar la verificación.", e);
        return error(503, "La cuenta se creó, pero no se pudo enviar el correo. Intenta reenviar el código.");
      }

      return message(202, "Cuenta creada. Revisa tu correo para obtener el código de verificación.");
    }
    catch (RateLimitException e)
    {
      return error(429, e.getMessage());
    }
    catch (IllegalStateException e)
    {
      LOGGER.log(Level.SEVERE, "Configuración incompleta del servicio de autenticación.", e);
      return error(503, "El correo no está configurado. Contacta al administrador.");
    }
    catch (SQLException e)
    {
      LOGGER.log(Level.SEVERE, "Error al registrar una cuenta.", e);
      return error(500, "No se pudo completar el registro.");
    }
  }

  @POST
  @Path("verify-email")
  @Consumes(MediaType.APPLICATION_JSON)
  public Response verifyEmail(String body)
  {
    VerificationRequest input;
    try
    {
      input = parse(body, VerificationRequest.class);
    }
    catch (IllegalArgumentException e)
    {
      return error(400, "Ingresa el correo y el código de verificación.");
    }

    input.correo = normalizeEmail(input.correo);
    if (!validEmail(input.correo) || !validCode(input.codigo))
      return error(400, "El código no es válido o ya venció.");

    try
    {
      tokenPepper();
    }
    catch (IllegalStateException e)
    {
      LOGGER.log(Level.SEVERE, "Falta configurar AUTH_TOKEN_PEPPER.", e);
      return error(503, "El servicio de verificación no está configurado.");
    }

    try (Connection connection = openConnection())
    {
      connection.setAutoCommit(false);
      try
      {
        Integer userId = findUserId(connection, input.correo);
        if (userId == null)
        {
          connection.commit();
          return error(400, "El código no es válido o ya venció.");
        }

        boolean valid = consumeCode(
            connection, VERIFICATION_TABLE, userId, input.codigo, "verification");
        connection.commit();
        if (!valid)
          return error(400, "El código no es válido o ya venció.");

        return message(200, "Correo verificado. Ya puedes iniciar sesión.");
      }
      catch (SQLException | RateLimitException | IllegalStateException | IllegalArgumentException e)
      {
        connection.rollback();
        throw e;
      }
    }
    catch (SQLException e)
    {
      LOGGER.log(Level.SEVERE, "Error al verificar el correo.", e);
      return error(500, "No se pudo verificar el correo.");
    }
  }

  @POST
  @Path("resend-verification")
  @Consumes(MediaType.APPLICATION_JSON)
  public Response resendVerification(String body)
  {
    EmailRequest input;
    try
    {
      input = parse(body, EmailRequest.class);
    }
    catch (IllegalArgumentException e)
    {
      return error(400, "Ingresa un correo válido.");
    }

    input.correo = normalizeEmail(input.correo);
    if (!validEmail(input.correo))
      return error(400, "Ingresa un correo válido.");

    try
    {
      AuthEmailService.ensureConfigured();
      tokenPepper();

      String code = null;
      String name = null;
      try (Connection connection = openConnection())
      {
        connection.setAutoCommit(false);
        try
        {
          UserRecord user = findUnverifiedUser(connection, input.correo);
          if (user != null)
          {
            code = createCode(connection, VERIFICATION_TABLE, user.id, 10, "verification");
            name = user.nombre;
          }
          connection.commit();
        }
        catch (SQLException | RateLimitException | IllegalStateException | IllegalArgumentException e)
        {
          connection.rollback();
          throw e;
        }
      }

      if (code != null)
      {
        try
        {
          AuthEmailService.sendVerification(input.correo, name, code);
        }
        catch (ResendException e)
        {
          LOGGER.log(Level.SEVERE, "No se pudo reenviar el correo de verificación.", e);
        }
        catch (RuntimeException e)
        {
          LOGGER.log(Level.SEVERE, "Falló la conexión con Resend al reenviar la verificación.", e);
        }
      }
      return message(202, "Si la cuenta existe y necesita verificación, enviaremos un nuevo código.");
    }
    catch (RateLimitException e)
    {
      return message(202, "Si la cuenta existe y necesita verificación, enviaremos un nuevo código.");
    }
    catch (IllegalStateException e)
    {
      LOGGER.log(Level.SEVERE, "Configuración incompleta del servicio de autenticación.", e);
      return error(503, "El correo no está configurado. Contacta al administrador.");
    }
    catch (SQLException e)
    {
      LOGGER.log(Level.SEVERE, "Error al reenviar el código de verificación.", e);
      return error(500, "No se pudo procesar la solicitud.");
    }
  }

  @POST
  @Path("login")
  @Consumes(MediaType.APPLICATION_JSON)
  public Response login(String body)
  {
    LoginRequest input;
    try
    {
      input = parse(body, LoginRequest.class);
    }
    catch (IllegalArgumentException e)
    {
      return error(400, "Ingresa correo y contraseña.");
    }

    input.correo = normalizeEmail(input.correo);
    if (!validEmail(input.correo) || input.password == null || input.password.isEmpty())
      return error(400, "Ingresa un correo y contraseña válidos.");

    try (Connection connection = openConnection();
         PreparedStatement query = connection.prepareStatement(
             "SELECT u.id, u.nombre, u.apellido, u.correo, u.`password`, " +
             "EXISTS (SELECT 1 FROM tokens_verificacion v " +
             "WHERE v.usuario_id = u.id AND v.fecha_uso IS NOT NULL) AS verificado " +
             "FROM usuarios u WHERE u.correo = ?"))
    {
      query.setString(1, input.correo);
      try (ResultSet result = query.executeQuery())
      {
        if (!result.next())
        {
          BCrypt.checkpw(input.password, DUMMY_PASSWORD_HASH);
          return error(401, "Correo, contraseña o verificación no válidos.");
        }

        String passwordHash = result.getString("password");
        boolean passwordMatches = BCrypt.checkpw(input.password, passwordHash);
        if (!passwordMatches || !result.getBoolean("verificado"))
          return error(401, "Correo, contraseña o verificación no válidos.");

        int userId = result.getInt("id");
        String firstName = result.getString("nombre");
        String lastName = result.getString("apellido");
        String email = result.getString("correo");

        HttpSession previousSession = request.getSession(false);
        if (previousSession != null)
          previousSession.invalidate();

        HttpSession session = request.getSession(true);
        session.setMaxInactiveInterval(30 * 60);
        session.setAttribute("authenticatedUserId", userId);

        Map<String, Object> user = new LinkedHashMap<String, Object>();
        user.put("id", userId);
        user.put("nombre", firstName);
        user.put("apellido", lastName);
        user.put("correo", email);
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("message", "Sesión iniciada.");
        response.put("usuario", user);
        return json(200, response);
      }
    }
    catch (SQLException e)
    {
      LOGGER.log(Level.SEVERE, "Error al iniciar sesión.", e);
      return error(500, "No se pudo iniciar sesión.");
    }
    catch (IllegalArgumentException e)
    {
      LOGGER.log(Level.SEVERE, "No se pudo validar la contraseña almacenada.", e);
      return error(500, "No se pudo iniciar sesión.");
    }
  }

  @GET
  @Path("session")
  public Response session()
  {
    HttpSession session = request.getSession(false);
    if (session == null)
      return error(401, "No hay una sesión activa.");

    Object userId = session.getAttribute("authenticatedUserId");
    if (!(userId instanceof Integer))
      return error(401, "No hay una sesión activa.");

    try (Connection connection = openConnection();
         PreparedStatement query = connection.prepareStatement(
             "SELECT id, nombre, apellido, correo FROM usuarios WHERE id = ?"))
    {
      query.setInt(1, (Integer) userId);
      try (ResultSet result = query.executeQuery())
      {
        if (!result.next())
        {
          session.invalidate();
          return error(401, "No hay una sesión activa.");
        }

        Map<String, Object> user = new LinkedHashMap<String, Object>();
        user.put("id", result.getInt("id"));
        user.put("nombre", result.getString("nombre"));
        user.put("apellido", result.getString("apellido"));
        user.put("correo", result.getString("correo"));
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("usuario", user);
        return json(200, response);
      }
    }
    catch (SQLException e)
    {
      LOGGER.log(Level.SEVERE, "Error al consultar la sesión.", e);
      return error(500, "No se pudo consultar la sesión.");
    }
  }

  @POST
  @Path("logout")
  @Consumes(MediaType.APPLICATION_JSON)
  public Response logout()
  {
    HttpSession session = request.getSession(false);
    if (session != null)
      session.invalidate();
    return message(200, "Sesión cerrada.");
  }

  @POST
  @Path("forgot-password")
  @Consumes(MediaType.APPLICATION_JSON)
  public Response forgotPassword(String body)
  {
    EmailRequest input;
    try
    {
      input = parse(body, EmailRequest.class);
    }
    catch (IllegalArgumentException e)
    {
      return error(400, "Ingresa un correo válido.");
    }

    input.correo = normalizeEmail(input.correo);
    if (!validEmail(input.correo))
      return error(400, "Ingresa un correo válido.");

    try
    {
      AuthEmailService.ensureConfigured();
      tokenPepper();

      String code = null;
      try (Connection connection = openConnection())
      {
        connection.setAutoCommit(false);
        try
        {
          Integer userId = findVerifiedUserId(connection, input.correo);
          if (userId != null)
            code = createCode(connection, RECOVERY_TABLE, userId, 15, "recovery");
          connection.commit();
        }
        catch (SQLException | RateLimitException | IllegalStateException | IllegalArgumentException e)
        {
          connection.rollback();
          throw e;
        }
      }

      if (code != null)
      {
        try
        {
          AuthEmailService.sendRecovery(input.correo, code);
        }
        catch (ResendException e)
        {
          LOGGER.log(Level.SEVERE, "No se pudo enviar el correo de recuperación.", e);
        }
        catch (RuntimeException e)
        {
          LOGGER.log(Level.SEVERE, "Falló la conexión con Resend al enviar la recuperación.", e);
        }
      }
      return message(202, "Si el correo corresponde a una cuenta verificada, recibirás un código.");
    }
    catch (RateLimitException e)
    {
      return message(202, "Si el correo corresponde a una cuenta verificada, recibirás un código.");
    }
    catch (IllegalStateException e)
    {
      LOGGER.log(Level.SEVERE, "Configuración incompleta del servicio de autenticación.", e);
      return error(503, "El correo no está configurado. Contacta al administrador.");
    }
    catch (SQLException e)
    {
      LOGGER.log(Level.SEVERE, "Error al solicitar recuperación de contraseña.", e);
      return error(500, "No se pudo procesar la solicitud.");
    }
  }

  @POST
  @Path("reset-password")
  @Consumes(MediaType.APPLICATION_JSON)
  public Response resetPassword(String body)
  {
    ResetPasswordRequest input;
    try
    {
      input = parse(body, ResetPasswordRequest.class);
    }
    catch (IllegalArgumentException e)
    {
      return error(400, "Revisa el correo, el código y la contraseña.");
    }

    input.correo = normalizeEmail(input.correo);
    String passwordError = passwordError(input.password);
    if (!validEmail(input.correo) || !validCode(input.codigo) || passwordError != null)
      return error(400, passwordError == null
          ? "El código no es válido o ya venció."
          : passwordError);

    try
    {
      tokenPepper();
    }
    catch (IllegalStateException e)
    {
      LOGGER.log(Level.SEVERE, "Falta configurar AUTH_TOKEN_PEPPER.", e);
      return error(503, "El servicio de recuperación no está configurado.");
    }

    try (Connection connection = openConnection())
    {
      connection.setAutoCommit(false);
      try
      {
        Integer userId = findVerifiedUserId(connection, input.correo);
        if (userId == null)
        {
          connection.commit();
          return error(400, "El código no es válido o ya venció.");
        }

        boolean valid = consumeCode(
            connection, RECOVERY_TABLE, userId, input.codigo, "recovery");
        if (!valid)
        {
          connection.commit();
          return error(400, "El código no es válido o ya venció.");
        }

        try (PreparedStatement update = connection.prepareStatement(
            "UPDATE usuarios SET `password` = ? WHERE id = ?"))
        {
          update.setString(1, BCrypt.hashpw(input.password, BCrypt.gensalt(12)));
          update.setInt(2, userId);
          update.executeUpdate();
        }

        try (PreparedStatement invalidate = connection.prepareStatement(
            "UPDATE tokens_recuperacion SET fecha_expiracion = CURRENT_TIMESTAMP " +
            "WHERE usuario_id = ? AND fecha_uso IS NULL"))
        {
          invalidate.setInt(1, userId);
          invalidate.executeUpdate();
        }

        connection.commit();
      }
      catch (SQLException | RateLimitException | IllegalStateException | IllegalArgumentException e)
      {
        connection.rollback();
        throw e;
      }
    }
    catch (SQLException e)
    {
      LOGGER.log(Level.SEVERE, "Error al cambiar la contraseña.", e);
      return error(500, "No se pudo cambiar la contraseña.");
    }

    HttpSession session = request.getSession(false);
    if (session != null)
      session.invalidate();
    return message(200, "Contraseña actualizada. Ya puedes iniciar sesión.");
  }

  private static DataSource findDataSource()
  {
    try
    {
      javax.naming.Context context = new InitialContext();
      return (DataSource) context.lookup("java:comp/env/jdbc/datasource_Servicio");
    }
    catch (javax.naming.NamingException e)
    {
      LOGGER.log(Level.SEVERE, "No se pudo cargar el origen de datos de autenticación.", e);
      return null;
    }
  }

  private static Connection openConnection() throws SQLException
  {
    if (POOL == null)
      throw new SQLException("El origen de datos no está disponible.");
    return POOL.getConnection();
  }

  private static <T> T parse(String body, Class<T> type)
  {
    try
    {
      T value = JSON.fromJson(body, type);
      if (value == null)
        throw new IllegalArgumentException("El cuerpo está vacío.");
      return value;
    }
    catch (JsonParseException e)
    {
      throw new IllegalArgumentException("El JSON no es válido.", e);
    }
  }

  private static Integer findUserId(Connection connection, String email) throws SQLException
  {
    try (PreparedStatement query = connection.prepareStatement(
        "SELECT id FROM usuarios WHERE correo = ?"))
    {
      query.setString(1, email);
      try (ResultSet result = query.executeQuery())
      {
        return result.next() ? result.getInt(1) : null;
      }
    }
  }

  private static Integer findVerifiedUserId(Connection connection, String email)
      throws SQLException
  {
    try (PreparedStatement query = connection.prepareStatement(
        "SELECT u.id FROM usuarios u WHERE u.correo = ? AND EXISTS (" +
        "SELECT 1 FROM tokens_verificacion v WHERE v.usuario_id = u.id " +
        "AND v.fecha_uso IS NOT NULL)"))
    {
      query.setString(1, email);
      try (ResultSet result = query.executeQuery())
      {
        return result.next() ? result.getInt(1) : null;
      }
    }
  }

  private static UserRecord findUnverifiedUser(Connection connection, String email)
      throws SQLException
  {
    try (PreparedStatement query = connection.prepareStatement(
        "SELECT u.id, u.nombre FROM usuarios u WHERE u.correo = ? AND NOT EXISTS (" +
        "SELECT 1 FROM tokens_verificacion v WHERE v.usuario_id = u.id " +
        "AND v.fecha_uso IS NOT NULL)"))
    {
      query.setString(1, email);
      try (ResultSet result = query.executeQuery())
      {
        if (!result.next())
          return null;
        UserRecord user = new UserRecord();
        user.id = result.getInt("id");
        user.nombre = result.getString("nombre");
        return user;
      }
    }
  }

  private static String createCode(Connection connection, String table, int userId,
      int expirationMinutes, String purpose) throws SQLException
  {
    String unusedVerificationFilter = VERIFICATION_TABLE.equals(table)
        ? " AND fecha_uso IS NULL"
        : "";
    try (PreparedStatement cleanup = connection.prepareStatement(
        "DELETE FROM " + table +
        " WHERE fecha_creacion < DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 30 DAY)" +
        unusedVerificationFilter))
    {
      cleanup.executeUpdate();
    }

    if (countRecentCodes(connection, table, userId) >= MAX_CODES_PER_HOUR)
      throw new RateLimitException("Se alcanzó el límite de códigos. Intenta más tarde.");

    try (PreparedStatement expire = connection.prepareStatement(
        "UPDATE " + table + " SET fecha_expiracion = CURRENT_TIMESTAMP " +
        "WHERE usuario_id = ? AND fecha_uso IS NULL AND fecha_expiracion > CURRENT_TIMESTAMP"))
    {
      expire.setInt(1, userId);
      expire.executeUpdate();
    }

    String code = String.format(Locale.ROOT, "%08d", RANDOM.nextInt(100000000));
    try (PreparedStatement insert = connection.prepareStatement(
        "INSERT INTO " + table +
        " (usuario_id, token_hash, fecha_expiracion, intentos) " +
        "VALUES (?, ?, DATE_ADD(CURRENT_TIMESTAMP, INTERVAL ? MINUTE), 0)"))
    {
      insert.setInt(1, userId);
      insert.setString(2, hashCode(code, purpose));
      insert.setInt(3, expirationMinutes);
      insert.executeUpdate();
    }
    return code;
  }

  private static int countRecentCodes(Connection connection, String table, int userId)
      throws SQLException
  {
    try (PreparedStatement query = connection.prepareStatement(
        "SELECT COUNT(*) FROM " + table +
        " WHERE usuario_id = ? AND fecha_creacion >= DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 1 HOUR)"))
    {
      query.setInt(1, userId);
      try (ResultSet result = query.executeQuery())
      {
        result.next();
        return result.getInt(1);
      }
    }
  }

  private static boolean consumeCode(Connection connection, String table, int userId,
      String code, String purpose) throws SQLException
  {
    long tokenId;
    String storedHash;
    int attempts;
    try (PreparedStatement query = connection.prepareStatement(
        "SELECT id, token_hash, intentos FROM " + table +
        " WHERE usuario_id = ? AND fecha_uso IS NULL " +
        "AND fecha_expiracion > CURRENT_TIMESTAMP AND intentos < ? " +
        "ORDER BY fecha_creacion DESC LIMIT 1 FOR UPDATE"))
    {
      query.setInt(1, userId);
      query.setInt(2, MAX_CODE_ATTEMPTS);
      try (ResultSet result = query.executeQuery())
      {
        if (!result.next())
          return false;
        tokenId = result.getLong("id");
        storedHash = result.getString("token_hash");
        attempts = result.getInt("intentos");
      }
    }

    if (!MessageDigest.isEqual(
        storedHash.getBytes(StandardCharsets.US_ASCII),
        hashCode(code, purpose).getBytes(StandardCharsets.US_ASCII)))
    {
      int nextAttempts = attempts + 1;
      try (PreparedStatement update = connection.prepareStatement(
          "UPDATE " + table + " SET intentos = ?, " +
          "fecha_expiracion = CASE WHEN ? >= ? THEN CURRENT_TIMESTAMP " +
          "ELSE fecha_expiracion END WHERE id = ?"))
      {
        update.setInt(1, nextAttempts);
        update.setInt(2, nextAttempts);
        update.setInt(3, MAX_CODE_ATTEMPTS);
        update.setLong(4, tokenId);
        update.executeUpdate();
      }
      return false;
    }

    try (PreparedStatement update = connection.prepareStatement(
        "UPDATE " + table + " SET fecha_uso = CURRENT_TIMESTAMP WHERE id = ?"))
    {
      update.setLong(1, tokenId);
      update.executeUpdate();
    }
    return true;
  }

  private static String hashCode(String code, String purpose)
  {
    try
    {
      javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
      mac.init(new javax.crypto.spec.SecretKeySpec(tokenPepper(), "HmacSHA256"));
      byte[] digest = mac.doFinal((purpose + ":" + code).getBytes(StandardCharsets.UTF_8));
      StringBuilder hex = new StringBuilder(64);
      for (byte value : digest)
        hex.append(String.format(Locale.ROOT, "%02x", value & 0xff));
      return hex.toString();
    }
    catch (java.security.GeneralSecurityException e)
    {
      throw new IllegalStateException("No se pudo proteger el código de verificación.", e);
    }
  }

  private static byte[] tokenPepper()
  {
    String pepper = System.getenv("AUTH_TOKEN_PEPPER");
    if (pepper == null || pepper.getBytes(StandardCharsets.UTF_8).length < 32)
      throw new IllegalStateException("AUTH_TOKEN_PEPPER debe tener al menos 32 bytes.");
    return pepper.getBytes(StandardCharsets.UTF_8);
  }

  private static String normalizeEmail(String email)
  {
    return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
  }

  private static String clean(String value)
  {
    return value == null ? "" : value.trim();
  }

  private static boolean validEmail(String email)
  {
    return email.length() <= 150 &&
        email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
  }

  private static boolean validCode(String code)
  {
    return code != null && code.matches("[0-9]{8}");
  }

  private static String passwordError(String password)
  {
    if (password == null || password.length() < 12)
      return "La contraseña debe tener al menos 12 caracteres.";
    if (password.getBytes(StandardCharsets.UTF_8).length > 72)
      return "La contraseña no puede exceder 72 bytes UTF-8.";
    return null;
  }

  private static Response message(int status, String message)
  {
    Map<String, Object> response = new LinkedHashMap<String, Object>();
    response.put("message", message);
    return json(status, response);
  }

  private static Response error(int status, String message)
  {
    Map<String, Object> response = new LinkedHashMap<String, Object>();
    response.put("message", message);
    return json(status, response);
  }

  private static Response json(int status, Object body)
  {
    return Response.status(status)
        .type(MediaType.APPLICATION_JSON_TYPE)
        .entity(JSON.toJson(body))
        .build();
  }

  private static final class RegisterRequest
  {
    String nombre;
    String apellido;
    String correo;
    String password;
  }

  private static final class VerificationRequest
  {
    String correo;
    String codigo;
  }

  private static final class EmailRequest
  {
    String correo;
  }

  private static final class LoginRequest
  {
    String correo;
    String password;
  }

  private static final class ResetPasswordRequest
  {
    String correo;
    String codigo;
    String password;
  }

  private static final class UserRecord
  {
    int id;
    String nombre;
  }

  private static final class RateLimitException extends RuntimeException
  {
    private static final long serialVersionUID = 1L;

    RateLimitException(String message)
    {
      super(message);
    }
  }
}
