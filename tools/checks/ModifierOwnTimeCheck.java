import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableRegistry;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.ModifierOwnTime;
import mchorse.bbs_mod.modifiers.overrides.OverrideOp;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleTargets;
import mchorse.bbs_mod.resources.Link;

import java.util.List;

/**
 * Checks the time a rule can give a modifier (TM0): the helper with every operation, accumulation, "stop", the guards, and which
 * types list the universal {@code time} variable and rule target.
 */
public class ModifierOwnTimeCheck
{
    private static final String OWNER = "modifier-a";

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
        return Math.abs(a - b) < 1.0E-4F;
    }

    public static void main(String[] args)
    {
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);

        /* The default tick is kept without a rule on time */
        ModifierOverrides overrides = new ModifierOverrides();

        check(ModifierOwnTime.resolve(null, OWNER, 12F) == 12F, "no overrides: the default tick");
        check(ModifierOwnTime.resolve(overrides, OWNER, 12F) == 12F, "empty overrides: the default tick");
        check(ModifierOwnTime.resolve(overrides, null, 12F) == 12F, "no instance id: the default tick");

        overrides.add(OWNER, "amount", OverrideOp.SET, 99D);
        check(ModifierOwnTime.resolve(overrides, OWNER, 12F) == 12F, "a rule on another target does not move the time");

        overrides.add("modifier-b", ModifierOwnTime.ID, OverrideOp.SET, 99D);
        check(ModifierOwnTime.resolve(overrides, OWNER, 12F) == 12F, "a rule on the time of another modifier does not move this one");
        check(ModifierOwnTime.resolve(overrides, "modifier-b", 12F) == 99F, "the rule of that modifier does");

        /* Every operation */
        check(near(timeAfter(OverrideOp.SET, 40D, 12F), 40F), "set writes an absolute tick");
        check(near(timeAfter(OverrideOp.ADD, 5D, 12F), 17F), "add shifts the tick");
        check(near(timeAfter(OverrideOp.ADD, -20D, 12F), -8F), "add may go below zero (the track clamps to its first key)");
        check(near(timeAfter(OverrideOp.MIN, 8D, 12F), 8F), "min clamps from above");
        check(near(timeAfter(OverrideOp.MAX, 30D, 12F), 30F), "max clamps from below");
        check(near(timeAfter(OverrideOp.MULTIPLY, 0.5D, 12F), 6F), "multiply scales the absolute tick");
        check(near(timeAfter(OverrideOp.SET, -5D, 12F), -5F), "a negative tick is kept");

        /* Accumulation in order, and stop */
        ModifierOverrides several = new ModifierOverrides();

        several.add(OWNER, ModifierOwnTime.ID, OverrideOp.SET, 10D);
        several.add(OWNER, ModifierOwnTime.ID, OverrideOp.ADD, 5D);
        check(near(ModifierOwnTime.resolve(several, OWNER, 12F), 15F), "rules accumulate in order (set 10, add 5)");

        ModifierOverrides stopped = new ModifierOverrides();

        stopped.add(OWNER, ModifierOwnTime.ID, OverrideOp.SET, 10D);
        stopped.stop(OWNER, ModifierOwnTime.ID);
        check(!stopped.add(OWNER, ModifierOwnTime.ID, OverrideOp.ADD, 5D), "a stopped target ignores later rules");
        check(near(ModifierOwnTime.resolve(stopped, OWNER, 12F), 10F), "a stopped target keeps what was written");

        /* Guards */
        check(ModifierOwnTime.resolve(single(OverrideOp.SET, Double.NaN), OWNER, 12F) == 12F, "NaN falls back to the default tick");
        check(ModifierOwnTime.resolve(single(OverrideOp.ADD, Double.POSITIVE_INFINITY), OWNER, 12F) == 12F, "infinity falls back to the default tick");
        check(ModifierOwnTime.resolve(single(OverrideOp.SET, 1.0E300D), OWNER, 12F) == 12F, "a value beyond float range falls back to the default tick");

        /* The host form of the call reads the overrides left on the maps */
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("check");

        check(ModifierOwnTime.resolveHost(null, OWNER, 12F) == 12F, "host: no maps, the default tick");
        check(ModifierOwnTime.resolveHost(maps, OWNER, 12F) == 12F, "host: maps without overrides, the default tick");

        maps.setEvaluationOverrides(single(OverrideOp.SET, 3D));
        check(ModifierOwnTime.resolveHost(maps, OWNER, 12F) == 3F, "host: the overrides on the maps apply");

        /* Which types list it */
        Link trail = Link.create("bbs:trail");
        Link variables = Link.create("bbs:variables");
        int listed = 0;

        for (IModifierType type : ModifierRegistry.INSTANCE.all())
        {
            boolean reads = type.readsOwnTime();
            ExposedVariable found = ExposedVariableRegistry.INSTANCE.find(type, ModifierOwnTime.ID);
            Modifier modifier = type.create();
            boolean target = ModifierRuleTargets.list(List.of(modifier)).stream()
                .anyMatch((t) -> t.paramId().equals(ModifierOwnTime.ID) && t.modifierId().equals(modifier.instanceId.get()) && t.type() == ValueType.FLOAT && t.instance());

            check((found != null) == reads, type.getId() + ": the variable is listed exactly when the type reads its own time");
            check(!reads || (found != null && found.isWritable() && found.type() == ValueType.FLOAT), type.getId() + ": time is a writable float");
            check(target == reads, type.getId() + ": time is a rule target exactly when the type reads its own time");
            check(type.getAnimatableParams().stream().noneMatch((id) -> id.equals(ModifierOwnTime.ID)), type.getId() + ": time is not also a keyed parameter");

            if (reads)
            {
                listed++;
            }
        }

        check(ModifierRegistry.INSTANCE.get(trail) != null && !ModifierRegistry.INSTANCE.get(trail).readsOwnTime(), "the Trail does not read its own time");
        check(ModifierRegistry.INSTANCE.get(variables) != null && !ModifierRegistry.INSTANCE.get(variables).readsOwnTime(), "the Variables modifier does not read its own time");
        check(listed >= 3, "the other built-in types list it (" + listed + ")");

        /* A type that declares its own variable with that id keeps its own */
        IModifierType own = new OwnTimeType();
        List<ExposedVariable> all = ExposedVariableRegistry.INSTANCE.variablesOf(own);

        check(all.size() == 1 && all.get(0).defaultValue() == 7D, "a type with its own time variable keeps it and gets no second one");

        if (failures > 0)
        {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }

        System.out.println("ModifierOwnTimeCheck ok");
    }

    private static ModifierOverrides single(OverrideOp op, double value)
    {
        ModifierOverrides overrides = new ModifierOverrides();

        overrides.add(OWNER, ModifierOwnTime.ID, op, value);

        return overrides;
    }

    private static float timeAfter(OverrideOp op, double value, float defaultTick)
    {
        return ModifierOwnTime.resolve(single(op, value), OWNER, defaultTick);
    }

    private static class OwnTimeModifier extends Modifier
    {
        @Override
        public Link getType()
        {
            return Link.create("bbs_check:own_time");
        }
    }

    private static class OwnTimeType implements IModifierType
    {
        @Override
        public Link getId()
        {
            return Link.create("bbs_check:own_time");
        }

        @Override
        public ModifierUiCategory getUiCategory()
        {
            return ModifierUiCategory.TIMING;
        }

        @Override
        public Modifier create()
        {
            return new OwnTimeModifier();
        }

        @Override
        public List<ExposedVariable> getExposedVariables()
        {
            return List.of(ExposedVariable.instance(ModifierOwnTime.ID, ValueType.FLOAT, 7D, "k.name", "k.description"));
        }
    }
}
