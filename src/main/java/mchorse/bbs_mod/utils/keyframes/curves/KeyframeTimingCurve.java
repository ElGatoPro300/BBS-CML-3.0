package mchorse.bbs_mod.utils.keyframes.curves;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.utils.interps.Interpolation;
import mchorse.bbs_mod.utils.interps.Interpolations;

/** Optional curve for the segment leaving a keyframe, of all its value or of one component. */
public class KeyframeTimingCurve extends ValueGroup
{
    public final ValueBoolean enabled = new ValueBoolean("enabled", false);
    public final ValueBoolean absolute = new ValueBoolean("absolute", false);
    /** The heights of the handles are distances to the value of their own keyframe, so they follow it when it changes. */
    public final ValueBoolean offset = new ValueBoolean("offset", false);
    /** Without a curve, the component goes with {@link #interp} instead of the interpolation of the keyframe. */
    public final ValueBoolean override = new ValueBoolean("override", false);
    public final Interpolation interp = new Interpolation("interp", Interpolations.MAP);
    public final ValueBoolean linked = new ValueBoolean("linked", false);
    public final ValueFloat x1 = new ValueFloat("x1", 0.25F, 0F, 1F);
    public final ValueFloat y1 = new ValueFloat("y1", 0.1F, -Float.MAX_VALUE, Float.MAX_VALUE);
    public final ValueFloat x2 = new ValueFloat("x2", 0.25F, 0F, 1F);
    public final ValueFloat y2 = new ValueFloat("y2", 1F, -Float.MAX_VALUE, Float.MAX_VALUE);

    private static double finite(double value, double fallback, double min, double max)
    {
        return Double.isFinite(value) ? Math.max(min, Math.min(max, value)) : fallback;
    }

    private static double cubic(double a, double b, double t)
    {
        double u = 1D - t;

        return 3D * u * u * t * a + 3D * u * t * t * b + t * t * t;
    }

    public KeyframeTimingCurve(String id)
    {
        super(id);

        this.add(this.enabled);
        this.add(this.absolute);
        this.add(this.offset);
        this.add(this.override);
        this.add(this.interp);
        this.add(this.linked);
        this.add(this.x1);
        this.add(this.y1);
        this.add(this.x2);
        this.add(this.y2);
    }

    public void setHandle(int handle, float x, float y)
    {
        if (handle == 0)
        {
            this.x1.set(x);
            this.y1.set(y);

            if (this.linked.get())
            {
                this.x2.set(1F - this.x1.get());
                this.y2.set(1F - this.y1.get());
            }
        }
        else
        {
            this.x2.set(x);
            this.y2.set(y);

            if (this.linked.get())
            {
                this.x1.set(1F - this.x2.get());
                this.y1.set(1F - this.y2.get());
            }
        }
    }

    public void preset(float x1, float y1, float x2, float y2)
    {
        this.absolute.set(false);
        this.offset.set(false);
        this.linked.set(false);
        this.x1.set(x1);
        this.y1.set(y1);
        this.x2.set(x2);
        this.y2.set(y2);
        this.enabled.set(true);
    }

    /** Sets a curve whose handles are at these fractions of the segment, and at these distances to the values of its ends. */
    public void setOffset(float x1, float y1, float x2, float y2)
    {
        this.preset(x1, y1, x2, y2);
        this.offset.set(true);
    }

    @Override
    public void fromData(BaseType data)
    {
        super.fromData(data);

        boolean free = this.absolute.get() || this.offset.get();

        this.x1.set((float) finite(this.x1.get(), 0.25D, 0D, 1D));
        this.x2.set((float) finite(this.x2.get(), 0.25D, 0D, 1D));
        this.y1.set((float) finite(this.y1.get(), 0.1D, free ? -Float.MAX_VALUE : -2D, free ? Float.MAX_VALUE : 3D));
        this.y2.set((float) finite(this.y2.get(), 1D, free ? -Float.MAX_VALUE : -2D, free ? Float.MAX_VALUE : 3D));
    }

    public double sample(double x)
    {
        return cubic(finite(this.y1.get(), 0.1D, -2D, 3D), finite(this.y2.get(), 1D, -2D, 3D), this.parameter(x));
    }

    public double value(double start, double end, double x)
    {
        if (!this.absolute.get() && !this.offset.get()) return start + (end - start) * this.sample(x);

        double t = this.parameter(x);
        double u = 1D - t;
        double y1 = this.y1.get() + (this.offset.get() ? start : 0D);
        double y2 = this.y2.get() + (this.offset.get() ? end : 0D);

        return u * u * u * start + 3D * u * u * t * y1
            + 3D * u * t * t * y2 + t * t * t * end;
    }

    private double parameter(double x)
    {
        if (x <= 0D) return 0D;
        if (x >= 1D) return 1D;
        if (!Double.isFinite(x)) return 0D;

        double a = finite(this.x1.get(), 0.25D, 0D, 1D);
        double b = finite(this.x2.get(), 0.25D, 0D, 1D);
        double low = 0D;
        double high = 1D;

        /* Bisection remains stable for flat tangents and reversed control points. */
        for (int i = 0; i < 28; i++)
        {
            double t = (low + high) * 0.5D;

            if (cubic(a, b, t) < x) low = t;
            else high = t;
        }

        return (low + high) * 0.5D;
    }
}
