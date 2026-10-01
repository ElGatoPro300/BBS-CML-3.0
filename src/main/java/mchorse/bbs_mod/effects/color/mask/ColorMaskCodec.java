package mchorse.bbs_mod.effects.color.mask;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;

/** Nested payload for a future color-effects version 2; not a separate form property. */
public final class ColorMaskCodec
{
    public static SpatialColorMask decode(BaseType data)
    {
        if (data == null || !data.isMap())
        {
            return SpatialColorMask.DISABLED;
        }

        MapType map = data.asMap();
        String shape = map.getString("shape", "box");

        if (!shape.equals("box") && !shape.equals("ellipsoid"))
        {
            return SpatialColorMask.DISABLED;
        }

        return new SpatialColorMask(map.getBool("enabled"),
            shape.equals("box") ? SpatialColorMask.Shape.BOX : SpatialColorMask.Shape.ELLIPSOID,
            readVector(map.get("position"), SpatialColorMask.Vector.ZERO),
            readVector(map.get("rotation"), SpatialColorMask.Vector.ZERO),
            readVector(map.get("size"), SpatialColorMask.DISABLED.size()), map.getFloat("softness", 0F));
    }

    public static MapType encode(SpatialColorMask mask)
    {
        MapType map = new MapType();

        map.putBool("enabled", mask.enabled());
        map.putString("shape", mask.shape() == SpatialColorMask.Shape.BOX ? "box" : "ellipsoid");
        map.put("position", writeVector(mask.position()));
        map.put("rotation", writeVector(mask.rotation()));
        map.put("size", writeVector(mask.size()));
        map.putFloat("softness", mask.softness());

        return map;
    }

    private static SpatialColorMask.Vector readVector(BaseType data, SpatialColorMask.Vector fallback)
    {
        if (data == null || !data.isMap())
        {
            return fallback;
        }

        MapType map = data.asMap();

        return new SpatialColorMask.Vector(map.getFloat("x", fallback.x()),
            map.getFloat("y", fallback.y()), map.getFloat("z", fallback.z()));
    }

    private static MapType writeVector(SpatialColorMask.Vector vector)
    {
        MapType map = new MapType();

        map.putFloat("x", vector.x());
        map.putFloat("y", vector.y());
        map.putFloat("z", vector.z());

        return map;
    }

    private ColorMaskCodec()
    {}
}
