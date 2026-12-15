/*
  Servicio.java
  Servicio web tipo REST
  Recibe parámetros utilizando JSON
  Carlos Pineda Guerrero, septiembre 2024
*/

package servicio_ShoppingCart;

import javax.ws.rs.GET;
import javax.ws.rs.POST;
import javax.ws.rs.Path;
import javax.ws.rs.Consumes;
import javax.ws.rs.Produces;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.QueryParam;
import javax.ws.rs.FormParam;
import javax.ws.rs.core.Response;

import java.util.List;
import java.util.ArrayList;

import java.sql.*;
import javax.sql.DataSource;
import javax.naming.Context;
import javax.naming.InitialContext;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.logging.Level;
import java.util.logging.Logger;
import com.google.gson.*;

// la URL del servicio web es http://localhost:8080/Servicio/rest/ws
// donde:
//	"Servicio" es el dominio del servicio web (es decir, el nombre de archivo Servicio.war)
//	"rest" se define en la etiqueta <url-pattern> de <servlet-mapping> en el archivo WEB-INF\web.xml
//	"ws" se define en la siguiente anotación @Path de la clase Servicio

@Path("ws")
public class Servicio
{
  private static final Logger LOGGER = Logger.getLogger(Servicio.class.getName());

  @javax.ws.rs.core.Context
  private HttpServletRequest request;

  static DataSource pool = null;
  static
  {		
    try
    {
      Context ctx = new InitialContext();
      pool = (DataSource)ctx.lookup("java:comp/env/jdbc/datasource_Servicio");
    }
    catch(Exception e)
    {
      e.printStackTrace();
    }
  }

  static Gson j = new GsonBuilder().registerTypeAdapter(byte[].class,new AdaptadorGsonBase64()).setDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS").create();

  @POST
  @Path("alta_articulo")
  @Consumes(MediaType.APPLICATION_JSON)
  @Produces(MediaType.APPLICATION_JSON)
  public Response alta(String json) throws Exception
  {
    if (authenticatedUserId() == null)
      return unauthorized();

    ParamAltaUsuario p = (ParamAltaUsuario) j.fromJson(json,ParamAltaUsuario.class);
    Usuario usuario = p.usuario;

    Connection conexion = pool.getConnection();

    if (usuario.nombre == null || usuario.nombre.equals(""))
      return Response.status(400).entity(j.toJson(new Error("Se debe ingresar el nombre"))).build();

    if (usuario.descripcion == null || usuario.descripcion.equals(""))
      return Response.status(400).entity(j.toJson(new Error("Se debe ingresar una descripción"))).build();

    if (usuario.precio == null || usuario.precio.equals(""))
      return Response.status(400).entity(j.toJson(new Error("Se debe ingresar el precio"))).build();

    if (usuario.cantidad == null || usuario.cantidad.equals(""))
      return Response.status(400).entity(j.toJson(new Error("Se debe ingresar la cantidad de articulos en existencia"))).build();

    try
    {
      conexion.setAutoCommit(false);

      PreparedStatement stmt_1 = conexion.prepareStatement("INSERT INTO articulos(id_articulo,nombre,descripcion,precio,cantidad) VALUES (0,?,?,?,?)");
 
      try
      {
        stmt_1.setString(1,usuario.nombre);
        stmt_1.setString(2,usuario.descripcion);
        stmt_1.setBigDecimal(3,usuario.precio);
        stmt_1.setInt(4,usuario.cantidad);


        /*if (usuario.apellido_materno != null)
          stmt_1.setString(4,usuario.apellido_materno);
        else
          stmt_1.setNull(4,Types.VARCHAR);

        stmt_1.setTimestamp(5,usuario.fecha_nacimiento);

        if (usuario.telefono != null)
          stmt_1.setLong(6,usuario.telefono);
        else
          stmt_1.setNull(6,Types.BIGINT);

        if (usuario.genero != null)
          stmt_1.setString(7,usuario.genero);
        else
          stmt_1.setNull(7,Types.CHAR);*/

        stmt_1.executeUpdate();
      }
      finally
      {
        stmt_1.close();
      }

      if (usuario.foto != null)
      {
        PreparedStatement stmt_2 = conexion.prepareStatement("INSERT INTO fotos_articulos(id_foto,foto,id_articulo) VALUES (0,?,LAST_INSERT_ID())");
        try
        {
          stmt_2.setBytes(1,usuario.foto);
          //stmt_2.setString(2,usuario.email);
          stmt_2.executeUpdate();
        }
        finally
        {
          stmt_2.close();
        }
      }
      conexion.commit();
    }
    catch (Exception e)
    {
      conexion.rollback();
      return Response.status(400).entity(j.toJson(new Error(e.getMessage()))).build();
    }
    finally
    {
      conexion.setAutoCommit(true);
      conexion.close();
    }
    return Response.ok().build();
  }


  @POST
  @Path("consulta_articulo")
  @Consumes(MediaType.APPLICATION_JSON)
  @Produces(MediaType.APPLICATION_JSON)
  public Response consulta(String json) throws Exception
  {
      ParamConsultaUsuario p = (ParamConsultaUsuario) j.fromJson(json, ParamConsultaUsuario.class);
      String email = p.email;

      Connection conexion = pool.getConnection();

      try {
          PreparedStatement stmt_1 = conexion.prepareStatement(
              "SELECT a.id_articulo, a.nombre, a.descripcion, a.precio, b.foto " +
              "FROM articulos a LEFT OUTER JOIN fotos_articulos b ON a.id_articulo = b.id_articulo " +
              "WHERE a.nombre LIKE ? OR a.descripcion LIKE ?");
          
          stmt_1.setString(1, "%" + email + "%"); // Establece el valor para el primer parámetro
          stmt_1.setString(2, "%" + email + "%"); // Establece el valor para el segundo parámetro

          ResultSet rs = stmt_1.executeQuery();
          try {
              List<Usuario> usuarios = new ArrayList<>();  // Lista para almacenar los resultados

              while (rs.next()) {  // Recorre todas las filas
                  Usuario r = new Usuario();
                  r.id = rs.getInt(1);
                  r.nombre = rs.getString(2);
                  r.descripcion = rs.getString(3);
                  r.precio = rs.getBigDecimal(4);
                  r.foto = rs.getBytes(5);
                  usuarios.add(r);  // Agrega el objeto Usuario a la lista
              } 

              if (usuarios.isEmpty()) {
                  return Response.status(400).entity(j.toJson(new Error("No se encontraron resultados"))).build();
              }
              
              return Response.ok().entity(j.toJson(usuarios)).build();  // Devuelve la lista de resultados

          } finally {
              rs.close();
          }
      } catch (Exception e) {
          return Response.status(400).entity(j.toJson(new Error(e.getMessage()))).build();
      } finally {
          conexion.close();
      }
  }

  @POST
  @Path("consulta_cantidad")
  @Consumes(MediaType.APPLICATION_JSON)
  @Produces(MediaType.APPLICATION_JSON)
  public Response comprar(String json) throws Exception
  {
    Integer userId = authenticatedUserId();
    if (userId == null)
      return unauthorized();

    ParamAltaUsuario p = (ParamAltaUsuario) j.fromJson(json,ParamAltaUsuario.class);
    if (p == null || p.usuario == null)
      return Response.status(400).entity(j.toJson(new Error("Los datos del artículo no son válidos"))).build();

    Usuario usuario = p.usuario;

    if (usuario.cantidad == null || usuario.cantidad <= 0)
      return Response.status(400).entity(j.toJson(new Error("La cantidad debe ser mayor que cero"))).build();

    try (Connection conexion = pool.getConnection())
    {
      conexion.setAutoCommit(false);
      try
      {
        try (PreparedStatement consulta = conexion.prepareStatement(
            "SELECT cantidad FROM articulos WHERE id_articulo = ? FOR UPDATE"))
        {
          consulta.setInt(1, usuario.id);
          try (ResultSet resultado = consulta.executeQuery())
          {
            if (!resultado.next())
            {
              conexion.rollback();
              return Response.status(400).entity(j.toJson(new Error("Artículo no encontrado"))).build();
            }

            if (usuario.cantidad > resultado.getInt(1))
            {
              conexion.rollback();
              return Response.status(400).entity(j.toJson(new Error("No hay suficientes artículos"))).build();
            }
          }
        }

        int cartId = getOrCreateCartId(conexion, userId);
        try (PreparedStatement actualizaCarrito = conexion.prepareStatement(
                 "INSERT INTO carrito_compra(id_carrito,id_articulo,cantidad) VALUES (?,?,?) " +
                 "ON DUPLICATE KEY UPDATE cantidad = cantidad + VALUES(cantidad)");
             PreparedStatement actualizaInventario = conexion.prepareStatement(
                 "UPDATE articulos SET cantidad = cantidad - ? WHERE id_articulo = ?"))
        {
          actualizaCarrito.setInt(1, cartId);
          actualizaCarrito.setInt(2, usuario.id);
          actualizaCarrito.setInt(3, usuario.cantidad);
          actualizaCarrito.executeUpdate();

          actualizaInventario.setInt(1, usuario.cantidad);
          actualizaInventario.setInt(2, usuario.id);
          actualizaInventario.executeUpdate();
        }

        conexion.commit();
        return Response.ok().build();
      }
      catch (SQLException e)
      {
        conexion.rollback();
        LOGGER.log(Level.SEVERE, "No se pudo agregar el artículo al carrito del usuario.", e);
        return Response.status(500).entity(j.toJson(new Error("No se pudo agregar el artículo al carrito"))).build();
      }
      finally
      {
        conexion.setAutoCommit(true);
      }
    }
  }

  @POST
  @Path("carrito")
  @Consumes(MediaType.APPLICATION_JSON)
  @Produces(MediaType.APPLICATION_JSON)
  public Response CarritoCompra(String json) throws Exception
  {
    Integer userId = authenticatedUserId();
    if (userId == null)
      return unauthorized();

    try (Connection conexion = pool.getConnection())
    {
      Integer cartId = findCartId(conexion, userId);
      if (cartId == null)
        return Response.ok("[]", MediaType.APPLICATION_JSON).build();

      try (PreparedStatement query = conexion.prepareStatement(
          "SELECT a.id_articulo, a.nombre, a.precio, b.foto, c.cantidad " +
          "FROM carrito_compra c " +
          "JOIN articulos a ON c.id_articulo = a.id_articulo " +
          "LEFT JOIN fotos_articulos b ON a.id_articulo = b.id_articulo " +
          "WHERE c.id_carrito = ?"))
      {
        query.setInt(1, cartId);
        try (ResultSet resultado = query.executeQuery())
        {
          List<Usuario> articulos = new ArrayList<Usuario>();
          while (resultado.next())
          {
            Usuario articulo = new Usuario();
            articulo.id = resultado.getInt(1);
            articulo.nombre = resultado.getString(2);
            articulo.precio = resultado.getBigDecimal(3);
            articulo.foto = resultado.getBytes(4);
            articulo.cantidad = resultado.getInt(5);
            articulos.add(articulo);
          }
          return Response.ok(j.toJson(articulos), MediaType.APPLICATION_JSON).build();
        }
      }
    }
    catch (SQLException e)
    {
      LOGGER.log(Level.SEVERE, "No se pudo consultar el carrito del usuario.", e);
      return Response.status(500)
          .entity(j.toJson(new Error("No se pudo consultar el carrito")))
          .build();
    }
  }

  @POST
  @Path("eliminar")
  @Consumes(MediaType.APPLICATION_JSON)
  @Produces(MediaType.APPLICATION_JSON)
  public Response eliminar(String json) throws Exception
  {
    Integer userId = authenticatedUserId();
    if (userId == null)
      return unauthorized();

    ParamAltaUsuario p = (ParamAltaUsuario) j.fromJson(json, ParamAltaUsuario.class);
    if (p == null || p.usuario == null)
      return Response.status(400).entity(j.toJson(new Error("Los datos del artículo no son válidos"))).build();

    try (Connection conexion = pool.getConnection())
    {
      conexion.setAutoCommit(false);
      try
      {
        Integer cartId = findCartId(conexion, userId);
        if (cartId == null)
        {
          conexion.rollback();
          return Response.status(404)
              .entity(j.toJson(new Error("El artículo no está en tu carrito")))
              .build();
        }

        int cantidad;
        try (PreparedStatement query = conexion.prepareStatement(
            "SELECT cantidad FROM carrito_compra WHERE id_carrito = ? AND id_articulo = ? FOR UPDATE"))
        {
          query.setInt(1, cartId);
          query.setInt(2, p.usuario.id);
          try (ResultSet resultado = query.executeQuery())
          {
            if (!resultado.next())
            {
              conexion.rollback();
              return Response.status(404)
                  .entity(j.toJson(new Error("El artículo no está en tu carrito")))
                  .build();
            }
            cantidad = resultado.getInt(1);
          }
        }

        try (PreparedStatement updateStock = conexion.prepareStatement(
                 "UPDATE articulos SET cantidad = cantidad + ? WHERE id_articulo = ?");
             PreparedStatement deleteItem = conexion.prepareStatement(
                 "DELETE FROM carrito_compra WHERE id_carrito = ? AND id_articulo = ?"))
        {
          updateStock.setInt(1, cantidad);
          updateStock.setInt(2, p.usuario.id);
          updateStock.executeUpdate();
          deleteItem.setInt(1, cartId);
          deleteItem.setInt(2, p.usuario.id);
          deleteItem.executeUpdate();
        }

        conexion.commit();
        return Response.ok().build();
      }
      catch (SQLException e)
      {
        conexion.rollback();
        LOGGER.log(Level.SEVERE, "No se pudo eliminar un artículo del carrito del usuario.", e);
        return Response.status(500)
            .entity(j.toJson(new Error("No se pudo eliminar el artículo del carrito")))
            .build();
      }
      finally
      {
        conexion.setAutoCommit(true);
      }
    }
  }

  @POST
  @Path("eliminarCarrito")
  @Consumes(MediaType.APPLICATION_JSON)
  @Produces(MediaType.APPLICATION_JSON)
  public Response eliminarCarrito(String json) throws Exception
  {
    Integer userId = authenticatedUserId();
    if (userId == null)
      return unauthorized();

    try (Connection conexion = pool.getConnection())
    {
      conexion.setAutoCommit(false);
      try
      {
        Integer cartId = findCartId(conexion, userId);
        if (cartId == null)
        {
          conexion.commit();
          return Response.ok().build();
        }

        List<int[]> items = new ArrayList<int[]>();
        try (PreparedStatement query = conexion.prepareStatement(
            "SELECT id_articulo, cantidad FROM carrito_compra WHERE id_carrito = ? FOR UPDATE"))
        {
          query.setInt(1, cartId);
          try (ResultSet resultado = query.executeQuery())
          {
            while (resultado.next())
              items.add(new int[] { resultado.getInt(1), resultado.getInt(2) });
          }
        }

        try (PreparedStatement updateStock = conexion.prepareStatement(
            "UPDATE articulos SET cantidad = cantidad + ? WHERE id_articulo = ?");
             PreparedStatement deleteCart = conexion.prepareStatement(
            "DELETE FROM carrito_compra WHERE id_carrito = ?"))
        {
          for (int[] item : items)
          {
            updateStock.setInt(1, item[1]);
            updateStock.setInt(2, item[0]);
            updateStock.addBatch();
          }
          updateStock.executeBatch();
          deleteCart.setInt(1, cartId);
          deleteCart.executeUpdate();
        }

        conexion.commit();
        return Response.ok().build();
      }
      catch (SQLException e)
      {
        conexion.rollback();
        LOGGER.log(Level.SEVERE, "No se pudo vaciar el carrito del usuario.", e);
        return Response.status(500)
            .entity(j.toJson(new Error("No se pudo vaciar el carrito")))
            .build();
      }
      finally
      {
        conexion.setAutoCommit(true);
      }
    }
  }

  private Integer authenticatedUserId()
  {
    return AuthSession.userId(request);
  }

  private Response unauthorized()
  {
    return Response.status(Response.Status.UNAUTHORIZED)
        .type(MediaType.APPLICATION_JSON)
        .entity(j.toJson(new Error("Debes iniciar sesión para realizar esta acción.")))
        .build();
  }

  private Integer findCartId(Connection connection, int userId) throws SQLException
  {
    try (PreparedStatement query = connection.prepareStatement(
        "SELECT id_carrito FROM carritos WHERE usuario_id = ?"))
    {
      query.setInt(1, userId);
      try (ResultSet result = query.executeQuery())
      {
        return result.next() ? result.getInt(1) : null;
      }
    }
  }

  private int getOrCreateCartId(Connection connection, int userId) throws SQLException
  {
    try (PreparedStatement insert = connection.prepareStatement(
        "INSERT INTO carritos (usuario_id) VALUES (?) " +
        "ON DUPLICATE KEY UPDATE usuario_id = ?"))
    {
      insert.setInt(1, userId);
      insert.setInt(2, userId);
      insert.executeUpdate();
    }

    Integer cartId = findCartId(connection, userId);
    if (cartId == null)
      throw new SQLException("No se pudo obtener el carrito del usuario.");
    return cartId;
  }
}


