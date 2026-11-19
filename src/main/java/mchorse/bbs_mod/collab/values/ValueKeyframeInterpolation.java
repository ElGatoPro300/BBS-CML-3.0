package mchorse.bbs_mod.collab.values;

import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure domain setting storing an index into {@link Interpolations#MAP} for default
 * keyframe interpolation selection.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public class ValueKeyframeInterpolation extends ValueInt
{
    public static List<IInterp> interpolations()
    {
        return new ArrayList<>(Interpolations.MAP.values());
    }

    public static IInterp interpolationAt(int index)
    {
        List<IInterp> list = interpolations();

        return index >= 0 && index < list.size() ? list.get(index) : Interpolations.LINEAR;
    }

    public static int indexOf(IInterp interp)
    {
        int index = interpolations().indexOf(interp);

        return Math.max(0, index);
    }

    public ValueKeyframeInterpolation(String id, int defaultValue)
    {
        super(id, defaultValue);
    }

    public IInterp getInterpolation()
    {
        return interpolationAt(this.get());
    }
}
