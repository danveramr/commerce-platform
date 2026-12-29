package service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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

@Path("checkout")
@Produces(MediaType.APPLICATION_JSON)
public class CheckoutService {
  private static final Logger LOGGER = Logger.getLogger(CheckoutService.class.getName());
  private static final Gson JSON = new Gson();
  private static final DataSource POOL = findDataSource();

  @Context
  private HttpServletRequest request;

  @POST
  @Path("pay")
  @Consumes(MediaType.APPLICATION_JSON)
  public Response pay(String body) {
    Integer userId = authenticatedUserId();
    if (userId == null)
      return unauthorized();

    PayRequest input;
    try {
      input = JSON.fromJson(body, PayRequest.class);
    } catch (JsonParseException e) {
      return error(400, "Los datos de pago no son válidos.");
    }

    if (input == null || input.cardId == null || input.cardId <= 0
        || input.idempotencyKey == null
        || !input.idempotencyKey.matches("[A-Za-z0-9-]{36}")) {
      return error(400, "Selecciona una tarjeta y vuelve a intentar.");
    }

    ConektaClient conekta;
    try {
      conekta = new ConektaClient();
    } catch (IllegalStateException e) {
      LOGGER.log(Level.SEVERE, "Falta configurar la llave privada de Conekta.", e);
      return error(503, "El servicio de pagos no está configurado.");
    }

    try (Connection connection = openConnection()) {
      ExistingOrder existing = findExistingOrder(connection, input.idempotencyKey);
      if (existing != null)
        return json(200, existingResponse(existing));

      PaymentData payment = findPaymentData(connection, userId, input.cardId);
      if (payment == null)
        return error(404, "La tarjeta seleccionada no existe.");

      List<CartItem> items = findCartItems(connection, userId);
      if (items.isEmpty())
        return error(400, "Tu carrito está vacío.");

      BigDecimal total = total(items);
      ConektaClient.OrderResult order;
      try {
        order = conekta.createOrder(
            payment.customerId,
            payment.sourceId,
            lineItems(items),
            input.idempotencyKey);
      } catch (ConektaApiException e) {
        String status = e.status == 402 ? "declined" : "error";
        String message = e.status == 402
            ? "El pago fue rechazado por Conekta."
            : "Conekta no pudo procesar el pago.";
        saveOrder(
            connection,
            userId,
            input.idempotencyKey,
            null,
            status,
            "error",
            total,
            message,
            items);
        return json(200, payResponse(status, null, total, message));
      }

      String status = normalizeStatus(order.status);
      String message = statusMessage(status);
      saveOrder(
          connection,
          userId,
          input.idempotencyKey,
          order.id,
          status,
          order.status,
          total,
          message,
          items);

      if ("paid".equals(status))
        clearCart(connection, userId);

      return json(200, payResponse(status, order.id, total, message));
    } catch (SQLException e) {
      LOGGER.log(Level.SEVERE, "No se pudo completar el pago del usuario.", e);
      return error(500, "No se pudo guardar el resultado del pago.");
    }
  }

  @GET
  @Path("orders")
  public Response orders() {
    Integer userId = authenticatedUserId();
    if (userId == null)
      return unauthorized();

    try (Connection connection = openConnection()) {
      List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
      try (PreparedStatement query = connection.prepareStatement(
          "SELECT id, conekta_order_id, estado, estado_conekta, monto_total, " +
              "currency, mensaje, fecha_creacion " +
              "FROM ordenes WHERE usuario_id = ? ORDER BY fecha_creacion DESC")) {
        query.setInt(1, userId);
        try (ResultSet rows = query.executeQuery()) {
          while (rows.next()) {
            long orderId = rows.getLong("id");
            Map<String, Object> order = new LinkedHashMap<String, Object>();
            order.put("id", orderId);
            order.put("conektaOrderId", rows.getString("conekta_order_id"));
            order.put("status", rows.getString("estado"));
            order.put("conektaStatus", rows.getString("estado_conekta"));
            order.put("total", rows.getBigDecimal("monto_total"));
            order.put("currency", rows.getString("currency"));
            order.put("message", rows.getString("mensaje"));
            order.put("createdAt", rows.getTimestamp("fecha_creacion"));
            order.put("items", findOrderItems(connection, orderId));
            result.add(order);
          }
        }
      }
      return json(200, result);
    } catch (SQLException e) {
      LOGGER.log(Level.SEVERE, "No se pudo consultar el reporte de órdenes.", e);
      return error(500, "No se pudo consultar el reporte de órdenes.");
    }
  }

  private static List<Map<String, Object>> findOrderItems(
      Connection connection,
      long orderId)
      throws SQLException {
    List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
    try (PreparedStatement query = connection.prepareStatement(
        "SELECT nombre_snapshot, descripcion_snapshot, imagen_snapshot, " +
            "precio_pagado, cantidad, subtotal " +
            "FROM orden_items WHERE orden_id = ? ORDER BY id")) {
      query.setLong(1, orderId);
      try (ResultSet rows = query.executeQuery()) {
        while (rows.next()) {
          Map<String, Object> item = new LinkedHashMap<String, Object>();
          item.put("name", rows.getString("nombre_snapshot"));
          item.put("description", rows.getString("descripcion_snapshot"));
          byte[] image = rows.getBytes("imagen_snapshot");
          item.put("image", image == null
              ? null
              : Base64.getEncoder().encodeToString(image));
          item.put("paidPrice", rows.getBigDecimal("precio_pagado"));
          item.put("quantity", rows.getInt("cantidad"));
          item.put("subtotal", rows.getBigDecimal("subtotal"));
          items.add(item);
        }
      }
    }
    return items;
  }

  private static ExistingOrder findExistingOrder(
      Connection connection,
      String checkoutKey)
      throws SQLException {
    try (PreparedStatement query = connection.prepareStatement(
        "SELECT conekta_order_id, estado, monto_total, mensaje " +
            "FROM ordenes WHERE checkout_key = ?")) {
      query.setString(1, checkoutKey);
      try (ResultSet result = query.executeQuery()) {
        if (!result.next())
          return null;
        return new ExistingOrder(
            result.getString("conekta_order_id"),
            result.getString("estado"),
            result.getBigDecimal("monto_total"),
            result.getString("mensaje"));
      }
    }
  }

  private static PaymentData findPaymentData(
      Connection connection,
      int userId,
      long cardId)
      throws SQLException {
    try (PreparedStatement query = connection.prepareStatement(
        "SELECT u.conekta_customer_id, t.conekta_payment_source_id " +
            "FROM usuarios u JOIN tarjetas_conekta t ON t.usuario_id = u.id " +
            "WHERE u.id = ? AND t.id = ?")) {
      query.setInt(1, userId);
      query.setLong(2, cardId);
      try (ResultSet result = query.executeQuery()) {
        if (!result.next())
          return null;
        return new PaymentData(
            result.getString("conekta_customer_id"),
            result.getString("conekta_payment_source_id"));
      }
    }
  }

  private static List<CartItem> findCartItems(
      Connection connection,
      int userId)
      throws SQLException {
    List<CartItem> items = new ArrayList<CartItem>();
    try (PreparedStatement query = connection.prepareStatement(
        "SELECT a.id_articulo, a.nombre, a.descripcion, a.precio, " +
            "b.foto, c.cantidad " +
            "FROM carritos r JOIN carrito_compra c ON c.id_carrito = r.id_carrito " +
            "JOIN articulos a ON a.id_articulo = c.id_articulo " +
            "LEFT JOIN fotos_articulos b ON b.id_articulo = a.id_articulo " +
            "WHERE r.usuario_id = ?")) {
      query.setInt(1, userId);
      try (ResultSet result = query.executeQuery()) {
        while (result.next()) {
          items.add(new CartItem(
              result.getInt("id_articulo"),
              result.getString("nombre"),
              result.getString("descripcion"),
              result.getBigDecimal("precio"),
              result.getBytes("foto"),
              result.getInt("cantidad")));
        }
      }
    }
    return items;
  }

  private static void saveOrder(
      Connection connection,
      int userId,
      String checkoutKey,
      String conektaOrderId,
      String status,
      String conektaStatus,
      BigDecimal total,
      String message,
      List<CartItem> items)
      throws SQLException {
    connection.setAutoCommit(false);
    try {
      long orderId;
      try (PreparedStatement insert = connection.prepareStatement(
          "INSERT INTO ordenes " +
              "(usuario_id, checkout_key, conekta_order_id, estado, " +
              "estado_conekta, monto_total, currency, mensaje) " +
              "VALUES (?, ?, ?, ?, ?, ?, 'MXN', ?)",
          Statement.RETURN_GENERATED_KEYS)) {
        insert.setInt(1, userId);
        insert.setString(2, checkoutKey);
        insert.setString(3, conektaOrderId);
        insert.setString(4, status);
        insert.setString(5, conektaStatus);
        insert.setBigDecimal(6, total);
        insert.setString(7, message);
        insert.executeUpdate();
        try (ResultSet keys = insert.getGeneratedKeys()) {
          if (!keys.next())
            throw new SQLException("No se obtuvo el identificador de la orden.");
          orderId = keys.getLong(1);
        }
      }

      try (PreparedStatement insertItem = connection.prepareStatement(
          "INSERT INTO orden_items " +
              "(orden_id, articulo_id, nombre_snapshot, descripcion_snapshot, " +
              "imagen_snapshot, precio_pagado, cantidad, subtotal) " +
              "VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
        for (CartItem item : items) {
          insertItem.setLong(1, orderId);
          insertItem.setInt(2, item.id);
          insertItem.setString(3, item.name);
          insertItem.setString(4, item.description);
          if (item.image == null)
            insertItem.setNull(5, java.sql.Types.LONGVARBINARY);
          else
            insertItem.setBytes(5, item.image);
          insertItem.setBigDecimal(6, item.price);
          insertItem.setInt(7, item.quantity);
          insertItem.setBigDecimal(8, item.price.multiply(
              BigDecimal.valueOf(item.quantity)));
          insertItem.addBatch();
        }
        insertItem.executeBatch();
      }
      connection.commit();
    } catch (SQLException e) {
      connection.rollback();
      throw e;
    } finally {
      connection.setAutoCommit(true);
    }
  }

  private static void clearCart(Connection connection, int userId)
      throws SQLException {
    try (PreparedStatement query = connection.prepareStatement(
        "SELECT id_carrito FROM carritos WHERE usuario_id = ?")) {
      query.setInt(1, userId);
      try (ResultSet result = query.executeQuery()) {
        if (!result.next())
          return;
        int cartId = result.getInt(1);
        try (PreparedStatement delete = connection.prepareStatement(
            "DELETE FROM carrito_compra WHERE id_carrito = ?")) {
          delete.setInt(1, cartId);
          delete.executeUpdate();
        }
      }
    }
  }

  private static java.util.List<ConektaClient.LineItem> lineItems(
      List<CartItem> items) {
    List<ConektaClient.LineItem> result =
        new ArrayList<ConektaClient.LineItem>();
    for (CartItem item : items) {
      long cents = item.price.multiply(BigDecimal.valueOf(100))
          .setScale(0, RoundingMode.HALF_UP)
          .longValue();
      result.add(new ConektaClient.LineItem(item.name, cents, item.quantity));
    }
    return result;
  }

  private static BigDecimal total(List<CartItem> items) {
    BigDecimal total = BigDecimal.ZERO;
    for (CartItem item : items)
      total = total.add(item.price.multiply(BigDecimal.valueOf(item.quantity)));
    return total.setScale(2, RoundingMode.HALF_UP);
  }

  private static String normalizeStatus(String status) {
    if ("paid".equalsIgnoreCase(status))
      return "paid";
    if ("declined".equalsIgnoreCase(status))
      return "declined";
    if ("pending_payment".equalsIgnoreCase(status)
        || "pending".equalsIgnoreCase(status))
      return "pending";
    return "pending";
  }

  private static String statusMessage(String status) {
    if ("paid".equals(status))
      return "Compra realizada con éxito.";
    if ("declined".equals(status))
      return "El pago fue rechazado. Revisa la tarjeta o los fondos.";
    if ("pending".equals(status))
      return "El pago quedó pendiente.";
    return "No se pudo procesar el pago.";
  }

  private static Map<String, Object> payResponse(
      String status,
      String orderId,
      BigDecimal total,
      String message) {
    Map<String, Object> response = new LinkedHashMap<String, Object>();
    response.put("status", status);
    response.put("orderId", orderId);
    response.put("total", total);
    response.put("message", message);
    return response;
  }

  private static Map<String, Object> existingResponse(ExistingOrder existing) {
    return payResponse(
        existing.status,
        existing.conektaOrderId,
        existing.total,
        existing.message);
  }

  private static DataSource findDataSource() {
    try {
      return (DataSource) new InitialContext().lookup(
          "java:comp/env/jdbc/datasource_Servicio");
    } catch (Exception e) {
      throw new IllegalStateException("No se pudo cargar el datasource.", e);
    }
  }

  private Connection openConnection() throws SQLException {
    return POOL.getConnection();
  }

  private Integer authenticatedUserId() {
    return AuthSession.userId(request);
  }

  private Response unauthorized() {
    return error(401, "Debes iniciar sesión para realizar el pago.");
  }

  private static Response json(int status, Object body) {
    return Response.status(status)
        .type(MediaType.APPLICATION_JSON)
        .entity(JSON.toJson(body))
        .build();
  }

  private static Response error(int status, String message) {
    Map<String, Object> body = new LinkedHashMap<String, Object>();
    body.put("message", message);
    return json(status, body);
  }

  private static final class PayRequest {
    @SerializedName("card_id")
    Long cardId;

    @SerializedName("idempotency_key")
    String idempotencyKey;
  }

  private static final class PaymentData {
    final String customerId;
    final String sourceId;

    PaymentData(String customerId, String sourceId) {
      this.customerId = customerId;
      this.sourceId = sourceId;
    }
  }

  private static final class CartItem {
    final int id;
    final String name;
    final String description;
    final BigDecimal price;
    final byte[] image;
    final int quantity;

    CartItem(
        int id,
        String name,
        String description,
        BigDecimal price,
        byte[] image,
        int quantity) {
      this.id = id;
      this.name = name;
      this.description = description;
      this.price = price;
      this.image = image;
      this.quantity = quantity;
    }
  }

  private static final class ExistingOrder {
    final String conektaOrderId;
    final String status;
    final BigDecimal total;
    final String message;

    ExistingOrder(
        String conektaOrderId,
        String status,
        BigDecimal total,
        String message) {
      this.conektaOrderId = conektaOrderId;
      this.status = status;
      this.total = total;
      this.message = message;
    }
  }
}
