import mchorse.bbs_mod.modifiers.instances.BindingVariableId;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableFamily;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableRegistry;
import mchorse.bbs_mod.modifiers.instances.LimbVariableId;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.modifiers.overrides.ModifierTargetOverrides;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.trail.TrailLimbVariable;
import mchorse.bbs_mod.modifiers.trail.TrailModifierType;
import mchorse.bbs_mod.modifiers.trail.TrailVariables;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifierType;
import mchorse.bbs_mod.modifiers.types.shake.ShakeVariables;
import mchorse.bbs_mod.modifiers.types.variables.ModifierBindingVariables;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleTargets;

import java.util.HashSet;
import java.util.List;

/**
 * Checks the per-limb variable ids: building and parsing with dotted bone names, parameter ids with dots, body-part
 * chains and the base-of-form pseudo-bone, the Trail ids as they were saved before the families, and the registry lookup.
 */
public class LimbVariableIdCheck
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

    private static int count(List<ModifierRuleTargets.Target> targets, String modifier, String param)
    {
        int count = 0;

        for (ModifierRuleTargets.Target target : targets)
        {
            if (target.modifierId().equals(modifier) && target.paramId().equals(param))
            {
                count++;
            }
        }

        return count;
    }

    public static void main(String[] args)
    {
        List<String> phase = List.of("phase");
        List<String> nested = List.of("translate_x", "transform.translate_x");

        LimbVariableId simple = LimbVariableId.parse("limb.Head.phase", phase);

        check(simple != null && simple.bone().equals("Head") && simple.param().equals("phase") && simple.chain().isEmpty(), "simple id");
        check(simple != null && simple.id().equals("limb.Head.phase"), "simple id round trip");
        check(LimbVariableId.id(List.of(), "Head", "phase").equals("limb.Head.phase"), "build a simple id");

        LimbVariableId dotted = LimbVariableId.parse("limb.arm.left.phase", phase);

        check(dotted != null && dotted.bone().equals("arm.left"), "a bone name with a dot");

        LimbVariableId longest = LimbVariableId.parse("limb.a.transform.translate_x", nested);

        check(longest != null && longest.bone().equals("a") && longest.param().equals("transform.translate_x"), "the longest parameter wins");

        LimbVariableId chained = LimbVariableId.parse("bp.p1a2b3c4d.bp.p99.limb.Head.phase", phase);

        check(chained != null && chained.chain().equals(List.of("p1a2b3c4d", "p99")) && chained.bone().equals("Head"), "a body-part chain");
        check(chained != null && chained.id().equals("bp.p1a2b3c4d.bp.p99.limb.Head.phase"), "chain round trip");

        LimbVariableId self = LimbVariableId.parse("limb.self.phase", phase);

        check(self != null && self.isSelf() && self.toTarget() != null && self.toTarget().isSelf(), "the base of the form");

        LimbTarget target = chained == null ? null : chained.toTarget();

        check(target != null && target.getBone().equals("Head") && target.getChain().equals(List.of("p1a2b3c4d", "p99")), "to a limb target");
        check(LimbVariableId.parse("limb.a/b.phase", phase).toTarget() == null, "a bone with a slash is not a target");

        check(LimbVariableId.parse(null, phase) == null, "null");
        check(LimbVariableId.parse("limb.phase", phase) == null, "no bone");
        check(LimbVariableId.parse("limb..phase", phase) == null, "empty bone");
        check(LimbVariableId.parse("limb.Head.speed", phase) == null, "unknown parameter");
        check(LimbVariableId.parse("bp.limb.Head.phase", phase) == null, "a chain without a limb");
        check(LimbVariableId.parse("Head.phase", phase) == null, "no prefix");
        check(LimbVariableId.parse("bp..limb.Head.phase", phase) == null, "empty uid");

        /* The Trail ids as they were saved before the families */
        check(TrailLimbVariable.id("Head", 1, 2).equals("limb.Head.transform.rotate_z"), "Trail id format");
        check(TrailLimbVariable.id("arm.left", 0, 0).equals("limb.arm.left.transform.translate_x"), "Trail id with a dotted bone");

        for (int kind = 0; kind < 3; kind++)
        {
            for (int axis = 0; axis < 3; axis++)
            {
                TrailLimbVariable.Parsed parsed = TrailLimbVariable.parse(TrailLimbVariable.id("a.b", kind, axis));

                check(parsed != null && parsed.bone().equals("a.b") && parsed.kindIndex() == kind && parsed.axisIndex() == axis, "Trail round trip " + kind + axis);
            }
        }

        TrailLimbVariable.Parsed old = TrailLimbVariable.parse("limb.Head.transform.scale_y");

        check(old != null && old.bone().equals("Head") && old.kindIndex() == 2 && old.axisIndex() == 1, "an old Trail id");
        check(TrailLimbVariable.parse("limb.Head.transform.pivot_x") == null, "pivot is not per limb");
        check(TrailLimbVariable.parse("limb.Head.transform.scale_w") == null, "unknown axis");
        check(TrailLimbVariable.parse("limb.Head.transform.skew_x") == null, "unknown kind");
        check(TrailLimbVariable.parse("limb.transform.scale_x") == null, "Trail id without a bone");
        check(TrailLimbVariable.parse("bp.p1.limb.Head.transform.scale_x") == null, "a chain is not a Trail variable");
        check(TrailLimbVariable.isLimbId("limb.self.transform.translate_x"), "self is a bone name for the Trail");
        check(TrailLimbVariable.defaultValue(0) == 0D && TrailLimbVariable.defaultValue(1) == 0D && TrailLimbVariable.defaultValue(2) == 1D, "Trail defaults");

        /* Family and registry */
        ExposedVariableFamily family = TrailVariables.LIMB;

        check(family.example().equals("limb.<bone>.transform.translate_x"), "family example");
        check(family.find("limb.Head.transform.rotate_x") == TrailVariables.ROTATE_X, "family finds its parameter");
        check(family.find("limb.Head.transform.pivot_x") == null, "family does not know the pivot");

        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);

        IModifierType trail = ModifierRegistry.INSTANCE.get(TrailModifierType.ID);
        IModifierType shake = ModifierRegistry.INSTANCE.get(ShakeModifierType.ID);
        ExposedVariableRegistry registry = ExposedVariableRegistry.INSTANCE;

        check(trail.getVariableFamilies().contains(family), "the Trail declares the family");
        check(shake.getVariableFamilies().size() == 1 && shake.getVariableFamilies().get(0) == ShakeVariables.LIMB, "the Shake declares the limb family");
        check(registry.findVariable(trail, "limb.Head.transform.scale_y") == TrailVariables.SCALE_Y, "findVariable reads a family variable");
        check(registry.findVariable(trail, "opacity") == TrailVariables.OPACITY, "findVariable reads a plain variable");
        check(registry.findVariable(shake, "limb.Head.phase") == ShakeVariables.LIMB_PHASE, "findVariable reads the Shake per-limb phase");
        check(registry.findVariable(shake, "limb.Head.speed") == null, "the Shake has no per-limb speed");
        check(registry.find(trail, "limb.Head.transform.scale_y") == null, "find stays exact");

        ExposedVariable amount = registry.findVariable(shake, "amount");

        check(amount != null && amount.defaultValue() == 0D, "the Shake's plain variable");

        /* Rule targets */
        Modifier shakeModifier = shake.create();
        Modifier trailModifier = trail.create();

        shakeModifier.instanceId.set("s1");
        trailModifier.instanceId.set("t1");

        List<Modifier> host = List.of(shakeModifier, trailModifier);
        List<ModifierRuleTargets.Target> targets = ModifierRuleTargets.list(host);

        check(count(targets, "s1", "amount") == 1, "a parameter that is also a variable is listed once");
        check(count(targets, "s1", "weight.form") == 1 && count(targets, "s1", "weight.limb") == 1 && count(targets, "s1", "weight.replay") == 1, "the scope weights are targets");
        check(count(targets, "s1", "mask.translate_x") == 1 && count(targets, "s1", "mask.pivot_z") == 1, "the component masks are targets");
        check(count(targets, "t1", "delay") == 1, "a variable that is also a parameter is listed once, even on a generator");
        check(count(targets, "t1", "min_opacity") == 1 && count(targets, "t1", "threshold.min_distance") == 1, "the Trail parameters and its instance variables are targets");
        check(ModifierRuleTargets.typeOfTarget(shakeModifier, "weight.form") == ValueType.FLOAT, "a weight is a number");

        ModifierRuleTargets.LimbMatch phaseMatch = ModifierRuleTargets.matchLimb(shakeModifier, "limb.Head.phase");

        check(phaseMatch != null && phaseMatch.id().bone().equals("Head") && phaseMatch.variable() == ShakeVariables.LIMB_PHASE, "a Shake limb phase is matched");
        check(ModifierRuleTargets.matchLimb(shakeModifier, "limb.Head.speed") == null, "a Shake has no limb speed");
        check(ModifierRuleTargets.matchLimb(trailModifier, "limb.Head.transform.rotate_x") != null, "a Trail limb transform is matched");
        check(ModifierRuleTargets.matchLimb(trailModifier, "limb.Head.phase") == null, "a Trail has no limb phase");
        check(ModifierRuleTargets.limbModifiers(host).size() == 2, "both types take per-limb variables");
        check(ModifierRuleTargets.isLimbTarget(host, "s1", "limb.Head.phase", List.of("Head")), "a limb target on a bone of the form");
        check(!ModifierRuleTargets.isLimbTarget(host, "s1", "limb.Head.phase", List.of("Arm")), "a limb target on a bone the form lost");
        check(ModifierRuleTargets.isLimbTarget(host, "s1", "bp.p1.limb.Head.phase", List.of()), "a body-part bone is not checked against the form");
        check(!ModifierRuleTargets.isLimbTarget(host, "gone", "limb.Head.phase", List.of("Head")), "a limb target on a modifier that left");

        /* Variables of a Replay binding */
        List<String> perTarget = List.of("phase");
        BindingVariableId extra = BindingVariableId.parse("binding.b-1.phase", perTarget);
        BindingVariableId boneExtra = BindingVariableId.parse("binding.b-1.bone.arm.left.phase", perTarget);
        BindingVariableId channel = BindingVariableId.parse("binding.b-1.weight.channel.shape_keys/smile", perTarget);
        BindingVariableId boneWeight = BindingVariableId.parse("binding.b-1.weight.bone.arm.left", perTarget);
        BindingVariableId mask = BindingVariableId.parse("binding.b-1.weight.mask.rotate_x", perTarget);

        check(extra != null && extra.kind() == BindingVariableId.Kind.EXTRA && extra.bindingId().equals("b-1") && extra.param().equals("phase"), "binding extra");
        check(boneExtra != null && boneExtra.kind() == BindingVariableId.Kind.BONE_EXTRA && boneExtra.leaf().equals("arm.left"), "binding bone extra with a dotted bone");
        check(channel != null && channel.kind() == BindingVariableId.Kind.CHANNEL_WEIGHT && channel.leaf().equals("shape_keys/smile"), "binding channel weight");
        check(boneWeight != null && boneWeight.kind() == BindingVariableId.Kind.BONE_WEIGHT && boneWeight.leaf().equals("arm.left"), "binding bone weight");
        check(mask != null && mask.kind() == BindingVariableId.Kind.MASK_WEIGHT && mask.leaf().equals("rotate_x"), "binding mask weight");

        for (BindingVariableId id : new BindingVariableId[] {extra, boneExtra, channel, boneWeight, mask})
        {
            check(id != null && BindingVariableId.parse(id.id(), perTarget).equals(id), "binding id round trip " + (id == null ? "?" : id.kind()));
        }

        check(extra != null && extra.id().equals(ModifierTargetOverrides.bindingId("b-1", "phase")), "the id is the one the runtime reads");
        check(BindingVariableId.parse("binding.b-1.speed", perTarget) == null, "binding: unknown parameter");
        check(BindingVariableId.parse("binding.b-1.bone.phase", perTarget) == null, "binding: no bone");
        check(BindingVariableId.parse("binding.b-1.weight.mask.", perTarget) == null, "binding: empty leaf");
        check(BindingVariableId.parse("binding.phase", perTarget) == null, "binding: no id");
        check(BindingVariableId.parse("limb.Head.phase", perTarget) == null, "binding: a limb id");

        ModifierReplayBinding pose = new ModifierReplayBinding();
        ModifierReplayBinding numeric = new ModifierReplayBinding();

        pose.bindingId.set("pose-1");
        pose.setKind(ModifierReplayBindingKind.POSE_TRACK);
        pose.bones.set(new HashSet<>(List.of("arm", "leg")));
        pose.channels.set(new HashSet<>(List.of("rotate_x", "rotate_y")));
        numeric.bindingId.set("num-1");
        numeric.channels.set(new HashSet<>(List.of("x")));
        shakeModifier.replayBindings.addBinding(pose);
        shakeModifier.replayBindings.addBinding(numeric);

        List<BindingVariableId> poseVariables = ModifierBindingVariables.of(shake, pose);
        List<BindingVariableId> numericVariables = ModifierBindingVariables.of(shake, numeric);

        check(poseVariables.contains(BindingVariableId.extra("pose-1", "phase")) && poseVariables.contains(BindingVariableId.boneExtra("pose-1", "arm", "phase")), "a pose binding: extras");
        check(poseVariables.contains(BindingVariableId.boneWeight("pose-1", "leg")) && poseVariables.contains(BindingVariableId.maskWeight("pose-1", "rotate_y")), "a pose binding: weights");
        check(!poseVariables.contains(BindingVariableId.maskWeight("pose-1", "scale_x")), "a pose binding: a component it did not select");
        check(numericVariables.contains(BindingVariableId.extra("num-1", "phase")) && numericVariables.contains(BindingVariableId.channelWeight("num-1", "x")), "a numeric binding");
        check(!numericVariables.contains(BindingVariableId.boneExtra("num-1", "arm", "phase")), "a numeric binding has no bones");
        check(ModifierRuleTargets.bindingModifiers(host).equals(List.of(shakeModifier)), "only the Shake has bindings");

        ModifierRuleTargets.BindingMatch bindingMatch = ModifierRuleTargets.matchBinding(shakeModifier, "binding.pose-1.bone.arm.phase");

        check(bindingMatch != null && bindingMatch.binding() == pose, "a binding variable is matched");
        check(ModifierRuleTargets.matchBinding(trailModifier, "binding.pose-1.phase") == null, "a Trail has no bindings");
        check(ModifierRuleTargets.isBindingTarget(host, "s1", "binding.pose-1.bone.arm.phase"), "a binding target that exists");
        check(!ModifierRuleTargets.isBindingTarget(host, "s1", "binding.pose-1.bone.head.phase"), "a binding target on a bone it dropped");
        check(!ModifierRuleTargets.isBindingTarget(host, "s1", "binding.gone.phase"), "a binding target on a binding that left");
        check(!ModifierRuleTargets.isBindingTarget(host, "s1", "binding.num-1.weight.channel.y"), "a binding target on a channel it did not select");

        System.out.println(failures == 0 ? "OK" : failures + " failure(s)");

        if (failures != 0)
        {
            System.exit(1);
        }
    }
}
