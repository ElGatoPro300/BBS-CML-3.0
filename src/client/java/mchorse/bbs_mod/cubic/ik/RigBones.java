package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The bones to move a face or a chain with: one the eyes look at, one for each eye, one for the rest of the face, and the points of the curve of a chain. A
 * model asks for them in its config: {@code ik_looks} is the list of its eyes and {@code ik_curves} has how many points the chain that ends
 * in each bone gets.
 */
public final class RigBones
{
    public static final String LOOKS_KEY = "ik_looks";
    public static final String CURVES_KEY = "ik_curves";
    public static final String LOOK = "controller_look";
    public static final String FACE = "controller_face";
    public static final int MAX_POINTS = 16;
    /** A chain shorter than this has nothing to curve. */
    public static final int MIN_CHAIN = 3;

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

    /** @param index from 1; the last one is where the chain ends */
    public static String getPoint(String tip, int index)
    {
        return "curve_" + tip + "_" + index;
    }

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

    /** The bones of the chain that ends in one, from the root: up to where the model branches. */
    public static List<ModelGroup> getChain(ModelGroup tip)
    {
        List<ModelGroup> chain = new ArrayList<>();
        ModelGroup bone = tip;

        chain.add(bone);

        while (bone.parent != null && bone.parent.children.stream().filter((child) -> !child.limbPart).count() == 1)
        {
            bone = bone.parent;
            chain.add(0, bone);
        }

        return chain;
    }

    /** Adds the bones a model does not have. Only for a model nobody draws yet: its bones get other indices. */
    public static void create(Model model, Collection<String> eyes, Map<String, Integer> curves)
    {
        addControls(model, eyes.stream().map(model::getGroup).filter((eye) -> eye != null).toList());

        for (Map.Entry<String, Integer> curve : curves.entrySet())
        {
            ModelGroup tip = model.getGroup(curve.getKey());
            List<ModelGroup> chain = tip == null ? List.of() : getChain(tip);

            if (chain.size() >= MIN_CHAIN && curve.getValue() > 0)
            {
                addPoints(model, chain, Math.min(curve.getValue(), MAX_POINTS));
            }
        }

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

    /** The points go over the chain as it is, all as far from each other, so nothing moves until one of them does. */
    private static void addPoints(Model model, List<ModelGroup> chain, int count)
    {
        List<Vector3f> joints = chain.stream().map(RigBones::getPlace).toList();
        ModelGroup parent = chain.get(0).parent;
        String tip = chain.get(chain.size() - 1).id;
        float length = 0F;

        for (int i = 1; i < joints.size(); i++)
        {
            length += joints.get(i).distance(joints.get(i - 1));
        }

        for (int i = 1; i <= count; i++)
        {
            addBone(model, parent, getPoint(tip, i), getPlaceAlong(joints, length * i / count));
        }

        /* Where the back of the first bone looks: anything at a side of the chain does */
        Vector3f way = new Vector3f(joints.get(joints.size() - 1)).sub(joints.get(0));
        Vector3f side = way.lengthSquared() == 0F ? new Vector3f(0F, 1F, 0F) : new Vector3f().setComponent(new Vector3f(way).absolute().minComponent(), 1F);

        if (way.lengthSquared() > 0F)
        {
            way.normalize();
            side.fma(-side.dot(way), way).normalize();
        }

        addBone(model, parent, IKBones.getPole(tip), side.mul(MathUtils.clamp(length / 2F, 0.25F, 1F)).add(joints.get(0)));
    }

    private static Vector3f getPlaceAlong(List<Vector3f> joints, float distance)
    {
        for (int i = 1; i < joints.size(); i++)
        {
            float bone = joints.get(i).distance(joints.get(i - 1));

            if (bone > 0F && distance <= bone)
            {
                return new Vector3f(joints.get(i - 1)).lerp(joints.get(i), distance / bone);
            }

            distance -= bone;
        }

        return new Vector3f(joints.get(joints.size() - 1));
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
