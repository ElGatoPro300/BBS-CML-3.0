import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.PoseTarget;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.overlay.OverlayMath;
import mchorse.bbs_mod.modifiers.overlay.OverlayTransformChannels;
import mchorse.bbs_mod.modifiers.overlay.OverlayTransformModifier;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.Set;

/**
 * Checks the maths of the Transform Overlay and what it does at the targets of the pose walk: it adds as the overlay tracks of
 * a form do, an overlay at its neutral values changes nothing, the weight and the envelope scale it, and the scope, the
 * switches and the targets decide whether it applies.
 */
public class OverlayTransformCheck
{
    private static final float EPSILON = 1.0E-5F;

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

    public static void main(String[] args)
    {
        checkMaths();
        checkWalk();

        if (failures > 0)
        {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }

        System.out.println("OverlayTransformCheck ok");
    }

    private static float[] neutral()
    {
        float[] channels = new float[OverlayTransformChannels.ALL.size()];

        for (int i = 0; i < channels.length; i++)
        {
            channels[i] = OverlayTransformChannels.defaultOf(OverlayTransformChannels.ALL.get(i));
        }

        return channels;
    }

    private static void checkMaths()
    {
        /* What the overlay tracks did before the helper existed: translate and pivot add, the scale adds what is above or below 1 */
        Transform base = new Transform();
        Transform overlay = new Transform();

        base.translate.set(1F, 2F, 3F);
        base.scale.set(2F, 2F, 2F);
        base.rotate.set(0.1F, 0.2F, 0.3F);
        overlay.translate.set(0.5F, 0.5F, 0.5F);
        overlay.scale.set(1.5F, 1F, 0.5F);
        overlay.rotate.set(0.1F, 0.1F, 0.1F);
        overlay.pivot.set(1F, 0F, 0F);

        Transform expected = new Transform();

        expected.copy(base);
        expected.translate.add(overlay.translate);
        expected.scale.add(overlay.scale).sub(1, 1, 1);
        expected.addRotation(overlay);
        expected.pivot.add(overlay.pivot);
        OverlayMath.add(base, overlay);

        check(base.translate.equals(expected.translate, EPSILON), "add: translate adds");
        check(base.scale.equals(expected.scale, EPSILON), "add: scale adds what is above or below 1");
        check(near(base.scale.x, 2.5F) && near(base.scale.y, 2F) && near(base.scale.z, 1.5F), "add: scale 2 + (1.5 - 1) = 2.5, 2 + 0, 2 - 0.5");
        check(base.rotate.equals(expected.rotate, EPSILON), "add: rotation adds");
        check(base.pivot.equals(expected.pivot, EPSILON), "add: pivot adds");

        /* The neutral values change nothing, whatever the weight */
        for (float weight : new float[] {0F, 0.5F, 1F})
        {
            Transform target = new Transform();
            Transform before = new Transform();

            target.translate.set(1F, 2F, 3F);
            target.scale.set(3F, 3F, 3F);
            before.copy(target);
            OverlayMath.add(target, neutral(), weight);

            check(target.translate.equals(before.translate, EPSILON) && target.scale.equals(before.scale, EPSILON)
                && target.rotate.equals(before.rotate, EPSILON) && target.pivot.equals(before.pivot, EPSILON),
                "neutral values change nothing at weight " + weight);
        }

        /* Rotations are in degrees, and the weight scales every group */
        float[] values = neutral();

        values[OverlayTransformChannels.TRANSLATE_AT] = 4F;
        values[OverlayTransformChannels.ROTATE_AT + 1] = 90F;
        values[OverlayTransformChannels.ROTATE2_AT + 2] = 180F;
        values[OverlayTransformChannels.SCALE_AT] = 3F;
        values[OverlayTransformChannels.PIVOT_AT + 1] = 2F;

        Transform full = new Transform();
        Transform half = new Transform();

        OverlayMath.add(full, values, 1F);
        OverlayMath.add(half, values, 0.5F);

        check(near(full.translate.x, 4F) && near(half.translate.x, 2F), "translate: the weight scales it");
        check(near(full.rotate.y, (float) Math.PI / 2F) && near(half.rotate.y, (float) Math.PI / 4F), "rotate: degrees to radians, scaled by the weight");
        check(near(full.rotate2.z, (float) Math.PI) && near(half.rotate2.z, (float) Math.PI / 2F), "rotate 2: degrees to radians, scaled by the weight");
        check(near(full.scale.x, 3F) && near(half.scale.x, 2F) && near(half.scale.y, 1F), "scale: 3 adds 2, half of it adds 1");
        check(near(full.pivot.y, 2F) && near(half.pivot.y, 1F), "pivot: the weight scales it");
    }

    private static OverlayTransformModifier overlay(float translateX)
    {
        OverlayTransformModifier overlay = new OverlayTransformModifier();

        overlay.channel("translate_x").set(translateX);

        return overlay;
    }

    private static float walk(OverlayTransformModifier overlay)
    {
        Transform transform = new Transform();

        overlay.applyPose(
            new PoseTarget(null, transform, null, null, null, "", ""),
            new ModifierEnv(0F, ModifierKeyframeContext.FORM_DEFAULTS, null, InstanceContext.ROOT)
        );

        return transform.translate.x;
    }

    private static void checkWalk()
    {
        check(near(walk(overlay(2F)), 2F), "form scope: the overlay adds to the transform of the form");

        OverlayTransformModifier half = overlay(2F);

        half.envelope.set(0.5F);
        check(near(walk(half), 1F), "envelope 0.5 adds half");

        OverlayTransformModifier zero = overlay(2F);

        zero.envelope.set(0F);
        check(near(walk(zero), 0F), "envelope 0 adds nothing");

        OverlayTransformModifier muted = overlay(2F);

        muted.muted.set(true);
        check(near(walk(muted), 0F), "a muted overlay adds nothing");

        OverlayTransformModifier disabled = overlay(2F);

        disabled.enabled.set(false);
        check(near(walk(disabled), 0F), "a disabled overlay adds nothing");

        OverlayTransformModifier neutral = new OverlayTransformModifier();

        check(near(walk(neutral), 0F), "a new overlay (neutral values) changes nothing");

        /* Limb scope: the self target decides */
        OverlayTransformModifier limb = overlay(2F);

        limb.targetFilter.scope.set(ModifierScope.LIMB.id);
        check(near(walk(limb), 0F), "limb scope without targets adds nothing");

        limb.targetFilter.targets.set(Set.of("self"));
        check(near(walk(limb), 2F), "limb scope with the self target adds to the base transform");

        limb.targetFilter.targets.set(Set.of("limb/head"));
        check(near(walk(limb), 0F), "limb scope: a bone is not reached (only base transforms are)");

        /* A nested host does not receive the form scope */
        OverlayTransformModifier nested = overlay(2F);
        Transform transform = new Transform();

        nested.applyPose(
            new PoseTarget(null, transform, null, null, null, "bp/p1/", "p1/"),
            new ModifierEnv(0F, ModifierKeyframeContext.FORM_DEFAULTS, null, InstanceContext.ROOT)
        );
        check(near(transform.translate.x, 0F), "form scope belongs to the owner form only");

        /* Two overlays add up */
        Transform both = new Transform();
        ModifierEnv env = new ModifierEnv(0F, ModifierKeyframeContext.FORM_DEFAULTS, null, InstanceContext.ROOT);
        PoseTarget target = new PoseTarget(null, both, null, null, null, "", "");

        overlay(2F).applyPose(target, env);
        overlay(3F).applyPose(target, env);
        check(near(both.translate.x, 5F), "two overlays add up");
    }
}
