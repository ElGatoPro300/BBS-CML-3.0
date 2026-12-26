package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.LimbVariableId;

import java.util.List;

/**
 * Name of a per-limb variable of a Trail copy:
 * {@code limb.<bone>.transform.<kind>_<axis>} (formula {@code var.limb.<bone>...}).
 * Kinds are translate, rotate (degrees) and scale; axes x, y and z. It is the
 * {@link TrailVariables#LIMB} family read through {@link LimbVariableId}, so bone names
 * with dots work. A body-part chain in front of it says which
 * form the bone is of, and {@code self} is the base transform of that form. Zero-UI.
 */
public final class TrailLimbVariable
{
    public static final String PREFIX = LimbVariableId.LIMB;
    public static final List<String> KINDS = List.of("translate", "rotate", "scale");
    public static final List<String> AXES = List.of("x", "y", "z");

    private static final String PARAM = "transform.";
    private static final List<String> PARAMS = TrailVariables.LIMB.paramIds();

    /** @param chain the body parts down to the form of the bone, by their uid; @param kindIndex index in {@link #KINDS}; @param axisIndex 0..2 for x, y, z */
    public record Parsed(List<String> chain, String bone, int kindIndex, int axisIndex)
    {
        public String kind()
        {
            return KINDS.get(this.kindIndex);
        }

        public String id()
        {
            return TrailLimbVariable.id(this.chain, this.bone, this.kindIndex, this.axisIndex);
        }
    }

    private TrailLimbVariable()
    {
    }

    public static String id(String bone, int kindIndex, int axisIndex)
    {
        return id(List.of(), bone, kindIndex, axisIndex);
    }

    public static String id(List<String> chain, String bone, int kindIndex, int axisIndex)
    {
        return LimbVariableId.id(chain, bone, PARAM + KINDS.get(kindIndex) + "_" + AXES.get(axisIndex));
    }

    /** Value when no rule touches it: 0 for translate and rotate, 1 for scale. */
    public static double defaultValue(int kindIndex)
    {
        ExposedVariable variable = TrailVariables.LIMB.params().get(kindIndex * AXES.size());

        return variable.defaultValue();
    }

    /** @return the parts of the id, or {@code null} when it is not a limb variable */
    public static Parsed parse(String id)
    {
        LimbVariableId parsed = LimbVariableId.parse(id, PARAMS);

        if (parsed == null)
        {
            return null;
        }

        String tail = parsed.param().substring(PARAM.length());
        int underscore = tail.lastIndexOf('_');
        int kind = KINDS.indexOf(tail.substring(0, underscore));
        int axis = AXES.indexOf(tail.substring(underscore + 1));

        return new Parsed(parsed.chain(), parsed.bone(), kind, axis);
    }

    public static boolean isLimbId(String id)
    {
        return parse(id) != null;
    }
}
