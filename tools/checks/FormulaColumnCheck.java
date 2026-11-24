import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.modifiers.formula.FormulaModifier;
import mchorse.bbs_mod.modifiers.formula.MathModifier;
import mchorse.bbs_mod.modifiers.formula.ReplaceModifier;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeColumnSync;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.io.File;
import java.util.List;

/**
 * Checks the formula track of the Math and Replace modifiers as a child row of the package (MR5): it is a keyable value of the
 * modifier, a child key seeds its parent, a parent key seeds a child with the text of the key before, the two move and are
 * deleted together; and the red mark of the editors (the validator of a formula text).
 */
public class FormulaColumnCheck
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

    private static boolean hasKey(KeyframeChannel<?> channel, float tick)
    {
        for (Keyframe<?> key : channel.getKeyframes())
        {
            if (Math.abs(key.getTick() - tick) < 1.0E-4F)
            {
                return true;
            }
        }

        return false;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void column(Modifier modifier)
    {
        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());
        String id = modifier.instanceId.get();
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        ModifierKeyframeBank bank = maps.getActiveBank(id);

        check(type.getDopeTrackParams().contains("formula") && type.getAnimatableParams().contains("formula"), "the formula is a child row of the package");
        check(modifier.get("formula") instanceof BaseKeyframeFactoryValue<?> value && value.getFactory() == KeyframeFactories.FORMULA, "and a keyable value of the modifier with the formula factory");
        check(type.showsDopeParam(modifier, "formula"), "the generic loop builds its sheet");

        KeyframeChannel child = maps.getOrCreate(ModifierKeyframePaths.path(id, bank, "formula"), KeyframeFactories.FORMULA);

        child.insert(10F, "1, 2, 3");
        ModifierKeyframeColumnSync.ensureColumnOnInsert(maps, id, modifier, type, "formula", 10F);

        KeyframeChannel parent = maps.get(ModifierKeyframePaths.path(id, bank, "enabled"));

        check(hasKey(parent, 10F), "a key of the formula seeds the parent key at its tick");

        ModifierKeyframeColumnSync.ensureParentAt(maps, id, modifier, 20F);
        ModifierKeyframeColumnSync.ensureColumnOnInsert(maps, id, modifier, type, "enabled", 20F);

        check(hasKey(child, 20F), "a parent key seeds the child key at its tick");
        check("1, 2, 3".equals(((Keyframe) child.getKeyframes().get(1)).getValue()), "with the formula the track had there");

        ModifierKeyframeColumnSync.moveChildrenWithParent(maps, id, type, 20F, 5F);

        check(hasKey(child, 25F) && !hasKey(child, 20F), "moving the parent column moves the formula key with it");

        ModifierKeyframeColumnSync.ensureParentAt(maps, id, modifier, 40F);
        ModifierKeyframeColumnSync.removeChildlessParentAt(maps, id, type, 25F);

        check(hasKey(parent, 40F) && !hasKey(parent, 25F), "a parent with no formula key left at its tick is dropped");

        ModifierKeyframeColumnSync.removeChildrenWithParent(maps, id, type, 10F);

        check(!hasKey(child, 10F), "deleting the parent column deletes the formula key");
    }

    private static void validator()
    {
        FormulaModifier math = new MathModifier();

        check(math.validate("1, sin(var.tick) * 2, lerp(0, 1, 0.5)", List.of()) == null, "a formula with three values, one a call with commas, is valid");
        check(math.validate("", List.of()) == null && math.validate("  ", List.of()) == null, "an empty formula is valid (it is 0)");
        check(math.validate("1 +", List.of()) != null, "an incomplete formula is marked");
        check(math.validate("1, 2, 3, 4", List.of()) != null, "more values than axes is marked");
        check(new ReplaceModifier().validate("var.value * 2", List.of()) == null, "var.value is known to a formula");
    }

    public static void main(String[] args)
    {
        BBSSettings.register(new SettingsBuilder(null, "bbs", new File(System.getProperty("java.io.tmpdir"), "formula-column-check.json")));
        BBSSettings.modifiersEnabled.set(true);
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);

        column(new MathModifier());
        column(new ReplaceModifier());
        validator();

        if (failures > 0)
        {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }

        System.out.println("FormulaColumnCheck ok");
    }
}
