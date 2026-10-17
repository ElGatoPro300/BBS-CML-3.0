package mchorse.bbs_mod.models.mineimator;

import org.joml.Vector3f;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Locale;

/** Rest-pose bend deformation in the file's Y-up coordinates. */
final class MineimatorBend
{
    private final Vector3f angles = new Vector3f();
    private final Vector3f rawAngles = new Vector3f();
    private final Vector3f minimum = new Vector3f(-180F);
    private final Vector3f maximum = new Vector3f(180F);
    private final Vector3f signs = new Vector3f(1F);
    private final int axis;
    private final float offset;
    private final float size;
    private final boolean reverse;

    MineimatorBend(JsonObject part, JsonObject state, Vector3f scale, MineimatorBend parent)
    {
        JsonObject bend = part.has("bend") && part.get("bend").isJsonObject() ? part.getAsJsonObject("bend") : new JsonObject();
        String side = bend.has("part") ? bend.get("part").getAsString() : "upper";
        this.axis = side.equals("left") || side.equals("right") ? 0 : side.equals("front") || side.equals("back") ? 2 : 1;
        this.reverse = side.equals("left") || side.equals("back") || side.equals("lower");
        this.offset = MineimatorValues.number(bend, "offset", 0F) * scale.get(this.axis);
        this.size = Math.max(0.001F, Math.abs(bend.has("size") ? bend.get("size").getAsFloat() * scale.get(this.axis) : 4F));
        JsonElement axes = bend.get("axis");
        if (axes == null) return;
        int count = axes.isJsonArray() ? axes.getAsJsonArray().size() : 1;

        for (int i = 0; i < count; i++)
        {
            String name = axes.isJsonArray() ? axes.getAsJsonArray().get(i).getAsString() : axes.getAsString();
            int component = "xyz".indexOf(name);
            if (component < 0) continue;
            float angle = component(bend.get("angle"), i, 0F);
            angle = MineimatorValues.number(state, "BEND_ANGLE_" + name.toUpperCase(Locale.ROOT), angle);
            if (parent != null && MineimatorValues.flag(state,"INHERIT_BEND",MineimatorValues.flag(bend,"inherit_bend",false))) angle += parent.rawAngles.get(component);
            this.rawAngles.setComponent(component,angle);
            this.minimum.setComponent(component,component(bend.get("direction_min"),i,-180F));
            this.maximum.setComponent(component,component(bend.get("direction_max"),i,180F));
            JsonElement invert = bend.get("invert");
            if (invert != null && (invert.isJsonArray() ? invert.getAsJsonArray().get(i).getAsBoolean() : MineimatorValues.flag(bend,"invert",false))) this.signs.setComponent(component,-1F);
            this.angles.setComponent(component, Math.max(this.minimum.get(component),Math.min(this.maximum.get(component),angle))*this.signs.get(component));
        }
    }

    boolean active()
    {
        return this.angles.lengthSquared() > 0.000001F;
    }

    Vector3f apply(Vector3f point, boolean locked)
    {
        if (!this.active()) return point;
        float weight = locked ? 1F : Math.max(0F, Math.min(1F, (point.get(this.axis) - this.offset) / this.size + 0.5F));
        if (this.reverse && !locked) weight = 1F - weight;
        float eased = weight < 0.5F ? 16F * weight * weight * weight * weight * weight : 1F - (float) Math.pow(-2F * weight + 2F, 5D) / 2F;
        Vector3f rotation = new Vector3f(this.rawAngles).mul(eased, weight, eased);
        for (int i = 0; i < 3; i++)
        {
            if (rotation.get(i) != 0F) rotation.setComponent(i,Math.max(this.minimum.get(i),Math.min(this.maximum.get(i),rotation.get(i)))*this.signs.get(i));
        }
        Vector3f pivot = new Vector3f().setComponent(this.axis, this.offset);

        return MineimatorValues.rotation(rotation).transformPosition(point.sub(pivot)).add(pivot);
    }

    private static float component(JsonElement value, int index, float fallback)
    {
        if (value == null) return fallback;

        return value.isJsonArray() ? value.getAsJsonArray().get(index).getAsFloat() : value.getAsFloat();
    }
}
