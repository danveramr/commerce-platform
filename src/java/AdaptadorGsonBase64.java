package servicio_ShoppingCart;

import java.lang.reflect.Type;
import java.util.Base64;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;

public class AdaptadorGsonBase64 implements JsonSerializer<byte[]>, JsonDeserializer<byte[]>
{
  @Override
  public JsonElement serialize(byte[] source, Type type, JsonSerializationContext context)
  {
    return new JsonPrimitive(Base64.getEncoder().encodeToString(source));
  }

  @Override
  public byte[] deserialize(JsonElement json, Type type, JsonDeserializationContext context)
  {
    return Base64.getDecoder().decode(json.getAsString().replace(' ', '+'));
  }
}
