package servicio_ShoppingCart;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

final class AuthSession
{
  private static final String USER_ID_ATTRIBUTE = "authenticatedUserId";
  private static final int TIMEOUT_SECONDS = 30 * 60;

  private AuthSession()
  {
  }

  static void start(HttpServletRequest request, int userId)
  {
    HttpSession previousSession = request.getSession(false);
    if (previousSession != null)
      previousSession.invalidate();

    HttpSession session = request.getSession(true);
    session.setMaxInactiveInterval(TIMEOUT_SECONDS);
    session.setAttribute(USER_ID_ATTRIBUTE, userId);
  }

  static Integer userId(HttpServletRequest request)
  {
    HttpSession session = request.getSession(false);
    if (session == null)
      return null;

    Object userId = session.getAttribute(USER_ID_ATTRIBUTE);
    return userId instanceof Integer ? (Integer) userId : null;
  }
}
