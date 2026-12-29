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
    /** The zone of a curve whose size the file does not say, in the blocky style. */
    private static final float CURVE_SIZE = 1F;
    /** The same in the realistic style, where every joint is a curve. */
    private static final float REALISTIC_SIZE = 4F;

    private MineimatorBend()
    {}

    /**
     * @param scale the scale of the part, which its positions are multiplied by
     * @param rotation from the axes of the part to the ones of the vertices of the model
     * @param realistic whether the joints without a size are curves
     * @return the bend, or {@code null} when the part has none
     */
    static BoneBend read(JsonObject part, JsonObject state, Vector3f scale, Matrix4f rotation, boolean realistic)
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

        bend.length = MineimatorValues.number(data, "end_offset", 0F) * Math.abs(unit);
        bend.inherit = MineimatorValues.flag(state, "INHERIT_BEND", MineimatorValues.flag(data, "inherit_bend", false));
        rotation.getNormalizedRotation(bend.frame);
        readAngles(bend, data, state);
        readStyle(bend, data, realistic);

        return bend.bends() ? bend : null;
    }

    /** The blocky style of Mine-imator has a corner only in a joint of one axis without a size: the others are curves in every style. */
    private static void readStyle(BoneBend bend, JsonObject data, boolean realistic)
    {
        int axes = 0;

        for (int i = 0; i < 3; i++)
        {
            axes += bend.isEnabled(i) ? 1 : 0;
        }

        bend.smooth = data.has("size") || axes > 1 || realistic;

        if (bend.smooth && !data.has("size"))
        {
            bend.size = realistic ? REALISTIC_SIZE : CURVE_SIZE;
        }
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

            JsonElement inverted = element(invert, i);

            bend.setInverted(component, inverted != null && MineimatorValues.flag(inverted));
            readDirection(bend, component, element(data.get("direction"), i));
        }
    }

    /** Old files say which way a joint turns instead of its limits. */
    private static void readDirection(BoneBend bend, int component, JsonElement direction)
    {
        if (direction == null)
        {
            return;
        }

        String name = direction.getAsString();

        bend.min.setComponent(component, name.equals("both") ? -180F : 0F);
        bend.max.setComponent(component, 180F);

        if (name.equals("forward"))
        {
            bend.setInverted(component, !bend.isInverted(component));
        }
    }

    private static float component(JsonElement value, int index, float fallback)
    {
        JsonElement element = element(value, index);

        return element == null ? fallback : element.getAsFloat();
    }

    /** The value of an axis: lists follow the order of the axes and may be shorter, a single value is for all of them. */
    private static JsonElement element(JsonElement value, int index)
    {
        if (value == null || !value.isJsonArray())
        {
            return value;
        }

        return index < value.getAsJsonArray().size() ? value.getAsJsonArray().get(index) : null;
    }
}
