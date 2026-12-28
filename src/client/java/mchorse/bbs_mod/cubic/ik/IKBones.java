package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.cubic.bend.BoneBend;
import mchorse.bbs_mod.cubic.bend.BoneBends;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.CubicRenderer.PivotFrame;
import mchorse.bbs_mod.cubic.render.ModelPivotFrames;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The bones an IK chain needs besides the limb: its end, what it reaches for and where its joint points to. They have the names
 * of the ones of the player models. A model without them can ask for them with {@code ik_bones} in its config, the list of the limbs
 * that get them.
 */
public final class IKBones
{
    public static final String KEY = "ik_bones";

    private static final float PIXELS = 16F;
    private static final Pattern CAMEL = Pattern.compile("(?<=[a-z])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])");
    /** A name that has an arm or a leg as a word of its own, also with its side in front ("leftarm"). */
    private static final Pattern LIMB = Pattern.compile("(^|[^a-z])(left|right|l|r)?(arm|leg|brazo|pierna)([^a-z]|$)");

    private IKBones()
    {}

    public static String getEnd(String limb)
    {
        return limb + "_end";
    }

    public static String getController(String limb)
    {
        return "controller_" + limb;
    }

    public static String getPole(String limb)
    {
        return "pole_" + limb;
    }

    /** Whether a bone with this bend has a joint the IK can fold. A joint at the pivot turns the whole limb: there is nothing to fold. */
    public static boolean isLimb(ModelGroup group, BoneBend bend)
    {
        return bend != null && !group.limbPart && bend.offset != 0F && BendLimbSolver.getFold(bend) >= 0;
    }

    /** Whether the name of a bone says it is an arm or a leg, and not something that hangs from one. */
    public static boolean isArmOrLeg(ModelGroup group)
    {
        for (ModelGroup parent = group.parent; parent != null; parent = parent.parent)
        {
            if (hasLimbName(parent))
            {
                return false;
            }
        }

        return hasLimbName(group);
    }

    private static boolean hasLimbName(ModelGroup group)
    {
        return LIMB.matcher(CAMEL.matcher(group.id).replaceAll(" ").toLowerCase(Locale.ROOT)).find();
    }

    /**
     * Adds the bones that these limbs do not have, where the limb is at rest. Only for a model nobody draws yet: its bones get other
     * indices.
     */
    public static void create(Model model, Collection<String> ids)
    {
        List<ModelGroup> limbs = new ArrayList<>();
        Set<String> wanted = new HashSet<>();

        for (ModelGroup group : model.getOrderedGroups())
        {
            if (ids.contains(group.id) && isLimb(group, group.joint) && addEnd(model, group))
            {
                limbs.add(group);
                wanted.add(group.id);
                wanted.add(getEnd(group.id));
            }
        }

        if (limbs.isEmpty())
        {
            return;
        }

        Map<String, PivotFrame> frames = new HashMap<>();

        model.initialize();
        model.resetPose();
        ModelPivotFrames.collect(model, wanted, frames);

        for (ModelGroup limb : limbs)
        {
            addControls(model, limb, frames);
        }

        model.initialize();
        model.resetPose();
    }

    /** @return whether the limb has an end of its own now */
    private static boolean addEnd(Model model, ModelGroup limb)
    {
        ModelGroup end = model.getGroup(getEnd(limb.id));

        if (end == null)
        {
            Vector3f place = new Vector3f().setComponent(limb.joint.axis, BoneBends.getEnd(limb, limb.joint));

            limb.children.add(createBone(getEnd(limb.id), limb.joint.frame.transform(place).add(limb.initial.pivot)));

            return true;
        }

        return end.parent == limb;
    }

    private static void addControls(Model model, ModelGroup limb, Map<String, PivotFrame> frames)
    {
        PivotFrame frame = frames.get(limb.id);
        PivotFrame end = frames.get(getEnd(limb.id));

        if (frame == null || end == null)
        {
            return;
        }

        ModelGroup controller = model.getGroup(getController(limb.id));

        if (controller == null)
        {
            /* At the root, so it stays when the body moves */
            controller = createBone(getController(limb.id), new Vector3f(end.position()).mul(PIXELS));
            model.topGroups.add(controller);
        }

        if (model.getGroup(getPole(limb.id)) == null)
        {
            Vector3f joint = BendLimbApplier.getJoint(model, List.of(limb.id, getEnd(limb.id)), frames);

            if (joint != null)
            {
                Vector3f side = BendLimbApplier.createSolver(limb, model.getGroup(getEnd(limb.id))).getSide(limb.joint.rest.get(BendLimbSolver.getFold(limb.joint)));
                float away = end.position().distance(frame.position());

                controller.children.add(createBone(getPole(limb.id), frame.worldRotation().transform(side).mul(away).add(joint).mul(PIXELS)));
            }
        }
    }

    private static ModelGroup createBone(String id, Vector3f place)
    {
        ModelGroup bone = new ModelGroup(id);

        bone.initial.translate.set(place);
        bone.initial.pivot.set(place);

        return bone;
    }
}
