package mchorse.bbs_mod.models.mineimator;

import mchorse.bbs_mod.cubic.bend.BoneBend;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Locale;

/** Reads the bend of a part, with the angle of its state as the rest angle. */
final class MineimatorBend
{
    private MineimatorBend()
    {}

    /**
     * @param scale the scale of the part, which its positions are multiplied by
     * @param rotation from the axes of the part to the ones of the vertices of the model
     * @return the bend, or {@code null} when the part has none
     */
    static BoneBend read(JsonObject part, JsonObject state, Vector3f scale, Matrix4f rotation)
    {
        if (!part.has("bend") || !part.get("bend").isJsonObject())
        {
            return null;
        }

        JsonObject data = part.getAsJsonObject("bend");
        String side = data.has("part") ? data.get("part").getAsString() : "upper";
        BoneBend bend = new BoneBend();

        bend.axis = side.equals("left") || side.equals("right") ? 0 : side.equals("front") || side.equals("back") ? 2 : 1;
        bend.positive = !side.equals("left") && !side.equals("back") && !side.equals("lower");

        float unit = scale.get(bend.axis);

        bend.offset = MineimatorValues.number(data, "offset", 0F) * unit;

        /* The default size is in the units of the engine, which the scale of the part does not change */
        if (data.has("size"))
        {
            bend.size = data.get("size").getAsFloat() * unit;
        }

        bend.inherit = MineimatorValues.flag(state, "INHERIT_BEND", MineimatorValues.flag(data, "inherit_bend", false));
        rotation.getNormalizedRotation(bend.frame);
        readAngles(bend, data, state);

        return bend.bends() ? bend : null;
    }

    private static void readAngles(BoneBend bend, JsonObject data, JsonObject state)
    {
        JsonElement axes = data.get("axis");

        if (axes == null)
        {
            return;
        }

        int count = axes.isJsonArray() ? axes.getAsJsonArray().size() : 1;
        JsonElement invert = data.get("invert");

        for (int i = 0; i < count; i++)
        {
            String name = axes.isJsonArray() ? axes.getAsJsonArray().get(i).getAsString() : axes.getAsString();
            int component = "xyz".indexOf(name);

            if (component < 0)
            {
                continue;
            }

            bend.setEnabled(component, true);
            bend.rest.setComponent(component, MineimatorValues.number(state, "BEND_ANGLE_" + name.toUpperCase(Locale.ROOT), component(data.get("angle"), i, 0F)));
            bend.min.setComponent(component, component(data.get("direction_min"), i, -180F));
            bend.max.setComponent(component, component(data.get("direction_max"), i, 180F));

            if (invert != null)
            {
                bend.setInverted(component, invert.isJsonArray() ? invert.getAsJsonArray().get(i).getAsBoolean() : MineimatorValues.flag(data, "invert", false));
            }
        }
    }

    private static float component(JsonElement value, int index, float fallback)
    {
        if (value == null)
        {
            return fallback;
        }

        return value.isJsonArray() ? value.getAsJsonArray().get(index).getAsFloat() : value.getAsFloat();
    }
}
