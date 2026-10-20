package mchorse.bbs_mod.modifiers.trail;

import java.util.List;

/**
 * Name of a per-limb variable of a Trail copy:
 * {@code limb.<bone>.transform.<kind>_<axis>} (formula {@code var.limb.<bone>...}).
 * Kinds are translate, rotate (degrees) and scale; axes x, y and z. The bone
 * is read from the end of the id, so bone names with dots work. Zero-UI.
 */
public final class TrailLimbVariable
{
    public static final String PREFIX = "limb.";
    public static final List<String> KINDS = List.of("translate", "rotate", "scale");
    public static final List<String> AXES = List.of("x", "y", "z");

    private static final String MIDDLE = ".transform.";

    /** @param kindIndex index in {@link #KINDS}; @param axisIndex 0..2 for x, y, z */
    public record Parsed(String bone, int kindIndex, int axisIndex)
    {
        public String kind()
        {
            return KINDS.get(this.kindIndex);
        }

        public String id()
        {
            return TrailLimbVariable.id(this.bone, this.kindIndex, this.axisIndex);
        }
    }

    private TrailLimbVariable()
    {
    }

    public static String id(String bone, int kindIndex, int axisIndex)
    {
        return PREFIX + bone + MIDDLE + KINDS.get(kindIndex) + "_" + AXES.get(axisIndex);
    }

    /** Value when no rule touches it: 0 for translate and rotate, 1 for scale. */
    public static double defaultValue(int kindIndex)
    {
        return KINDS.get(kindIndex).equals("scale") ? 1D : 0D;
    }

    /** @return the parts of the id, or {@code null} when it is not a limb variable */
    public static Parsed parse(String id)
    {
        if (id == null || !id.startsWith(PREFIX))
        {
            return null;
        }

        int middle = id.lastIndexOf(MIDDLE);

        if (middle <= PREFIX.length())
        {
            return null;
        }

        String tail = id.substring(middle + MIDDLE.length());
        int underscore = tail.lastIndexOf('_');

        if (underscore <= 0)
        {
            return null;
        }

        int kind = KINDS.indexOf(tail.substring(0, underscore));
        int axis = AXES.indexOf(tail.substring(underscore + 1));

        if (kind < 0 || axis < 0)
        {
            return null;
        }

        return new Parsed(id.substring(PREFIX.length(), middle), kind, axis);
    }

    public static boolean isLimbId(String id)
    {
        return parse(id) != null;
    }
}
