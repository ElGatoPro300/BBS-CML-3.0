import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.PoseTarget;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.overlay.OverlayMath;
import mchorse.bbs_mod.modifiers.overlay.OverlayPoseModifier;
import mchorse.bbs_mod.modifiers.overlay.OverlayPoseTracks;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleHost;
import mchorse.bbs_mod.modifiers.types.variables.RuleMode;
import mchorse.bbs_mod.modifiers.types.variables.VariableRule;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;
import mchorse.bbs_mod.utils.interps.Lerps;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Checks the Pose Overlay: its maths is the one of the overlay tracks of a replay (compared with a literal copy of the code that
 * lived in the model renderer), the weight scales it, and at the pose walk the Form scope, the Limb scope, the base track of the
 * form, the track of each bone, the intensity and the values of a rule decide what is added to which bone.
 */
public class OverlayPoseCheck
{
    private static final float EPSILON = 1.0E-4F;

    private static int failures;

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    private static boolean near(float a, float b)
    {
        return Math.abs(a - b) < EPSILON;
    }

    /** The code of {@code ModelFormRenderer#applyPose} and its appearance step before it moved to {@link OverlayMath}. */
    private static void legacy(Pose targetPose, Pose pose)
    {
        for (Map.Entry<String, PoseTransform> entry : pose.transforms.entrySet())
        {
            PoseTransform poseTransform = targetPose.get(entry.getKey());
            PoseTransform value = entry.getValue();

            if (value.texture != null) poseTransform.copyTexture(value);

            if (value.fix != 0)
            {
                poseTransform.translate.lerp(value.translate, value.fix);
                poseTransform.scale.lerp(value.scale, value.fix);
                poseTransform.lerpRotation(value, value.fix);
            }
            else
            {
                poseTransform.translate.add(value.translate);
                poseTransform.scale.add(value.scale).sub(1, 1, 1);
                poseTransform.addRotation(value);
            }

            if (value.fix != 0)
            {
                poseTransform.color.r = Lerps.lerp(poseTransform.color.r, value.color.r, value.fix);
                poseTransform.color.g = Lerps.lerp(poseTransform.color.g, value.color.g, value.fix);
                poseTransform.color.b = Lerps.lerp(poseTransform.color.b, value.color.b, value.fix);
                poseTransform.color.a = Lerps.lerp(poseTransform.color.a, value.color.a, value.fix);
                poseTransform.lighting = Lerps.lerp(poseTransform.lighting, value.lighting, value.fix);
                poseTransform.noshadingOpacity = value.fix >= 0.5F ? value.noshadingOpacity : poseTransform.noshadingOpacity;
                poseTransform.armorOpacity = value.fix >= 0.5F ? value.armorOpacity : poseTransform.armorOpacity;
            }
            else
            {
                poseTransform.color.mul(value.color);
                poseTransform.lighting += value.lighting;
                poseTransform.noshadingOpacity |= value.noshadingOpacity;
                poseTransform.armorOpacity |= value.armorOpacity;
            }
        }
    }

    private static Pose basePose()
    {
        Pose pose = new Pose();

        pose.get("head").translate.set(1F, 2F, 3F);
        pose.get("head").scale.set(2F, 2F, 2F);
        pose.get("head").rotate.set(0.1F, 0.2F, 0.3F);
        pose.get("head").color.set(0.5F, 0.5F, 1F, 1F);
        pose.get("head").lighting = 0.25F;
        pose.get("arm").translate.set(-1F, 0F, 0F);

        return pose;
    }

    private static Pose overlayPose(float fix)
    {
        Pose overlay = new Pose();
        PoseTransform head = overlay.get("head");

        head.translate.set(0.5F, 0F, 1F);
        head.scale.set(1.5F, 1F, 0.5F);
        head.rotate.set(0.2F, 0F, 0F);
        head.color.set(1F, 0.5F, 1F, 0.5F);
        head.lighting = 0.5F;
        head.fix = fix;
        head.noshadingOpacity = true;
        overlay.get("tail").translate.set(0F, 4F, 0F);
        overlay.get("tail").armorOpacity = true;

        return overlay;
    }

    private static boolean same(PoseTransform a, PoseTransform b)
    {
        return a.translate.equals(b.translate, EPSILON) && a.scale.equals(b.scale, EPSILON) && a.rotate.equals(b.rotate, EPSILON)
            && a.rotate2.equals(b.rotate2, EPSILON) && a.pivot.equals(b.pivot, EPSILON)
            && near(a.color.r, b.color.r) && near(a.color.g, b.color.g) && near(a.color.b, b.color.b) && near(a.color.a, b.color.a)
            && near(a.lighting, b.lighting) && a.noshadingOpacity == b.noshadingOpacity && a.armorOpacity == b.armorOpacity;
    }

    private static void checkMaths()
    {
        for (float fix : new float[] {0F, 0.5F, 1F})
        {
            Pose expected = basePose();
            Pose actual = basePose();

            legacy(expected, overlayPose(fix));
            OverlayMath.addPose(actual, overlayPose(fix));

            check(same(expected.get("head"), actual.get("head")) && same(expected.get("tail"), actual.get("tail")), "the shared maths gives what the model renderer gave (fix " + fix + ")");
        }

        /* The weight scales the overlay of a bone; 0 changes nothing, 1 is the whole overlay */
        for (float fix : new float[] {0F, 0.4F})
        {
            Pose none = basePose();
            Pose full = basePose();
            Pose whole = basePose();

            OverlayMath.addBone(none.get("head"), overlayPose(fix).get("head"), 0F);
            OverlayMath.addBone(full.get("head"), overlayPose(fix).get("head"), 1F);
            legacy(whole, overlayPose(fix));

            check(same(none.get("head"), basePose().get("head")), "weight 0 changes nothing (fix " + fix + ")");
            check(same(full.get("head"), whole.get("head")), "weight 1 is the whole overlay (fix " + fix + ")");
        }

        Pose half = basePose();

        OverlayMath.addBone(half.get("head"), overlayPose(0F).get("head"), 0.5F);

        PoseTransform head = half.get("head");

        check(near(head.translate.x, 1.25F) && near(head.translate.z, 3.5F), "half of a translation");
        check(near(head.scale.x, 2.25F) && near(head.scale.z, 1.75F), "half of the scale it adds (+0.5 of 1.5, -0.25 of 0.5)");
        check(near(head.rotate.x, 0.2F), "half of a rotation (0.1 + 0.1)");
        check(near(head.color.a, 0.75F), "half of a colour that halves the alpha");
        check(near(head.lighting, 0.5F), "half of the lighting it adds (0.25 + 0.25)");
        check(head.noshadingOpacity, "a flag joins from half on");

        Pose pivoted = basePose();
        PoseTransform spin = new PoseTransform();

        spin.pivot.set(0F, 2F, 0F);
        OverlayMath.addBone(pivoted.get("head"), spin, 1F);
        check(near(pivoted.get("head").pivot.y, 2F), "the pivot of a bone adds");
        OverlayMath.addBone(pivoted.get("arm"), spin, 0.5F);
        check(near(pivoted.get("arm").pivot.y, 1F), "half of a pivot");

        Pose quarter = basePose();

        OverlayMath.addBone(quarter.get("head"), overlayPose(0F).get("head"), 0.25F);
        check(!quarter.get("head").noshadingOpacity, "a flag does not join under half");
    }

    private static OverlayPoseModifier overlay()
    {
        return new OverlayPoseModifier();
    }

    private static void key(ModifierKeyframeMaps maps, OverlayPoseModifier overlay, String limbPath, float tick, Object value)
    {
        String id = overlay.instanceId.get();
        ModifierKeyframeBank bank = maps.getActiveBank(id);
        KeyframeChannel channel = maps.getOrCreate(OverlayPoseTracks.pathOf(id, bank, limbPath), OverlayPoseTracks.factoryOf(limbPath));

        channel.insert(tick, value);
    }

    private static PoseTransform track(float x, float y, float z)
    {
        PoseTransform transform = new PoseTransform();

        transform.translate.set(x, y, z);

        return transform;
    }

    private static Pose walk(OverlayPoseModifier overlay, ModifierKeyframeMaps maps, String prefix)
    {
        Pose pose = new Pose();

        pose.get("head");
        pose.get("arm");
        overlay.applyPose(
            new PoseTarget(null, null, pose, null, null, prefix, ""),
            new ModifierEnv(0F, ModifierKeyframeContext.FILM_REPLAY, maps, InstanceContext.ROOT)
        );

        return pose;
    }

    private static void checkWalk()
    {
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        OverlayPoseModifier form = overlay();

        key(maps, form, "limb/head", 0F, track(2F, 0F, 0F));

        Pose pose = walk(form, maps, "");

        check(near(pose.get("head").translate.x, 2F) && near(pose.get("arm").translate.x, 0F), "form scope: the track of a bone is added to that bone only");
        check(near(walk(form, maps, "bp/a/").get("head").translate.x, 0F), "form scope belongs to the owner form (a nested form is left alone)");
        check(near(walk(overlay(), new ModifierKeyframeMaps("modifier_keyframes"), "").get("head").translate.x, 0F), "an overlay with no keys changes nothing");
        check(walk(form, null, "").get("head").translate.x == 0F, "without keys of a host there is nothing to add");

        /* The base track is a whole pose added to all its bones */
        OverlayPoseModifier base = overlay();
        Pose lifted = new Pose();

        lifted.get("head").translate.set(0F, 1F, 0F);
        lifted.get("arm").translate.set(0F, 3F, 0F);
        key(maps, base, "self", 0F, lifted);
        key(maps, base, "limb/arm", 0F, track(0F, 0.5F, 0F));

        pose = walk(base, maps, "");

        check(near(pose.get("head").translate.y, 1F) && near(pose.get("arm").translate.y, 3.5F), "the base track adds its pose to every bone, then the track of a bone adds on top");

        /* The envelope scales it all */
        base.envelope.set(0.5F);
        pose = walk(base, maps, "");
        check(near(pose.get("head").translate.y, 0.5F) && near(pose.get("arm").translate.y, 1.75F), "the envelope scales the base and the bones");

        base.envelope.set(0F);
        check(near(walk(base, maps, "").get("head").translate.y, 0F), "envelope 0 adds nothing");
        base.envelope.set(1F);

        base.muted.set(true);
        check(near(walk(base, maps, "").get("head").translate.y, 0F), "a muted overlay adds nothing");
        base.muted.set(false);

        /* Limb scope: only what is ticked, the base apart from the bones */
        OverlayPoseModifier limb = overlay();

        limb.targetFilter.scope.set(ModifierScope.LIMB.id);
        key(maps, limb, "self", 0F, lifted);
        key(maps, limb, "limb/head", 0F, track(2F, 0F, 0F));
        key(maps, limb, "limb/arm", 0F, track(0F, 0F, 7F));

        check(near(walk(limb, maps, "").get("head").translate.x, 0F), "limb scope with nothing ticked adds nothing");

        limb.targetFilter.targets.set(Set.of("limb/head"));
        pose = walk(limb, maps, "");
        check(near(pose.get("head").translate.x, 2F) && near(pose.get("arm").translate.z, 0F) && near(pose.get("head").translate.y, 0F), "limb scope: only the ticked bone, and not the base");

        limb.targetFilter.targets.set(Set.of("self"));
        pose = walk(limb, maps, "");
        check(near(pose.get("head").translate.y, 1F) && near(pose.get("arm").translate.y, 3F) && near(pose.get("head").translate.x, 0F), "limb scope: the base ticked adds the whole pose and no bone track");

        limb.targetFilter.targets.set(Set.of("bp/a/limb/head"));
        check(near(walk(limb, maps, "").get("head").translate.x, 0F), "a bone of another form is not the bone of this one");

        OverlayPoseModifier nested = overlay();

        nested.targetFilter.scope.set(ModifierScope.LIMB.id);
        key(maps, nested, "bp/a/limb/head", 0F, track(9F, 0F, 0F));
        nested.targetFilter.targets.set(Set.of("bp/a/limb/head"));
        check(near(walk(nested, maps, "bp/a/").get("head").translate.x, 9F) && near(walk(nested, maps, "").get("head").translate.x, 0F), "limb scope reaches the bones of a nested form through its chain");

        /* A key in time: halfway between two keys */
        OverlayPoseModifier timed = overlay();

        key(maps, timed, "limb/head", 0F, track(0F, 0F, 0F));
        key(maps, timed, "limb/head", 10F, track(10F, 0F, 0F));

        Pose halfway = new Pose();

        halfway.get("head");
        timed.applyPose(new PoseTarget(null, null, halfway, null, null, "", ""), new ModifierEnv(5F, ModifierKeyframeContext.FILM_REPLAY, maps, InstanceContext.ROOT));
        check(near(halfway.get("head").translate.x, 5F), "the track is read at the tick the walk gives it");
    }

    private static void checkRules()
    {
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        OverlayPoseModifier overlay = overlay();
        VariablesModifier variables = new VariablesModifier();
        VariableRule rule = new VariableRule("rule");

        key(maps, overlay, "limb/head", 0F, track(2F, 0F, 0F));
        rule.targetModifier.set(overlay.instanceId.get());
        rule.targetParam.set("limb.head.translate_y");
        rule.mode.set(RuleMode.EVERY_N.id);
        rule.n.set(1);
        rule.value.set(4F);
        variables.rules.addRule(rule);

        ModifierRuleHost.prepareAtPresent(maps, ModifierKeyframeContext.FILM_REPLAY, 0F, List.of(overlay, variables), InstanceContext.ROOT);

        Pose pose = new Pose();

        pose.get("head");
        pose.get("arm");
        overlay.applyPose(new PoseTarget(null, null, pose, null, null, "", ""), new ModifierEnv(0F, ModifierKeyframeContext.FILM_REPLAY, maps, InstanceContext.ROOT));

        check(near(pose.get("head").translate.y, 4F) && near(pose.get("head").translate.x, 2F), "a rule on a channel of a bone replaces that channel and leaves the rest of the track");
        check(near(pose.get("arm").translate.y, 0F), "the rule does not reach the other bones");

        /* A rule on a bone that has no track still moves it */
        rule.targetParam.set("limb.arm.rotate_x");
        rule.value.set(90F);
        ModifierRuleHost.prepareAtPresent(maps, ModifierKeyframeContext.FILM_REPLAY, 0F, List.of(overlay, variables), InstanceContext.ROOT);

        Pose second = new Pose();

        second.get("head");
        second.get("arm");
        overlay.applyPose(new PoseTarget(null, null, second, null, null, "", ""), new ModifierEnv(0F, ModifierKeyframeContext.FILM_REPLAY, maps, InstanceContext.ROOT));
        check(near(second.get("arm").rotate.x, (float) Math.PI / 2F), "a rule on a bone without a track adds its rotation (degrees)");
    }

    public static void main(String[] args)
    {
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);

        check(ModifierRegistry.INSTANCE.get(Link.bbs("overlay_pose")) != null, "the type is registered");

        checkMaths();
        checkWalk();
        checkRules();

        check(OverlayPoseTracks.isBase("self") && OverlayPoseTracks.isBase("bp/a/self") && !OverlayPoseTracks.isBase("limb/head"), "the base track is the self target");
        check(ModifierKeyframePaths.isPoseTrackPath(ModifierKeyframePaths.poseTrackPath("i", ModifierKeyframeBank.COMPACT, "limb/head"))
            && ModifierKeyframePaths.extractPoseTrackTarget(ModifierKeyframePaths.poseTrackPath("i", ModifierKeyframeBank.COMPACT, "bp/a/limb/head")).equals("bp/a/limb/head")
            && !ModifierKeyframePaths.isFloatCompanionPath(ModifierKeyframePaths.poseTrackPath("i", ModifierKeyframeBank.COMPACT, "limb/head")),
            "a pose track path is told apart from the float companions");

        if (failures > 0)
        {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }

        System.out.println("OverlayPoseCheck ok");
    }
}
