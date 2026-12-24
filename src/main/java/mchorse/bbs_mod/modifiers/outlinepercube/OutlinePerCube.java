package mchorse.bbs_mod.modifiers.outlinepercube;

/**
 * What an outline goes around, for the Outline (Geometry) and the Visual outline: one keyed number from only the form to every cube of it. In
 * between, the lines over the form itself (the inner lines) have that opacity. Zero-UI.
 */
public final class OutlinePerCube
{
    /** The id of the parameter. Its first key holds: see {@code ModifierKeyframePaths#isHeldChoicePath}. */
    public static final String PARAM = "per_cube";
    /** The two ends: only around the form, and around every cube. */
    public static final float AROUND_FORM = 0F;
    public static final float AROUND_CUBES = 1F;
    /** What a new value between the two ends starts at. */
    public static final float DEFAULT_MIX = 0.5F;

    /** Closer than this to an end, the value is that end: a fade that ends costs what its mode alone does. */
    private static final float SNAP = 0.002F;

    private OutlinePerCube()
    {}

    /** @return the value in its range (a non-finite one is around the form), as one of the two ends when it is almost that */
    public static float snap(float value)
    {
        if (!Float.isFinite(value) || value < SNAP)
        {
            return AROUND_FORM;
        }

        return value > AROUND_CUBES - SNAP ? AROUND_CUBES : value;
    }

    /** @return whether a value is one between the two ends */
    public static boolean isMixed(float value)
    {
        float snapped = snap(value);

        return snapped > AROUND_FORM && snapped < AROUND_CUBES;
    }
}
