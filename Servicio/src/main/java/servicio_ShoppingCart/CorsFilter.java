package servicio_ShoppingCart;

import java.io.IOException;
import java.net.URI;

import javax.ws.rs.container.ContainerRequestContext;
import javax.ws.rs.container.ContainerRequestFilter;
import javax.ws.rs.container.ContainerResponseContext;
import javax.ws.rs.container.ContainerResponseFilter;
import javax.ws.rs.core.Response;
import javax.ws.rs.ext.Provider;
import javax.ws.rs.container.PreMatching;

@Provider
@PreMatching
public class CorsFilter implements ContainerRequestFilter, ContainerResponseFilter
{
  @Override
  public void filter(ContainerRequestContext request) throws IOException
  {
    String origin = request.getHeaderString("Origin");
    if (origin != null && !isAllowedOrigin(origin, request.getUriInfo().getBaseUri()))
    {
      request.abortWith(Response.status(Response.Status.FORBIDDEN).build());
      return;
    }

    if ("OPTIONS".equalsIgnoreCase(request.getMethod()))
      request.abortWith(Response.ok().build());
  }

  @Override
  public void filter(ContainerRequestContext request, ContainerResponseContext response) throws IOException
  {
    String origin = request.getHeaderString("Origin");
    if (origin != null && isAllowedOrigin(origin, request.getUriInfo().getBaseUri()))
    {
      response.getHeaders().putSingle("Access-Control-Allow-Origin", origin);
      response.getHeaders().putSingle("Vary", "Origin");
      response.getHeaders().putSingle("Access-Control-Allow-Credentials", "true");
    }
    response.getHeaders().putSingle("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
    response.getHeaders().putSingle("Access-Control-Allow-Headers", "Content-Type");
    response.getHeaders().putSingle("Access-Control-Max-Age", "600");
  }

  private boolean isAllowedOrigin(String origin, URI baseUri)
  {
    String applicationOrigin = baseUri.getScheme() + "://" + baseUri.getRawAuthority();
    if (applicationOrigin.equals(origin))
      return true;

    String configuredOrigins = System.getenv("AUTH_ALLOWED_ORIGINS");
    if (configuredOrigins == null || configuredOrigins.trim().isEmpty())
      return isLocalDevelopmentOrigin(origin);

    for (String allowedOrigin : configuredOrigins.split(","))
      if (origin.equals(allowedOrigin.trim()))
        return true;

    return false;
  }

  private boolean isLocalDevelopmentOrigin(String origin)
  {
    try
    {
      URI uri = URI.create(origin);
      String host = uri.getHost();
      return "http".equalsIgnoreCase(uri.getScheme()) &&
          host != null &&
          (uri.getRawPath() == null || uri.getRawPath().isEmpty()) &&
          uri.getRawQuery() == null &&
          uri.getRawFragment() == null &&
          (host.equalsIgnoreCase("localhost") ||
              host.equals("127.0.0.1") ||
              host.equals("[::1]") ||
              host.equals("::1"));
    }
    catch (IllegalArgumentException e)
    {
      return false;
    }
  }
}
