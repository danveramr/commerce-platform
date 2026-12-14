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

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import com.google.gson.*;

// la URL del servicio web es http://localhost:8080/Servicio/rest/ws
// donde:
//	"Servicio" es el dominio del servicio web (es decir, el nombre de archivo Servicio.war)
//	"rest" se define en la etiqueta <url-pattern> de <servlet-mapping> en el archivo WEB-INF\web.xml
//	"ws" se define en la siguiente anotación @Path de la clase Servicio

@Path("ws")
public class Servicio
{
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
    ParamAltaUsuario p = (ParamAltaUsuario) j.fromJson(json,ParamAltaUsuario.class);
    Usuario usuario = p.usuario;

    Connection conexion = pool.getConnection();
    if (usuario.cantidad == null || usuario.cantidad <= 0)
      return Response.status(400).entity(j.toJson(new Error("La cantidad debe ser mayor que cero"))).build();

    try
    {
      conexion.setAutoCommit(false);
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

      try (PreparedStatement actualizaCarrito = conexion.prepareStatement(
               "INSERT INTO carrito_compra(id_articulo,cantidad) VALUES (?,?) " +
               "ON DUPLICATE KEY UPDATE cantidad = cantidad + VALUES(cantidad)");
           PreparedStatement actualizaInventario = conexion.prepareStatement(
               "UPDATE articulos SET cantidad = cantidad - ? WHERE id_articulo = ?"))
      {
        actualizaCarrito.setInt(1, usuario.id);
        actualizaCarrito.setInt(2, usuario.cantidad);
        actualizaCarrito.executeUpdate();

        actualizaInventario.setInt(1, usuario.cantidad);
        actualizaInventario.setInt(2, usuario.id);
        actualizaInventario.executeUpdate();
      }

      conexion.commit();
      return Response.ok().build();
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
  }

  @POST
  @Path("carrito")
  @Consumes(MediaType.APPLICATION_JSON)
  @Produces(MediaType.APPLICATION_JSON)
  public Response CarritoCompra(String json) throws Exception
  {
      //ParamConsultaUsuario p = (ParamConsultaUsuario) j.fromJson(json, ParamConsultaUsuario.class);
      //String email = p.email;

      Connection conexion = pool.getConnection();

      try {
        PreparedStatement stmt_1 = conexion.prepareStatement(
            "SELECT a.id_articulo, a.nombre, a.precio, b.foto, c.cantidad " +
            "FROM carrito_compra c " +
            "LEFT JOIN articulos a ON c.id_articulo = a.id_articulo " +
            "LEFT JOIN fotos_articulos b ON a.id_articulo = b.id_articulo");        

          ResultSet rs = stmt_1.executeQuery();
          try {
              List<Usuario> usuarios = new ArrayList<>();  // Lista para almacenar los resultados

              while (rs.next()) {  // Recorre todas las filas
                  Usuario r = new Usuario();
                  r.id = rs.getInt(1);
                  r.nombre = rs.getString(2);
                  r.precio = rs.getBigDecimal(3);
                  r.foto = rs.getBytes(4);
                  r.cantidad = rs.getInt(5);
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
  @Path("eliminar")
  @Consumes(MediaType.APPLICATION_JSON)
  @Produces(MediaType.APPLICATION_JSON)
  public Response eliminar(String json) throws Exception
  {
      ParamAltaUsuario p = (ParamAltaUsuario) j.fromJson(json,ParamAltaUsuario.class);
      Usuario usuario = p.usuario;

      Connection conexion = pool.getConnection();

      try {
        // Preparar las consultas
        PreparedStatement stmt_1 = conexion.prepareStatement("SELECT cantidad FROM carrito_compra WHERE id_articulo = ?");
        stmt_1.setInt(1, usuario.id);
        ResultSet rs = stmt_1.executeQuery();
        int cantidad;

        if(rs.next()){
          cantidad = rs.getInt(1);
          // Iniciar la transacción
          conexion.setAutoCommit(false);

          PreparedStatement stmt_2 = conexion.prepareStatement("UPDATE articulos SET cantidad = cantidad + ? WHERE id_articulo = ?");
          
          
          stmt_2.setInt(1, cantidad);
          stmt_2.setInt(2, usuario.id); 
      
          PreparedStatement stmt_3 = conexion.prepareStatement("DELETE FROM carrito_compra WHERE id_articulo = ?");
          stmt_3.setInt(1, usuario.id); 
      
          // Ejecutar las consultas
          stmt_2.executeUpdate();
          stmt_3.executeUpdate();
                
          // Confirmar la transacción
          conexion.commit();
          return Response.ok().build();
        } else {
          return Response.status(400).entity(j.toJson(new Error("Artículo no encontrado"))).build();

        }
    } catch (Exception e) {
        // Si ocurre un error, revertir la transacción
        conexion.rollback();
        return Response.status(400).entity(j.toJson(new Error(e.getMessage()))).build();
    } finally {
        // Restablecer el autoCommit y cerrar la conexión
        conexion.setAutoCommit(true);
    }      
  }

  @POST
  @Path("eliminarCarrito")
  @Consumes(MediaType.APPLICATION_JSON)
  @Produces(MediaType.APPLICATION_JSON)
  public Response eliminarCarrito(String json) throws Exception
  {
      Connection conexion = pool.getConnection();

      try {
          // Preparar las consultas
          PreparedStatement stmt_1 = conexion.prepareStatement("SELECT * FROM carrito_compra");
          
          ResultSet rs = stmt_1.executeQuery();

          int id;
          int cantidad;

          // Iniciar la transacción
          conexion.setAutoCommit(false);

          PreparedStatement stmt_2 = conexion.prepareStatement("UPDATE articulos SET cantidad = cantidad + ? WHERE id_articulo = ?");

          while (rs.next()) {  // Recorre todas las filas
              id = rs.getInt("id_articulo");
              cantidad = rs.getInt("cantidad");
              stmt_2.setInt(1, cantidad);
              stmt_2.setInt(2, id); 
              stmt_2.executeUpdate();
          }

          PreparedStatement stmt_3 = conexion.prepareStatement("DELETE FROM carrito_compra");
          stmt_3.executeUpdate();

            // Confirmar la transacción
            conexion.commit();
            return Response.ok().build();
      } catch (Exception e) {
          // Si ocurre un error, revertir la transacción
          conexion.rollback();
          return Response.status(400).entity(j.toJson(new Error(e.getMessage()))).build();
      } finally {
          // Restablecer el autoCommit y cerrar la conexión
          conexion.setAutoCommit(true);
      }

  }
}


