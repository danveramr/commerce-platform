package servicio_ShoppingCart;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

final class ConektaClient
{
  private static final String API_URL = "https://api.conekta.io";
  private static final String MEDIA_TYPE = "application/vnd.conekta-v2.3.0+json";
  private final String privateKey;

  ConektaClient()
  {
    privateKey = requiredSetting("CONEKTA_PRIVATE_KEY");
  }

  static String publicKey()
  {
    return requiredSetting("CONEKTA_PUBLIC_KEY");
  }

  String createCustomer(String name, String email) throws ConektaApiException
  {
    JsonObject body = new JsonObject();
    body.addProperty("name", name);
    body.addProperty("email", email);

    JsonObject response = request("POST", "/customers", body);
    if (!response.has("id") || response.get("id").isJsonNull())
      throw new ConektaApiException(502, "Conekta no devolvió el identificador del cliente.");

    return response.get("id").getAsString();
  }

  PaymentSource createPaymentSource(String customerId, String tokenId)
      throws ConektaApiException
  {
    JsonObject body = new JsonObject();
    body.addProperty("type", "card");
    body.addProperty("token_id", tokenId);

    JsonObject response = request(
        "POST",
        "/customers/" + encode(customerId) + "/payment_sources",
        body);

    String id = stringValue(response, "id");
    String last4 = stringValue(response, "last4");
    String brand = stringValue(response, "brand");
    String expMonth = optionalString(response, "exp_month");
    String expYear = optionalString(response, "exp_year");

    return new PaymentSource(id, last4, brand, expMonth, expYear);
  }

  void deletePaymentSource(String customerId, String paymentSourceId)
      throws ConektaApiException
  {
    request(
        "DELETE",
        "/customers/" + encode(customerId) + "/payment_sources/" + encode(paymentSourceId),
        null);
  }

  private JsonObject request(String method, String path, JsonObject body)
      throws ConektaApiException
  {
    HttpURLConnection connection = null;
    try
    {
      connection = (HttpURLConnection) new URL(API_URL + path).openConnection();
      connection.setConnectTimeout(10000);
      connection.setReadTimeout(15000);
      connection.setRequestMethod(method);
      connection.setRequestProperty("Authorization", "Bearer " + privateKey);
      connection.setRequestProperty("Accept", MEDIA_TYPE);
      connection.setRequestProperty("Accept-Language", "es");

      if (body != null)
      {
        byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type", "application/json");
        connection.setFixedLengthStreamingMode(payload.length);
        try (OutputStream output = connection.getOutputStream())
        {
          output.write(payload);
        }
      }

      int status = connection.getResponseCode();
      InputStream stream = status >= 200 && status < 300
          ? connection.getInputStream()
          : connection.getErrorStream();
      String responseBody = read(stream);

      if (status < 200 || status >= 300)
        throw new ConektaApiException(status, errorMessage(responseBody));

      if (responseBody.trim().isEmpty())
        return new JsonObject();

      return JsonParser.parseString(responseBody).getAsJsonObject();
    }
    catch (ConektaApiException e)
    {
      throw e;
    }
    catch (IOException | JsonParseException | IllegalStateException e)
    {
      throw new ConektaApiException(502, "No fue posible conectar con Conekta.");
    }
    finally
    {
      if (connection != null)
        connection.disconnect();
    }
  }

  private static String read(InputStream stream) throws IOException
  {
    if (stream == null)
      return "";

    byte[] buffer = new byte[4096];
    int read;
    StringBuilder result = new StringBuilder();
    try (InputStream input = stream)
    {
      while ((read = input.read(buffer)) != -1)
        result.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
    }
    return result.toString();
  }

  private static String errorMessage(String responseBody)
  {
    try
    {
      JsonObject response = JsonParser.parseString(responseBody).getAsJsonObject();
      if (response.has("details") && response.get("details").isJsonArray()
          && response.getAsJsonArray("details").size() > 0)
      {
        JsonObject detail = response.getAsJsonArray("details").get(0).getAsJsonObject();
        if (detail.has("message") && !detail.get("message").isJsonNull())
          return detail.get("message").getAsString();
      }
    }
    catch (JsonParseException | IllegalStateException ignored)
    {
    }
    return "Conekta rechazó la solicitud.";
  }

  private static String stringValue(JsonObject response, String field)
      throws ConektaApiException
  {
    if (!response.has(field) || response.get(field).isJsonNull())
      throw new ConektaApiException(502, "Conekta no devolvió datos completos de la tarjeta.");
    return response.get(field).getAsString();
  }

  private static String optionalString(JsonObject response, String field)
  {
    if (!response.has(field) || response.get(field).isJsonNull())
      return null;
    return response.get(field).getAsString();
  }

  private static String encode(String value)
  {
    try
    {
      return URLEncoder.encode(value, "UTF-8");
    }
    catch (java.io.UnsupportedEncodingException e)
    {
      throw new IllegalStateException("No se pudo codificar el identificador.", e);
    }
  }

  private static String requiredSetting(String name)
  {
    String value = System.getenv(name);
    if (value == null || value.trim().isEmpty())
      throw new IllegalStateException("Falta configurar " + name + ".");
    return value.trim();
  }

  static final class PaymentSource
  {
    final String id;
    final String last4;
    final String brand;
    final String expMonth;
    final String expYear;

    PaymentSource(String id, String last4, String brand, String expMonth, String expYear)
    {
      this.id = id;
      this.last4 = last4;
      this.brand = brand;
      this.expMonth = expMonth;
      this.expYear = expYear;
    }
  }
}

final class ConektaApiException extends Exception
{
  final int status;

  ConektaApiException(int status, String message)
  {
    super(message);
    this.status = status;
  }
}
