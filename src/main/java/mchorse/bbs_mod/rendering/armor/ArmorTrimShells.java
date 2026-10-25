package mchorse.bbs_mod.rendering.armor;

/**
 * The two shells an armor trim is drawn in. The trim shares its model part
 * with the armor, so drawing it at scale 1 z-fights with the armor and one
 * outward scale alone hides the trim on the inner faces. Pure Java; the
 * armor renderer reads these and never repeats the numbers.
 */
public final class ArmorTrimShells
{
    /** Outward shell: clears the coplanar z-fight with the armor in the world and in film cameras. */
    public static final float OUTER_SCALE = 1.005F;
    /** Inward shell: shows the trim on the inner faces of the armor. */
    public static final float INNER_SCALE = 0.995F;

    private static final float[] SCALES = {OUTER_SCALE, INNER_SCALE};

    private ArmorTrimShells()
    {}

    /** The scales a trim is drawn at, in draw order. */
    public static float[] scales()
    {
        return SCALES.clone();
    }
}
