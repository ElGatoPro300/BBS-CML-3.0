package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Collection;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The bones to move a face with: one the eyes look at, one for each eye and one for the rest of the face. A model asks for them in its config:
 * {@code ik_looks} is the list of its eyes.
 */
public final class RigBones
{
    public static final String LOOKS_KEY = "ik_looks";
    public static final String LOOK = "controller_look";
    public static final String FACE = "controller_face";

    private static final float PIXELS = 16F;
    /** How far in front of the eyes they look, and how far to the side of them the control of the face is, in pixels. */
    private static final float AHEAD = 16F;
    private static final float ASIDE = 8F;
    /** The same for the control of each eye: between the eye and the control of the face. */
    private static final float EYE_ASIDE = 4F;
    private static final float SAME = 0.05F;
    private static final Pattern EYE = Pattern.compile("pupil|iris", Pattern.CASE_INSENSITIVE);

    private RigBones()
    {}

    /** The two eyes of a model known by their names: the pair nearest to the root of pupils, or irises, at the same distance of the middle. */
    public static List<String> findEyes(Model model)
    {
        List<String> eyes = List.of();
        int depth = Integer.MAX_VALUE;

        for (ModelGroup group : model.getOrderedGroups())
        {
            int above = 0;
            boolean named = EYE.matcher(group.id).find();

            for (ModelGroup parent = group.parent; parent != null; parent = parent.parent)
            {
                above += 1;
                named |= EYE.matcher(parent.id).find();
            }

            if (named && above < depth)
            {
                for (ModelGroup other : group.parent == null ? model.topGroups : group.parent.children)
                {
                    if (other != group && isMirror(group.initial.pivot, other.initial.pivot))
                    {
                        eyes = List.of(group.id, other.id);
                        depth = above;
                    }
                }
            }
        }

        return eyes;
    }

    private static boolean isMirror(Vector3f a, Vector3f b)
    {
        return Math.abs(a.x) > SAME && Math.abs(a.x + b.x) < SAME && Math.abs(a.y - b.y) < SAME && Math.abs(a.z - b.z) < SAME;
    }

    /** Adds the bones a model does not have. Only for a model nobody draws yet: its bones get other indices. */
    public static void create(Model model, Collection<String> eyes)
    {
        addControls(model, eyes.stream().map(model::getGroup).filter((eye) -> eye != null).toList());

        model.initialize();
        model.resetPose();
    }

    private static void addControls(Model model, List<ModelGroup> eyes)
    {
        if (eyes.isEmpty())
        {
            return;
        }

        ModelGroup parent = eyes.get(0).parent;
        Vector3f center = new Vector3f();
        float side = 0F;

        for (ModelGroup eye : eyes)
        {
            Vector3f place = getPlace(eye);

            center.add(place.div(eyes.size(), new Vector3f()));
            side = Math.max(side, place.x);

            while (parent != null && !isAbove(parent, eye))
            {
                parent = parent.parent;
            }
        }

        addBone(model, parent, LOOK, new Vector3f(center).sub(0F, 0F, AHEAD / PIXELS));
        addBone(model, parent, FACE, new Vector3f(side + ASIDE / PIXELS, center.y, center.z));

        for (ModelGroup eye : eyes)
        {
            float x = getPlace(eye).x;

            if (Math.abs(x) >= SAME)
            {
                addBone(model, parent, IKBones.getController(eye.id), new Vector3f(x + Math.signum(x) * EYE_ASIDE / PIXELS, center.y, center.z));
            }
        }
    }

    private static boolean isAbove(ModelGroup parent, ModelGroup bone)
    {
        for (ModelGroup above = bone.parent; above != null; above = above.parent)
        {
            if (above == parent)
            {
                return true;
            }
        }

        return false;
    }

    private static Vector3f getPlace(ModelGroup bone)
    {
        return bone.createRestMatrix().getTranslation(new Vector3f());
    }

    /** @param place where it is in the model at rest, in blocks */
    private static void addBone(Model model, ModelGroup parent, String id, Vector3f place)
    {
        if (model.getGroup(id) != null)
        {
            return;
        }

        ModelGroup bone = new ModelGroup(id);

        if (parent == null)
        {
            model.topGroups.add(bone);
        }
        else
        {
            bone.parent = parent;
            parent.children.add(bone);

            Matrix4f space = parent.createRestSpace();
            Matrix4f bend = bone.createParentBendMatrix(false);

            (bend == null ? space : space.mul(bend)).invert().transformPosition(place);
        }

        bone.initial.translate.set(place).mul(PIXELS);
        bone.initial.pivot.set(bone.initial.translate);
    }
}
