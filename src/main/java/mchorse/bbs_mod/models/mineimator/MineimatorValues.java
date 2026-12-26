package mchorse.bbs_mod.models.mineimator;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

final class MineimatorValues
{
    private MineimatorValues()
    {}

    static JsonArray array(JsonObject object, String key)
    {
        return object.has(key) && object.get(key).isJsonArray() ? object.getAsJsonArray(key) : new JsonArray();
    }

    static float number(JsonObject object, String key, float fallback)
    {
        return object.has(key) ? object.get(key).getAsFloat() : fallback;
    }

    static boolean flag(JsonObject object, String key, boolean fallback)
    {
        return object.has(key) ? flag(object.get(key)) : fallback;
    }

    /** Files write a flag as a boolean or as a number. */
    static boolean flag(JsonElement value)
    {
        return value.getAsJsonPrimitive().isBoolean() ? value.getAsBoolean() : value.getAsFloat() != 0F;
    }

    static Vector3f vector(JsonObject object, String key, float fallback)
    {
        JsonArray data = array(object, key);

        return data.size() >= 3 ? new Vector3f(data.get(0).getAsFloat(), data.get(1).getAsFloat(), data.get(2).getAsFloat()) : new Vector3f(fallback);
    }

    static Matrix4f rotation(Vector3f degrees)
    {
        float radians = (float) (Math.PI / 180D);

        /* Mine-imator swaps file Y/Z before matrix_build, whose Euler order is Z-X-Y. */
        return new Matrix4f().rotateY(degrees.y * radians).rotateX(degrees.x * radians).rotateZ(degrees.z * radians);
    }
}
