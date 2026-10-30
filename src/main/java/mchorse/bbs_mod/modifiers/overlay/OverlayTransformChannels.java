package mchorse.bbs_mod.modifiers.overlay;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The values of an Overlay Transform: the five groups of the transform of a form (translate, rotate, second rotation, scale
 * and pivot) with one id per axis. They are the keyed parameters of the modifier, in this order, and the order the maths of
 * {@link OverlayMath} reads them in. Rotations are in degrees, like in the transform editor; the scale is the value of an
 * overlay track, so 1 changes nothing and what is above or below it is added to the scale of the form.
 */
public final class OverlayTransformChannels
{
    public static final List<String> TRANSLATE = axes("translate");
    public static final List<String> ROTATE = axes("rotate");
    public static final List<String> ROTATE2 = axes("rotate2");
    public static final List<String> SCALE = axes("scale");
    public static final List<String> PIVOT = axes("pivot");

    /** Every id, in the order the maths reads them: translate, rotate, rotate2, scale, pivot. */
    public static final List<String> ALL = all();

    public static final int TRANSLATE_AT = 0;
    public static final int ROTATE_AT = 3;
    public static final int ROTATE2_AT = 6;
    public static final int SCALE_AT = 9;
    public static final int PIVOT_AT = 12;

    private OverlayTransformChannels()
    {
    }

    /** The value that changes nothing: 1 for the scale, 0 for the rest. */
    public static float defaultOf(String id)
    {
        return id.startsWith("scale_") ? 1F : 0F;
    }

    private static List<String> axes(String kind)
    {
        return List.of(kind + "_x", kind + "_y", kind + "_z");
    }

    private static List<String> all()
    {
        List<String> all = new ArrayList<>();

        all.addAll(TRANSLATE);
        all.addAll(ROTATE);
        all.addAll(ROTATE2);
        all.addAll(SCALE);
        all.addAll(PIVOT);

        return Collections.unmodifiableList(all);
    }
}
