package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.LongType;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.interps.IInterp;

public class ColorKeyframeFactory implements IKeyframeFactory<Color>
{
    /** How far an opacity can be from one of the 256 a color holds and still be that one, in those steps. */
    private static final float SAME_STEP = 0.001F;

    private Color i = new Color();

    @Override
    public Color fromData(BaseType data)
    {
        if (!data.isNumeric())
        {
            return new Color();
        }

        Color color = Color.rgba(data.asNumeric().intValue());

        if (data instanceof LongType precise)
        {
            float alpha = Float.intBitsToFloat((int) (precise.value >>> 32));

            if (alpha > 0F && alpha <= 1F)
            {
                color.a = alpha;
            }
        }

        return color;
    }

    /**
     * An opacity between two of the 256 that a color holds is kept whole, in the high half of a long. The low half is the color as it always was, which is
     * all that a version with no knowledge of this reads.
     */
    @Override
    public BaseType toData(Color value)
    {
        int argb = value.getARGBColor();
        float alpha = MathUtils.clamp(value.a, 0F, 1F);

        if (Math.abs(alpha * 255F - (argb >>> 24)) > SAME_STEP)
        {
            return new LongType((long) Float.floatToIntBits(alpha) << 32 | argb & 0xFFFFFFFFL);
        }

        return new IntType(argb);
    }

    @Override
    public Color createEmpty()
    {
        return new Color().set(Colors.WHITE);
    }

    @Override
    public Color copy(Color value)
    {
        return value.copy();
    }

    @Override
    public Color interpolate(Color preA, Color a, Color b, Color postB, IInterp interpolation, float x)
    {
        this.i.r = MathUtils.clamp((float) interpolation.interpolate(IInterp.context.set(preA.r, a.r, b.r, postB.r, x)), 0F, 1F);
        this.i.g = MathUtils.clamp((float) interpolation.interpolate(IInterp.context.set(preA.g, a.g, b.g, postB.g, x)), 0F, 1F);
        this.i.b = MathUtils.clamp((float) interpolation.interpolate(IInterp.context.set(preA.b, a.b, b.b, postB.b, x)), 0F, 1F);
        this.i.a = MathUtils.clamp((float) interpolation.interpolate(IInterp.context.set(preA.a, a.a, b.a, postB.a, x)), 0F, 1F);

        return this.i;
    }
}
