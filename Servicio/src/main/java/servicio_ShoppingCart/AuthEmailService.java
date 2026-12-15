package servicio_ShoppingCart;

import com.resend.Resend;
import com.resend.core.exception.ResendException;
import com.resend.services.emails.model.CreateEmailOptions;

final class AuthEmailService {
  private static Resend resendClient;

  private AuthEmailService() {
  }

  static void ensureConfigured() {
    requiredSetting("RESEND_API_KEY");
    requiredSetting("RESEND_FROM");
  }

  static void sendVerification(String email, String name, String code)
      throws ResendException {
    send(email, "Verifica tu correo", "Hola " + name + ",\n\n" +
        "Tu código de verificación es: " + code +
        "\n\nEl código vence en 10 minutos. Si no solicitaste esta cuenta, ignora este mensaje.");
  }

  static void sendRecovery(String email, String code) throws ResendException {
    send(email, "Recuperación de contraseña", "Tu código para cambiar la contraseña es: " +
        code + "\n\nEl código vence en 15 minutos. Si no solicitaste este cambio, ignora este mensaje.");
  }

  private static void send(String recipient, String subject, String body)
      throws ResendException {
    ensureConfigured();

    CreateEmailOptions email = CreateEmailOptions.builder()
        .from(requiredSetting("RESEND_FROM"))
        .to(recipient)
        .subject(subject)
        .text(body)
        .build();

    resendClient().emails().send(email);
  }

  private static synchronized Resend resendClient() {
    if (resendClient == null)
      resendClient = new Resend(requiredSetting("RESEND_API_KEY"));
    return resendClient;
  }

  private static String requiredSetting(String name) {
    String value = System.getenv(name);
    if (value == null || value.trim().isEmpty())
      throw new IllegalStateException(name + " no está configurada.");
    return value.trim();
  }
}
