package mchorse.bbs_mod.modifiers.motion;

import org.joml.Matrix4f;

import java.util.AbstractMap;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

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
    /** The bones between two moments. Each one is worked out when it is asked for, as what hangs from a bone only needs that one. */
    private static final class Between extends AbstractMap<String, Matrix4f>
    {
        private final Map<String, Matrix4f> from;
        private final Map<String, Matrix4f> to;
        private final float part;
        private final Map<String, Matrix4f> known = new HashMap<>();

        private Between(Map<String, Matrix4f> from, Map<String, Matrix4f> to, float part)
        {
            this.from = from;
            this.to = to;
            this.part = part;
        }

        @Override
        public Matrix4f get(Object bone)
        {
            Matrix4f known = this.known.get(bone);

            if (known != null)
            {
                return known;
            }

            Matrix4f from = this.from.get(bone);

            if (from == null)
            {
                return null;
            }

            Matrix4f to = this.to.get(bone);
            Matrix4f between = to == null ? from : MotionBlend.between(from, to, this.part);

            this.known.put((String) bone, between);

            return between;
        }

        @Override
        public boolean containsKey(Object bone)
        {
            return this.from.containsKey(bone);
        }

        @Override
        public int size()
        {
            return this.from.size();
        }

        @Override
        public Set<String> keySet()
        {
            return this.from.keySet();
        }

        @Override
        public Set<Entry<String, Matrix4f>> entrySet()
        {
            this.from.keySet().forEach(this::get);

            return Collections.unmodifiableMap(this.known).entrySet();
        }
    }

    /** A form that adds nothing to what it hangs from. */
    public static final FormPlace NEUTRAL = new FormPlace(new Matrix4f(), new Matrix4f(), Map.of(), Map.of());

    /** How much the form or the bone that turned the most did, in radians. */
    static double turned(FormPlace a, FormPlace b)
    {
        double most = MotionBlend.turned(a.own, b.own);

        for (Map.Entry<String, Matrix4f> bone : b.bones.entrySet())
        {
            Matrix4f before = a.bones.get(bone.getKey());

            most = before == null ? most : Math.max(most, MotionBlend.turned(before, bone.getValue()));
        }

        return most;
    }

    static FormPlace blend(FormPlace a, FormPlace b, double t)
    {
        return new FormPlace(MotionBlend.between(a.own, b.own, (float) t), MotionBlend.between(a.rest, b.rest, (float) t), blend(a.bones, b.bones, t), blend(a.holds, b.holds, t));
    }

    private static Map<String, Matrix4f> blend(Map<String, Matrix4f> a, Map<String, Matrix4f> b, double t)
    {
        return a.isEmpty() || a == b ? a : new Between(a, b, (float) t);
    }

    /** From what hangs from a bone to the root of the form; one the form does not have holds nothing apart. */
    public Matrix4f hold(String bone)
    {
        Matrix4f hold = this.holds.get(bone);

        return hold != null ? hold : this.bones.getOrDefault(bone, this.rest);
    }
}
