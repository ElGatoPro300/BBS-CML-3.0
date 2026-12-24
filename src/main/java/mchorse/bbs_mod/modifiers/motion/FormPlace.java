package mchorse.bbs_mod.modifiers.motion;

import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

/**
 * Where a form and its bones were at one moment, next to what the form hangs from. It is read and never changed. Zero-UI.
 *
 * @param own   from the root of the form to what it hangs from (for the form of an actor, to the actor)
 * @param rest  from what hangs from no bone to the root of the form
 * @param bones from each bone to the root of the form
 * @param holds the same for what hangs from a bone, only when it is not the bone itself (a limb that bends)
 */
public record FormPlace(Matrix4f own, Matrix4f rest, Map<String, Matrix4f> bones, Map<String, Matrix4f> holds)
{
    /** A form that adds nothing to what it hangs from. */
    public static final FormPlace NEUTRAL = new FormPlace(new Matrix4f(), new Matrix4f(), Map.of(), Map.of());

    static FormPlace blend(FormPlace a, FormPlace b, double t)
    {
        return new FormPlace(blend(a.own, b.own, t), blend(a.rest, b.rest, t), blend(a.bones, b.bones, t), blend(a.holds, b.holds, t));
    }

    /**
     * Each point goes straight from one place to the other. Between two recorded frames there is no difference, and between two holds of a Step
     * Interpolation it is the way that is wanted.
     */
    static Matrix4f blend(Matrix4f a, Matrix4f b, double t)
    {
        return a == b ? a : new Matrix4f(a).lerp(b, (float) t);
    }

    private static Map<String, Matrix4f> blend(Map<String, Matrix4f> a, Map<String, Matrix4f> b, double t)
    {
        if (a.isEmpty() || a == b)
        {
            return a;
        }

        Map<String, Matrix4f> blended = new HashMap<>();

        a.forEach((bone, matrix) -> blended.put(bone, b.containsKey(bone) ? blend(matrix, b.get(bone), t) : matrix));

        return blended;
    }

    /** From what hangs from a bone to the root of the form; one the form does not have holds nothing apart. */
    public Matrix4f hold(String bone)
    {
        Matrix4f hold = this.holds.get(bone);

        return hold != null ? hold : this.bones.getOrDefault(bone, this.rest);
    }
}
