import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableFamily;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableRegistry;
import mchorse.bbs_mod.modifiers.instances.LimbVariableId;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.trail.TrailLimbVariable;
import mchorse.bbs_mod.modifiers.trail.TrailModifierType;
import mchorse.bbs_mod.modifiers.trail.TrailVariables;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifierType;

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
        check(shake.getVariableFamilies().isEmpty(), "the Shake has no family yet");
        check(registry.findVariable(trail, "limb.Head.transform.scale_y") == TrailVariables.SCALE_Y, "findVariable reads a family variable");
        check(registry.findVariable(trail, "opacity") == TrailVariables.OPACITY, "findVariable reads a plain variable");
        check(registry.findVariable(shake, "limb.Head.phase") == null, "the Shake has no per-limb variable yet");
        check(registry.find(trail, "limb.Head.transform.scale_y") == null, "find stays exact");

        ExposedVariable amount = registry.findVariable(shake, "amount");

        check(amount != null && amount.defaultValue() == 0D, "the Shake's plain variable");

        System.out.println(failures == 0 ? "OK" : failures + " failure(s)");

        if (failures != 0)
        {
            System.exit(1);
        }
    }
}
