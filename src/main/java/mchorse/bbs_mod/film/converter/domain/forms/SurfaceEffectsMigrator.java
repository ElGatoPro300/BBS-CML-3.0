package mchorse.bbs_mod.film.converter.domain.forms;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

import java.util.List;

/** Legacy surface values mapped to the model-only version 3 payload. */
public final class SurfaceEffectsMigrator
{
    public static final List<String> FIELDS = List.of("paint", "glow", "paint_color", "glowing_color");

    public static void migrate(MapType form, MigrationContext context)
    {
        if (FIELDS.stream().noneMatch(form::has)) return;
        if (!form.getString("id").equals("bbs:model"))
        {
            context.issue("unsupported_type", form.getString("id") + ".color_effects");
            return;
        }
        if (form.has("color_effects"))
        {
            context.issue("channel_collision", "color_effects");
            return;
        }
        form.put("color_effects", effects(form, context));
        for (String field : FIELDS) form.remove(field);
    }

    public static MapType effects(MapType legacy, MigrationContext context)
    {
        MapType effects = legacy.getMap("color_effects").copy().asMap();
        effects.putInt("version", 3);
        if (legacy.has("paint") || legacy.has("paint_color")) effects.put("paint", surface(legacy, "paint", "paint_color", context));
        if (legacy.has("glow") || legacy.has("glowing_color")) effects.put("glow", surface(legacy, "glow", "glowing_color", context));
        return effects;
    }

    private static MapType surface(MapType legacy, String id, String colorId, MigrationContext context)
    {
        MapType source = legacy.getMap(id);
        BaseType colorData = legacy.get(colorId);
        MapType oldColor = colorData instanceof MapType map ? map : new MapType();
        int color = colorData != null && colorData.isNumeric() ? colorData.asNumeric().intValue()
            : oldColor.getInt("color", id.equals("paint") ? 0x00FFFFFF : 0xFFFFFFFF);
        double alpha = oldColor.getDouble("a", (color >>> 24) / 255D);
        double intensity = id.equals("paint") ? alpha != 0D ? alpha : (color & 0xFFFFFF) != 0xFFFFFF ? 1D : 0D : 0D;
        /* The settings serializer is authoritative, including explicit zero. */
        if (source.has("intensity")) intensity = source.getDouble("intensity");
        if (id.equals("paint")) intensity = Math.max(-1D, Math.min(1D, intensity));
        boolean fallbackColor = id.equals("glow") || intensity == 0D;
        fallbackColor &= source.getDouble("r", 1D) == 1D && source.getDouble("g", 1D) == 1D && source.getDouble("b", 1D) == 1D;
        MapType result = new MapType();
        result.putDouble("r", fallbackColor ? ((color >>> 16) & 255) / 255D : source.getDouble("r", ((color >>> 16) & 255) / 255D));
        result.putDouble("g", fallbackColor ? ((color >>> 8) & 255) / 255D : source.getDouble("g", ((color >>> 8) & 255) / 255D));
        result.putDouble("b", fallbackColor ? (color & 255) / 255D : source.getDouble("b", (color & 255) / 255D));
        result.putDouble("intensity", intensity);
        MapType transform = source.has("transform") ? source.getMap("transform") : oldColor.getMap("transform");
        result.put("mask", mask(transform, context));
        if (source.getBool("sync")) context.issue("approximation", id + ".sync");
        if (source.getBool("paintOnly")) context.issue("approximation", "glow.paintOnly");
        if (source.getDouble("shaderShadow", 1D) != 1D) context.issue("archived_field", "paint.shaderShadow");
        for (String field : List.of("radius", "centerX", "centerY", "centerZ", "width", "height"))
        {
            if (source.getDouble(field, 0D) != 0D) context.issue("archived_field", id + "." + field);
        }
        return result;
    }

    private static MapType mask(MapType source, MigrationContext context)
    {
        boolean active = !source.getString("shape", "BOX").equalsIgnoreCase("BOX");
        for (String axis : List.of("X", "Y", "Z"))
        {
            active |= source.getDouble("offset" + axis) != 0D || source.getDouble("rotate" + axis) != 0D
                || source.getDouble("pivot" + axis) != 0D || source.getDouble("scale" + axis, 1D) != 1D;
        }
        MapType result = new MapType();
        result.putBool("enabled", active);
        String shape = source.getString("shape", "BOX");
        result.putString("shape", shape.equalsIgnoreCase("CIRCLE") ? "ellipsoid" : "box");
        if (!shape.equalsIgnoreCase("BOX") && !shape.equalsIgnoreCase("CIRCLE")) context.issue("unsupported_type", "mask." + shape);
        double sx = source.getDouble("scaleX", 1D);
        double sy = source.getDouble("scaleY", 1D);
        double sz = source.getDouble("scaleZ", 1D);
        double px = source.getDouble("pivotX");
        double py = source.getDouble("pivotY");
        double pz = source.getDouble("pivotZ");
        double rx = source.getDouble("rotateX");
        double ry = source.getDouble("rotateY");
        double rz = source.getDouble("rotateZ");
        /* Legacy T(offset) T(pivot) Rxyz T(-pivot), with bottom-anchored Y. */
        double[] center = rotate(-px, sy - py, -pz, rx, ry, rz);
        result.put("position", vector(center[0] + px + source.getDouble("offsetX"),
            center[1] + py + source.getDouble("offsetY"), center[2] + pz + source.getDouble("offsetZ")));
        result.put("rotation", vector(rx, ry, rz));
        result.put("size", vector(Math.abs(sx) * 2D, Math.abs(sy) * 2D, Math.abs(sz) * 2D));
        result.putDouble("softness", active ? 0.1D : 0D);
        if (active) context.issue("approximation", "mask.softness");
        return result;
    }

    private static double[] rotate(double x, double y, double z, double rx, double ry, double rz)
    {
        double cx = Math.cos(Math.toRadians(rx)), sx = Math.sin(Math.toRadians(rx));
        double cy = Math.cos(Math.toRadians(ry)), sy = Math.sin(Math.toRadians(ry));
        double cz = Math.cos(Math.toRadians(rz)), sz = Math.sin(Math.toRadians(rz));
        double xz = cz * x - sz * y, yz = sz * x + cz * y;
        double xy = cy * xz + sy * z, zy = -sy * xz + cy * z;
        return new double[]{xy, cx * yz - sx * zy, sx * yz + cx * zy};
    }

    private static MapType vector(double x, double y, double z)
    {
        MapType result = new MapType();
        result.putDouble("x", x);
        result.putDouble("y", y);
        result.putDouble("z", z);
        return result;
    }

    private SurfaceEffectsMigrator()
    {}
}
