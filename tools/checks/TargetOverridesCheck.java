import mchorse.bbs_mod.modifiers.keyframes.ModifierComponentMaskWeights;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierPerTargetTracks;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeWeights;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.ModifierTargetOverrides;
import mchorse.bbs_mod.modifiers.overrides.OverrideOp;

import java.util.List;

/**
 * Checks that the values a modifier reads per target (the extra of a parameter on a limb or on a Replay binding, the scope
 * weights, the weights of a binding and the component mask) go through the rules of the host: the keyed value is the base,
 * Set replaces it and Add changes it, weights are clamped to 0..1 once a rule touches them, another instance is not
 * affected, and without rules the value is the one the keyframes gave.
 */
public class TargetOverridesCheck
{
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
        return Math.abs(a - b) < 1.0E-5F;
    }

    public static void main(String[] args)
    {
        ModifierKeyframeContext context = ModifierKeyframeContext.FILM_REPLAY;
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        ModifierOverrides rules = new ModifierOverrides();

        /* Without rules the keyed value goes through untouched */
        check(near(ModifierPerTargetTracks.resolveLimb(context, maps, "i1", "phase", "limb/Head", 0F), 0F), "limb extra without rules");
        check(near(ModifierScopeWeights.resolveForm(context, maps, "i1", 0F, null), 1F), "form weight without rules");

        maps.setEvaluationOverrides(rules);

        check(near(ModifierPerTargetTracks.resolveLimb(context, maps, "i1", "phase", "limb/Head", 0F), 0F), "limb extra with an empty host");
        check(near(ModifierTargetOverrides.applyChannelWeight(maps, "i1", "b1", "x", 1.5F), 1.5F), "a weight is not clamped without rules");

        /* Extra of a parameter on a limb */
        rules.add("i1", "limb.Head.phase", OverrideOp.SET, 2D);

        check(near(ModifierPerTargetTracks.resolveLimb(context, maps, "i1", "phase", "limb/Head", 0F), 2F), "limb extra: Set replaces the keyed value");

        rules.add("i1", "limb.Head.phase", OverrideOp.ADD, 1D);

        check(near(ModifierPerTargetTracks.resolveLimb(context, maps, "i1", "phase", "limb/Head", 0F), 3F), "limb extra: Add on top of Set");
        check(near(ModifierPerTargetTracks.resolveLimb(context, maps, "i1", "phase", "limb/Arm", 0F), 0F), "another limb is not affected");
        check(near(ModifierPerTargetTracks.resolveLimb(context, maps, "i2", "phase", "limb/Head", 0F), 0F), "another instance is not affected");
        check(near(ModifierPerTargetTracks.resolveLimb(context, maps, "i1", "speed", "limb/Head", 0F), 0F), "another parameter is not affected");
        check(near(ModifierPerTargetTracks.resolveLimb(context, maps, "i1", "phase", "bp/p1/limb/Head", 0F), 0F), "the same bone of a body part is not affected");

        rules.add("i1", "bp.p1.limb.Head.phase", OverrideOp.SET, 4D);
        rules.add("i1", "limb.self.phase", OverrideOp.SET, 5D);

        check(near(ModifierPerTargetTracks.resolveLimb(context, maps, "i1", "phase", "bp/p1/limb/Head", 0F), 4F), "a bone of a body part has its own id");
        check(near(ModifierPerTargetTracks.resolveLimb(context, maps, "i1", "phase", "self", 0F), 5F), "the base of the form");
        check(ModifierTargetOverrides.limbId("bp/p1/limb/Head", "phase").equals("bp.p1.limb.Head.phase"), "limb id from a path");
        check(ModifierTargetOverrides.limbId("nonsense", "phase") == null, "no id for a bad path");

        /* Extra of a parameter on a Replay binding */
        rules.add("i1", "binding.b1.phase", OverrideOp.SET, 6D);
        rules.add("i1", "binding.b1.bone.Arm.phase", OverrideOp.SET, 7D);

        check(near(ModifierPerTargetTracks.resolveBinding(context, maps, "i1", "phase", "b1", 0F), 6F), "binding extra");
        check(near(ModifierPerTargetTracks.resolveBindingBone(context, maps, "i1", "phase", "b1", "Arm", 0F), 7F), "binding bone extra");
        check(near(ModifierPerTargetTracks.resolvePoseBoneExtra(context, maps, "i1", "phase", "b1", "Arm", 0F), 13F), "pose bone extra adds both");

        /* Scope weights and their clamp */
        rules.add("i1", "weight.form", OverrideOp.SET, 0.25D);

        check(near(ModifierScopeWeights.resolveForm(context, maps, "i1", 0F, null), 0.25F), "form weight: Set");

        rules.add("i1", "weight.limb", OverrideOp.SET, 5D);
        rules.add("i1", "weight.replay", OverrideOp.ADD, -3D);

        check(near(ModifierScopeWeights.resolveLimb(context, maps, "i1", 0F, null), 1F), "limb weight is clamped to 1");
        check(near(ModifierScopeWeights.resolveReplay(context, maps, "i1", 0F, null), 0F), "replay weight is clamped to 0");
        check(near(ModifierScopeWeights.resolveForm(context, maps, "i2", 0F, null), 1F), "the weight of another instance");

        /* Weights of a binding and the component mask */
        rules.add("i1", "binding.b1.weight.channel.x", OverrideOp.SET, 0.5D);
        rules.add("i1", "binding.b1.weight.bone.Arm", OverrideOp.SET, 2D);
        rules.add("i1", "binding.b1.weight.mask." + ModifierTransformComponent.ALL_IDS.get(0), OverrideOp.SET, 0.75D);

        check(near(ModifierTargetOverrides.applyChannelWeight(maps, "i1", "b1", "x", 1F), 0.5F), "channel weight");
        check(near(ModifierTargetOverrides.applyChannelWeight(maps, "i1", "b1", "y", 1F), 1F), "another channel is not affected");
        check(near(ModifierTargetOverrides.applyBoneWeight(maps, "i1", "b1", "Arm", 1F), 1F), "bone weight is clamped");
        check(near(ModifierTargetOverrides.applyMaskWeight(maps, "i1", "b1", ModifierTransformComponent.ALL_IDS.get(0), 1F), 0.75F), "mask weight of a binding");

        String component = ModifierTransformComponent.ALL_IDS.get(1);

        check(near(ModifierComponentMaskWeights.resolve(context, maps, "i1", component, 0F, null, List.of()), 0F), "component mask without rules");

        rules.add("i1", "mask." + component, OverrideOp.SET, 1D);

        check(near(ModifierComponentMaskWeights.resolve(context, maps, "i1", component, 0F, null, List.of()), 1F), "component mask: Set");

        /* A host without maps or rules keeps the keyed value */
        check(near(ModifierTargetOverrides.applyLimb(null, "i1", "limb/Head", "phase", 1.5F), 1.5F), "no maps");
        maps.setEvaluationOverrides(null);
        check(near(ModifierPerTargetTracks.resolveLimb(context, maps, "i1", "phase", "limb/Head", 0F), 0F), "no rules on the host");

        System.out.println(failures == 0 ? "OK" : failures + " failure(s)");

        if (failures != 0)
        {
            System.exit(1);
        }
    }
}
