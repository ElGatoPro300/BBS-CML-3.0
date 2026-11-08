package mchorse.bbs_mod.effects.color;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.effects.color.mask.ColorMaskCodec;
import mchorse.bbs_mod.effects.color.mask.ColorMaskInterpolation;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;
import mchorse.bbs_mod.utils.interps.IInterp;

/** Immutable paint/emission input, with an independent model-space mask. */
public record SurfaceColor(float red, float green, float blue, float intensity, SpatialColorMask mask, float radius, float flatMix)
{
    public static final SurfaceColor DISABLED = new SurfaceColor(1F, 1F, 1F, 0F, SpatialColorMask.DISABLED);

    public SurfaceColor
    {
        red = Math.max(0F, normalize(red, 1F, 1F));
        green = Math.max(0F, normalize(green, 1F, 1F));
        blue = Math.max(0F, normalize(blue, 1F, 1F));
        intensity = normalize(intensity, 0F, Float.MAX_VALUE);
        radius = Math.max(0F, normalize(radius, 0F, 128F));
        flatMix = Math.max(0F, Math.min(1F, Float.isFinite(flatMix) ? flatMix : 0F));
        mask = mask == null ? SpatialColorMask.DISABLED : mask;
    }

    public SurfaceColor(float red, float green, float blue, float intensity, SpatialColorMask mask, float radius)
    {
        this(red, green, blue, intensity, mask, radius, 0F);
    }

    public SurfaceColor(float red, float green, float blue, float intensity, SpatialColorMask mask)
    {
        this(red, green, blue, intensity, mask, 0F, 0F);
    }

    private static float normalize(float value, float fallback, float maximum)
    {
        return Float.isFinite(value) ? Math.max(-1F, Math.min(maximum, value)) : fallback;
    }

    public static SurfaceColor decode(BaseType data)
    {
        if (!(data instanceof MapType map))
        {
            return DISABLED;
        }

        return new SurfaceColor(map.getFloat("r", 1F), map.getFloat("g", 1F), map.getFloat("b", 1F),
            map.getFloat("intensity", 0F), ColorMaskCodec.decode(map.get("mask")), map.getFloat("radius", 0F));
    }

    public MapType encode()
    {
        MapType map = new MapType();

        map.putFloat("r", this.red);
        map.putFloat("g", this.green);
        map.putFloat("b", this.blue);
        map.putFloat("intensity", this.intensity);
        map.putFloat("radius", this.radius);
        map.put("mask", ColorMaskCodec.encode(this.mask));

        return map;
    }

    public static SurfaceColor interpolate(SurfaceColor pre, SurfaceColor a, SurfaceColor b,
        SurfaceColor post, IInterp interpolation, float x)
    {
        return new SurfaceColor((float) interpolation.interpolate(pre.red, a.red, b.red, post.red, x),
            (float) interpolation.interpolate(pre.green, a.green, b.green, post.green, x),
            (float) interpolation.interpolate(pre.blue, a.blue, b.blue, post.blue, x),
            (float) interpolation.interpolate(pre.intensity, a.intensity, b.intensity, post.intensity, x),
            ColorMaskInterpolation.interpolate(pre.mask, a.mask, b.mask, post.mask, interpolation, x),
            (float) interpolation.interpolate(pre.radius, a.radius, b.radius, post.radius, x));
    }
}
