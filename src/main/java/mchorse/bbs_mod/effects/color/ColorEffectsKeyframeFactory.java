package mchorse.bbs_mod.effects.color;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.effects.color.mask.ColorMaskCodec;
import mchorse.bbs_mod.effects.color.mask.ColorMaskInterpolation;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.InterpContext;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;

/** Owns the versioned Value payload and stateless interpolation of all four controls. */
public final class ColorEffectsKeyframeFactory implements IKeyframeFactory<ColorEffects>
{
    @Override
    public ColorEffects fromData(BaseType data)
    {
        if (data == null || !data.isMap())
        {
            return ColorEffects.DEFAULT;
        }

        MapType map = data.asMap();

        int version = map.getInt("version", 1);

        if (version < 1 || version > 3)
        {
            return ColorEffects.DEFAULT;
        }

        return new ColorEffects(map.getFloat("brightness", 0F), map.getFloat("contrast", 1F),
            map.getFloat("hue", 0F), map.getFloat("saturation", 1F),
            version >= 2 ? ColorMaskCodec.decode(map.get("mask")) : SpatialColorMask.DISABLED,
            version == 3 ? SurfaceColor.decode(map.get("paint")) : SurfaceColor.DISABLED,
            version == 3 ? SurfaceColor.decode(map.get("glow")) : SurfaceColor.DISABLED);
    }

    @Override
    public BaseType toData(ColorEffects value)
    {
        MapType map = new MapType();

        map.putInt("version", 3);
        map.putFloat("brightness", value.brightness());
        map.putFloat("contrast", value.contrast());
        map.putFloat("hue", value.hue());
        map.putFloat("saturation", value.saturation());
        map.put("mask", ColorMaskCodec.encode(value.mask()));
        map.put("paint", value.paint().encode());
        map.put("glow", value.glow().encode());

        return map;
    }

    @Override
    public ColorEffects createEmpty()
    {
        return ColorEffects.DEFAULT;
    }

    @Override
    public ColorEffects copy(ColorEffects value)
    {
        return value;
    }

    @Override
    public ColorEffects interpolate(ColorEffects preA, ColorEffects a, ColorEffects b, ColorEffects postB, IInterp interpolation, float x)
    {
        if (a == null || b == null)
        {
            return a == null ? (b == null ? ColorEffects.DEFAULT : b) : a;
        }

        ColorEffects pre = preA == null ? a : preA;
        ColorEffects post = postB == null ? b : postB;
        InterpContext context = new InterpContext();

        return new ColorEffects(
            (float) interpolation.interpolate(context.set(pre.brightness(), a.brightness(), b.brightness(), post.brightness(), x)),
            (float) interpolation.interpolate(context.set(pre.contrast(), a.contrast(), b.contrast(), post.contrast(), x)),
            (float) interpolation.interpolate(context.set(pre.hue(), a.hue(), b.hue(), post.hue(), x)),
            (float) interpolation.interpolate(context.set(pre.saturation(), a.saturation(), b.saturation(), post.saturation(), x)),
            ColorMaskInterpolation.interpolate(pre.mask(), a.mask(), b.mask(), post.mask(), interpolation, x),
            SurfaceColor.interpolate(pre.paint(), a.paint(), b.paint(), post.paint(), interpolation, x),
            SurfaceColor.interpolate(pre.glow(), a.glow(), b.glow(), post.glow(), interpolation, x)
        );
    }
}
