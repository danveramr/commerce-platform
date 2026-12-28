package servicio_ShoppingCart;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.naming.InitialContext;
import javax.servlet.http.HttpServletRequest;
import javax.sql.DataSource;
import javax.ws.rs.Consumes;
import javax.ws.rs.GET;
import javax.ws.rs.POST;
import javax.ws.rs.Path;
import javax.ws.rs.Produces;
import javax.ws.rs.core.Context;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.annotations.SerializedName;

@Path("cards")
@Produces(MediaType.APPLICATION_JSON)
public class CardService
{
  private static final Logger LOGGER = Logger.getLogger(CardService.class.getName());
  private static final Gson JSON = new Gson();
  private static final DataSource POOL = findDataSource();

  @Context
  private HttpServletRequest request;

  @GET
  @Path("config")
  public Response config()
  {
    Integer userId = authenticatedUserId();
    if (userId == null)
      return unauthorized();

    try
    {
      Map<String, Object> result = new LinkedHashMap<String, Object>();
      result.put("publicKey", ConektaClient.publicKey());
      return json(200, result);
    }
    catch (IllegalStateException e)
    {
      LOGGER.log(Level.SEVERE, "Falta configurar la llave pública de Conekta.", e);
      return error(503, "El servicio de tarjetas no está configurado.");
    }
  }

  @GET
  @Path("")
  public Response list()
  {
    Integer userId = authenticatedUserId();
    if (userId == null)
      return unauthorized();

    try (Connection connection = openConnection();
         PreparedStatement query = connection.prepareStatement(
             "SELECT id, brand, last4, exp_month, exp_year " +
                 "FROM tarjetas_conekta WHERE usuario_id = ? " +
                 "ORDER BY fecha_creacion DESC"))
    {
      query.setInt(1, userId);
      try (ResultSet result = query.executeQuery())
      {
        List<Map<String, Object>> cards = new ArrayList<Map<String, Object>>();
        while (result.next())
        {
          Map<String, Object> card = new LinkedHashMap<String, Object>();
          card.put("id", result.getLong("id"));
          card.put("brand", result.getString("brand"));
          card.put("last4", result.getString("last4"));
          card.put("expMonth", nullableInt(result, "exp_month"));
          card.put("expYear", nullableInt(result, "exp_year"));
          cards.add(card);
        }
        return json(200, cards);
      }
    }
    catch (SQLException e)
    {
      LOGGER.log(Level.SEVERE, "No se pudo consultar las tarjetas del usuario.", e);
      return error(500, "No se pudieron consultar las tarjetas.");
    }
  }

  @POST
  @Path("")
  @Consumes(MediaType.APPLICATION_JSON)
  public Response add(String body)
  {
    Integer userId = authenticatedUserId();
    if (userId == null)
      return unauthorized();

    CardRequest input;
    try
    {
      input = JSON.fromJson(body, CardRequest.class);
    }
    catch (JsonParseException e)
    {
      return error(400, "Los datos de la tarjeta no son válidos.");
    }

    if (input == null || input.tokenId == null || !input.tokenId.matches("tok_[A-Za-z0-9]+"))
      return error(400, "El token de la tarjeta no es válido.");

    if (input.replaceCardId != null && input.replaceCardId <= 0)
      return error(400, "La tarjeta que se desea cambiar no es válida.");

    ConektaClient conekta;
    try
    {
      conekta = new ConektaClient();
    }
    catch (IllegalStateException e)
    {
      LOGGER.log(Level.SEVERE, "Falta configurar la llave privada de Conekta.", e);
      return error(503, "El servicio de tarjetas no está configurado.");
    }

    ConektaClient.PaymentSource source;
    String customerId;
    try (Connection connection = openConnection())
    {
      UserData user = findUser(connection, userId);
      if (user == null)
        return error(404, "La cuenta no existe.");

      customerId = getOrCreateCustomerId(connection, user, conekta);
      source = conekta.createPaymentSource(customerId, input.tokenId);
    }
    catch (ConektaApiException e)
    {
      LOGGER.log(Level.WARNING, "Conekta rechazó el alta de una tarjeta (HTTP " + e.status + ").");
      return error(502, "No se pudo agregar la tarjeta.");
    }
    catch (SQLException e)
    {
      LOGGER.log(Level.SEVERE, "No se pudo preparar el alta de una tarjeta.", e);
      return error(500, "No se pudo agregar la tarjeta.");
    }

    String oldSourceId = null;
    try (Connection connection = openConnection())
    {
      connection.setAutoCommit(false);
      try
      {
        if (input.replaceCardId != null)
        {
          oldSourceId = findSourceId(connection, userId, input.replaceCardId);
          if (oldSourceId == null)
          {
            connection.rollback();
            cleanupSource(conekta, customerId, source.id);
            return error(404, "La tarjeta que se desea cambiar no existe.");
          }
        }

        try (PreparedStatement insert = connection.prepareStatement(
            "INSERT INTO tarjetas_conekta " +
                "(usuario_id, conekta_payment_source_id, brand, last4, exp_month, exp_year) " +
                "VALUES (?, ?, ?, ?, ?, ?)"))
        {
          insert.setInt(1, userId);
          insert.setString(2, source.id);
          insert.setString(3, source.brand);
          insert.setString(4, source.last4);
          setNullableInt(insert, 5, source.expMonth);
          setNullableInt(insert, 6, source.expYear);
          insert.executeUpdate();
        }

        if (input.replaceCardId != null)
        {
          try (PreparedStatement delete = connection.prepareStatement(
              "DELETE FROM tarjetas_conekta WHERE id = ? AND usuario_id = ?"))
          {
            delete.setLong(1, input.replaceCardId);
            delete.setInt(2, userId);
            delete.executeUpdate();
          }
        }

        connection.commit();
      }
      catch (SQLException e)
      {
        connection.rollback();
        cleanupSource(conekta, customerId, source.id);
        throw e;
      }
      finally
      {
        connection.setAutoCommit(true);
      }
    }
    catch (SQLException e)
    {
      LOGGER.log(Level.SEVERE, "No se pudo guardar la tarjeta del usuario.", e);
      return error(500, "No se pudo guardar la tarjeta.");
    }

    if (oldSourceId != null)
    {
      try
      {
        conekta.deletePaymentSource(customerId, oldSourceId);
      }
      catch (ConektaApiException e)
      {
        LOGGER.log(Level.WARNING, "No se pudo eliminar la tarjeta anterior en Conekta.", e);
        return json(200, withWarning(
            "La tarjeta se agregó, pero no se pudo eliminar la anterior.",
            cardSummary(source)));
      }
    }

    return json(200, cardSummary(source));
  }

  @POST
  @Path("delete")
  @Consumes(MediaType.APPLICATION_JSON)
  public Response delete(String body)
  {
    Integer userId = authenticatedUserId();
    if (userId == null)
      return unauthorized();

    CardRequest input;
    try
    {
      input = JSON.fromJson(body, CardRequest.class);
    }
    catch (JsonParseException e)
    {
      return error(400, "Los datos de la tarjeta no son válidos.");
    }

    if (input == null || input.cardId == null || input.cardId <= 0)
      return error(400, "La tarjeta que se desea eliminar no es válida.");

    ConektaClient conekta;
    try
    {
      conekta = new ConektaClient();
    }
    catch (IllegalStateException e)
    {
      LOGGER.log(Level.SEVERE, "Falta configurar la llave privada de Conekta.", e);
      return error(503, "El servicio de tarjetas no está configurado.");
    }

    try (Connection connection = openConnection())
    {
      String customerId = findCustomerId(connection, userId);
      String sourceId = findSourceId(connection, userId, input.cardId);
      if (customerId == null || sourceId == null)
        return error(404, "La tarjeta no existe.");

      conekta.deletePaymentSource(customerId, sourceId);

      try (PreparedStatement delete = connection.prepareStatement(
          "DELETE FROM tarjetas_conekta WHERE id = ? AND usuario_id = ?"))
      {
        delete.setLong(1, input.cardId);
        delete.setInt(2, userId);
        delete.executeUpdate();
      }

      return json(200, message("Tarjeta eliminada."));
    }
    catch (ConektaApiException e)
    {
      LOGGER.log(Level.WARNING, "Conekta rechazó la eliminación de una tarjeta (HTTP " + e.status + ").");
      return error(502, "No se pudo eliminar la tarjeta.");
    }
    catch (SQLException e)
    {
      LOGGER.log(Level.SEVERE, "No se pudo eliminar la tarjeta del usuario.", e);
      return error(500, "No se pudo eliminar la tarjeta.");
    }
  }

  private static DataSource findDataSource()
  {
    try
    {
      return (DataSource) new InitialContext().lookup("java:comp/env/jdbc/datasource_Servicio");
    }
    catch (Exception e)
    {
      throw new IllegalStateException("No se pudo cargar el datasource.", e);
    }
  }

  private Connection openConnection() throws SQLException
  {
    return POOL.getConnection();
  }

  private Integer authenticatedUserId()
  {
    return AuthSession.userId(request);
  }

  private Response unauthorized()
  {
    return error(401, "Debes iniciar sesión para administrar tus tarjetas.");
  }

  private static UserData findUser(Connection connection, int userId) throws SQLException
  {
    try (PreparedStatement query = connection.prepareStatement(
        "SELECT nombre, apellido, correo, conekta_customer_id " +
            "FROM usuarios WHERE id = ?"))
    {
      query.setInt(1, userId);
      try (ResultSet result = query.executeQuery())
      {
        if (!result.next())
          return null;

        return new UserData(
            userId,
            result.getString("nombre"),
            result.getString("apellido"),
            result.getString("correo"),
            result.getString("conekta_customer_id"));
      }
    }
  }

  private static String getOrCreateCustomerId(
      Connection connection,
      UserData user,
      ConektaClient conekta)
      throws SQLException, ConektaApiException
  {
    if (user.customerId != null && !user.customerId.trim().isEmpty())
      return user.customerId;

    String customerId = conekta.createCustomer(
        user.firstName + " " + user.lastName,
        user.email);

    try (PreparedStatement update = connection.prepareStatement(
        "UPDATE usuarios SET conekta_customer_id = ? " +
            "WHERE id = ? AND conekta_customer_id IS NULL"))
    {
      update.setString(1, customerId);
      update.setInt(2, user.id);
      update.executeUpdate();
    }

    return customerId;
  }

  private static String findCustomerId(Connection connection, int userId) throws SQLException
  {
    try (PreparedStatement query = connection.prepareStatement(
        "SELECT conekta_customer_id FROM usuarios WHERE id = ?"))
    {
      query.setInt(1, userId);
      try (ResultSet result = query.executeQuery())
      {
        return result.next() ? result.getString(1) : null;
      }
    }
  }

  private static String findSourceId(Connection connection, int userId, long cardId)
      throws SQLException
  {
    try (PreparedStatement query = connection.prepareStatement(
        "SELECT conekta_payment_source_id FROM tarjetas_conekta " +
            "WHERE id = ? AND usuario_id = ?"))
    {
      query.setLong(1, cardId);
      query.setInt(2, userId);
      try (ResultSet result = query.executeQuery())
      {
        return result.next() ? result.getString(1) : null;
      }
    }
  }

  private static void cleanupSource(
      ConektaClient conekta,
      String customerId,
      String sourceId)
  {
    try
    {
      conekta.deletePaymentSource(customerId, sourceId);
    }
    catch (ConektaApiException e)
    {
      LOGGER.log(Level.WARNING, "No se pudo limpiar una tarjeta creada en Conekta.", e);
    }
  }

  private static Map<String, Object> cardSummary(ConektaClient.PaymentSource source)
  {
    Map<String, Object> card = new LinkedHashMap<String, Object>();
    card.put("brand", source.brand);
    card.put("last4", source.last4);
    card.put("expMonth", parseNullableInt(source.expMonth));
    card.put("expYear", parseNullableInt(source.expYear));
    return card;
  }

  private static Map<String, Object> withWarning(
      String warning,
      Map<String, Object> card)
  {
    Map<String, Object> result = new LinkedHashMap<String, Object>();
    result.put("warning", warning);
    result.put("card", card);
    return result;
  }

  private static Integer nullableInt(ResultSet result, String column) throws SQLException
  {
    int value = result.getInt(column);
    return result.wasNull() ? null : value;
  }

  private static Integer parseNullableInt(String value)
  {
    if (value == null || value.trim().isEmpty())
      return null;
    try
    {
      return Integer.valueOf(value);
    }
    catch (NumberFormatException e)
    {
      return null;
    }
  }

  private static void setNullableInt(PreparedStatement statement, int index, String value)
      throws SQLException
  {
    Integer parsed = parseNullableInt(value);
    if (parsed == null)
      statement.setNull(index, java.sql.Types.INTEGER);
    else
      statement.setInt(index, parsed);
  }

  private static Response json(int status, Object body)
  {
    return Response.status(status)
        .type(MediaType.APPLICATION_JSON)
        .entity(JSON.toJson(body))
        .build();
  }

  private static Response error(int status, String message)
  {
    Map<String, Object> body = new LinkedHashMap<String, Object>();
    body.put("message", message);
    return json(status, body);
  }

  private static Map<String, Object> message(String message)
  {
    Map<String, Object> body = new LinkedHashMap<String, Object>();
    body.put("message", message);
    return body;
  }

  private static final class CardRequest
  {
    @SerializedName("token_id")
    String tokenId;

    @SerializedName("replace_card_id")
    Long replaceCardId;

    @SerializedName("card_id")
    Long cardId;
  }

  private static final class UserData
  {
    final int id;
    final String firstName;
    final String lastName;
    final String email;
    final String customerId;

    UserData(
        int id,
        String firstName,
        String lastName,
        String email,
        String customerId)
    {
      this.id = id;
      this.firstName = firstName;
      this.lastName = lastName;
      this.email = email;
      this.customerId = customerId;
    }
  }
}
