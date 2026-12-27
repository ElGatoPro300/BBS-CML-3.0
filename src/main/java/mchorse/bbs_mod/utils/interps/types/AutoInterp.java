package mchorse.bbs_mod.utils.interps.types;

import mchorse.bbs_mod.utils.interps.AutoBezier;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.InterpContext;

/**
 * Curve whose handles come from the neighbouring values. Without the ticks of the four values (see {@link #at}) they
 * count as evenly spaced.
 */
public final class AutoInterp extends BaseInterp
{
    private final boolean clamped;

    public AutoInterp(String key, int keybind, boolean clamped)
    {
        super(key, keybind);

        this.clamped = clamped;
    }

    @Override
    public double interpolate(InterpContext context)
    {
        return AutoBezier.get(context.a0, context.a, context.b, context.b0, -1F, 0F, 1F, 2F, this.clamped, (float) context.x);
    }

    /** The same curve for values at the given ticks; a neighbour that is missing has the tick of the value next to it. */
    public IInterp at(float preA, float a, float b, float postB)
    {
        return b <= a ? this : new Timed(this, preA, a, b, postB);
    }

    private record Timed(AutoInterp interp, float preA, float a, float b, float postB) implements IInterp
    {
        @Override
        public boolean has(IInterp interp)
        {
            return this.interp == interp;
        }

        @Override
        public double interpolate(InterpContext context)
        {
            return AutoBezier.get(context.a0, context.a, context.b, context.b0, this.preA, this.a, this.b, this.postB, this.interp.clamped, (float) context.x);
        }

        @Override
        public String getKey()
        {
            return this.interp.getKey();
        }

        @Override
        public int getKeyCode()
        {
            return this.interp.getKeyCode();
        }
    }
}
