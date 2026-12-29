package mchorse.bbs_mod.film.converter.domain.mineimator;

import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.InterpContext;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.curves.KeyframeTimingCurve;

import com.google.gson.JsonObject;

import java.util.HashMap;
import java.util.Map;

/**
 * How a keyframe goes to the next one. The curves are the ones of this mod with the same name, also for {@code elastic}
 * and {@code bounce}, which are not the same: a bounce has more hits here and the way in between can be far. This way they
 * stay editable, and what is evaluated is what is played.
 *
 * @param curve {@code null} for a bezier
 * @param points the two handles of a bezier (x, y, x, y), or {@code null}
 */
public record MineimatorEasing(IInterp curve, float[] points)
{
    public static final MineimatorEasing LINEAR = new MineimatorEasing(Interpolations.LINEAR, null);

    /** What Mine-imator overshoots more in {@code easeinoutback}. */
    private static final double BACK_INOUT = 1.70158D * 0.525D;
    private static final int STEPS = 40;
    private static final Map<String, IInterp> CURVES = new HashMap<>();

    static
    {
        String[][] families = {
            {"quad", "quad"}, {"cubic", "cubic"}, {"quart", "quart"}, {"quint", "quint"}, {"sine", "sine"}, {"expo", "exp"},
            {"circ", "circle"}, {"elastic", "elastic"}, {"back", "back"}, {"bounce", "bounce"}
        };

        CURVES.put("instant", Interpolations.CONST);

        for (String[] family : families)
        {
            CURVES.put("easein" + family[0], Interpolations.MAP.get(family[1] + "_in"));
            CURVES.put("easeout" + family[0], Interpolations.MAP.get(family[1] + "_out"));
            CURVES.put("easeinout" + family[0], Interpolations.MAP.get(family[1] + "_inout"));
        }
    }

    /** A name that is not known is linear, as in Mine-imator. */
    public static MineimatorEasing of(String name, float[] points)
    {
        return name.equals("bezier") ? new MineimatorEasing(null, points) : new MineimatorEasing(CURVES.getOrDefault(name, Interpolations.LINEAR), null);
    }

    /** How a keyframe goes to the next one, or the nearest that Mine-imator has to it. */
    public static MineimatorEasing of(Keyframe<?> keyframe)
    {
        KeyframeTimingCurve timing = keyframe.curves.findTiming();

        if (timing != null && timing.enabled.get())
        {
            return new MineimatorEasing(null, new float[] {timing.x1.get(), timing.y1.get(), timing.x2.get(), timing.y2.get()});
        }

        IInterp curve = keyframe.getInterpolation().getInterp();

        return CURVES.containsValue(curve) ? new MineimatorEasing(curve, null) : LINEAR;
    }

    /** Writes it to the values of a keyframe. */
    void write(JsonObject values)
    {
        if (this.points != null)
        {
            values.addProperty("TRANSITION", "bezier");
            values.addProperty("EASE_IN_X", MineimatorFramesWriter.number(this.points[0]));
            values.addProperty("EASE_IN_Y", MineimatorFramesWriter.number(this.points[1]));
            values.addProperty("EASE_OUT_X", MineimatorFramesWriter.number(this.points[2]));
            values.addProperty("EASE_OUT_Y", MineimatorFramesWriter.number(this.points[3]));

            return;
        }

        String name = "linear";

        for (Map.Entry<String, IInterp> entry : CURVES.entrySet())
        {
            name = entry.getValue() == this.curve ? entry.getKey() : name;
        }

        values.addProperty("TRANSITION", name);
    }

    boolean isInstant()
    {
        return this.curve == Interpolations.CONST;
    }

    /** The part of the way (0 to 1, and out of it for some curves) at a part of the time. */
    public double at(double x)
    {
        if (x <= 0D)
        {
            return 0D;
        }

        if (x >= 1D)
        {
            return 1D;
        }

        return this.points == null ? this.curve.interpolate(new InterpContext().set(0D, 1D, x).extra(this.getOvershoot(), 0D, 0D, 0D)) : this.bezier(x);
    }

    private double getOvershoot()
    {
        return this.curve == Interpolations.BACK_INOUT ? BACK_INOUT : 0D;
    }

    private double bezier(double x)
    {
        double low = 0D;
        double high = 1D;

        for (int i = 0; i < STEPS; i++)
        {
            double middle = (low + high) / 2D;

            if (cubic(this.points[0], this.points[2], middle) < x)
            {
                low = middle;
            }
            else
            {
                high = middle;
            }
        }

        return cubic(this.points[1], this.points[3], (low + high) / 2D);
    }

    private static double cubic(double first, double second, double t)
    {
        double left = 1D - t;

        return 3D * left * left * t * first + 3D * left * t * t * second + t * t * t;
    }

    public void apply(Keyframe<?> keyframe)
    {
        if (this.points == null)
        {
            keyframe.getInterpolation().setInterp(this.curve);
            keyframe.getInterpolation().setV1(this.getOvershoot());

            return;
        }

        keyframe.getInterpolation().setInterp(Interpolations.LINEAR);
        keyframe.curves.getOrCreateTiming().preset(this.points[0], this.points[1], this.points[2], this.points[3]);
    }
}
