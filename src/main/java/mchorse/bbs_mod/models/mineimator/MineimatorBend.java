package mchorse.bbs_mod.models.mineimator;

import mchorse.bbs_mod.cubic.bend.BendDeformer;
import mchorse.bbs_mod.cubic.bend.BoneBend;

import org.joml.Vector3f;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Locale;

/** Reads the bend of a part, with the angle of its state, in the file's Y-up coordinates. */
final class MineimatorBend
{
    private final BoneBend bend = new BoneBend();
    private final BendDeformer deformer;

    MineimatorBend(JsonObject part, JsonObject state, Vector3f scale, MineimatorBend parent)
    {
        JsonObject data = part.has("bend") && part.get("bend").isJsonObject() ? part.getAsJsonObject("bend") : new JsonObject();
        String side = data.has("part") ? data.get("part").getAsString() : "upper";

        this.bend.axis = side.equals("left") || side.equals("right") ? 0 : side.equals("front") || side.equals("back") ? 2 : 1;
        this.bend.positive = !side.equals("left") && !side.equals("back") && !side.equals("lower");

        float unit = scale.get(this.bend.axis);

        this.bend.offset = MineimatorValues.number(data, "offset", 0F) * unit;

        /* The default size is in the units of the engine, which the scale of the part does not change */
        if (data.has("size"))
        {
            this.bend.size = data.get("size").getAsFloat() * unit;
        }

        this.readAngles(data, state, parent);
        this.deformer = new BendDeformer(this.bend, new Vector3f());
    }

    private void readAngles(JsonObject data, JsonObject state, MineimatorBend parent)
    {
        JsonElement axes = data.get("axis");

        if (axes == null)
        {
            return;
        }

        int count = axes.isJsonArray() ? axes.getAsJsonArray().size() : 1;
        boolean inherit = MineimatorValues.flag(state, "INHERIT_BEND", MineimatorValues.flag(data, "inherit_bend", false));
        JsonElement invert = data.get("invert");

        for (int i = 0; i < count; i++)
        {
            String name = axes.isJsonArray() ? axes.getAsJsonArray().get(i).getAsString() : axes.getAsString();
            int component = "xyz".indexOf(name);

            if (component < 0)
            {
                continue;
            }

            float angle = MineimatorValues.number(state, "BEND_ANGLE_" + name.toUpperCase(Locale.ROOT), component(data.get("angle"), i, 0F));

            if (parent != null && inherit)
            {
                angle += parent.bend.rest.get(component);
            }

            this.bend.setEnabled(component, true);
            this.bend.rest.setComponent(component, angle);
            this.bend.min.setComponent(component, component(data.get("direction_min"), i, -180F));
            this.bend.max.setComponent(component, component(data.get("direction_max"), i, 180F));

            if (invert != null)
            {
                this.bend.setInverted(component, invert.isJsonArray() ? invert.getAsJsonArray().get(i).getAsBoolean() : MineimatorValues.flag(data, "invert", false));
            }
        }
    }

    boolean active()
    {
        return this.deformer.isActive();
    }

    Vector3f apply(Vector3f point, boolean locked)
    {
        return locked ? this.deformer.applyFull(point) : this.deformer.apply(point);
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
