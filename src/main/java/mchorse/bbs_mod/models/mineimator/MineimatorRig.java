package mchorse.bbs_mod.models.mineimator;

import mchorse.bbs_mod.cubic.bend.BoneBend;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.LinkedHashMap;
import java.util.Map;

/** The parts of a model file by their names, only with what places them: a project moves them without their geometry. */
public record MineimatorRig(Map<String, Part> parts)
{
    /**
     * @param position from the origin of its parent, in the axes of the file and with the scale of the parts above it
     * @param rotation in degrees, in the axes of the file
     * @param followsBend whether it goes with the half of its parent that moves
     * @param bend {@code null} for a part that does not bend
     * @param length from the joint to the end of the part, for the IK; 0 when the file does not say it
     */
    public record Part(String name, String parent, Vector3f position, Vector3f rotation, boolean followsBend, BoneBend bend, float length)
    {}

    public static MineimatorRig read(String text)
    {
        JsonObject document = JsonParser.parseString(text).getAsJsonObject();
        Map<String, Part> parts = new LinkedHashMap<>();
        Vector3f scale = MineimatorValues.vector(document, "scale", 1F);

        for (JsonElement part : MineimatorValues.array(document, "parts"))
        {
            read(part.getAsJsonObject(), null, scale, parts);
        }

        return new MineimatorRig(parts);
    }

    private static void read(JsonObject data, String parent, Vector3f parentScale, Map<String, Part> parts)
    {
        String name = data.has("name") ? data.get("name").getAsString() : "part";
        Vector3f scale = MineimatorValues.vector(data, "scale", 1F).mul(parentScale);
        BoneBend bend = MineimatorBend.read(data, new JsonObject(), scale, new Matrix4f(), false);
        float length = bend == null ? 0F : MineimatorValues.number(data.getAsJsonObject("bend"), "end_offset", 0F);

        parts.putIfAbsent(name, new Part(
            name, parent, MineimatorValues.vector(data, "position", 0F).mul(parentScale), MineimatorValues.vector(data, "rotation", 0F),
            MineimatorValues.flag(data, "lock_bend", true), bend, length
        ));

        for (JsonElement part : MineimatorValues.array(data, "parts"))
        {
            read(part.getAsJsonObject(), name, scale, parts);
        }
    }
}
