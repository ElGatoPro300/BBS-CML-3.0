import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.formula.FormulaEvaluation;
import mchorse.bbs_mod.modifiers.formula.FormulaMath;
import mchorse.bbs_mod.modifiers.formula.FormulaModifier;
import mchorse.bbs_mod.modifiers.formula.FormulaText;
import mchorse.bbs_mod.modifiers.formula.MathModifier;
import mchorse.bbs_mod.modifiers.formula.MathModifierType;
import mchorse.bbs_mod.modifiers.formula.ReplaceModifier;
import mchorse.bbs_mod.modifiers.formula.ReplaceModifierType;
import mchorse.bbs_mod.modifiers.formula.ValueFormula;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeColumnSync;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.types.variables.ModifierFormulaRuntime;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.List;
import java.util.function.ToDoubleFunction;

/**
 * Checks the formula of the Math and Replace modifiers (MR1): the text with one to three expressions, the evaluation with its
 * variables (the base value, the tick, the instance), the change from the formula of a key to the next, the two operations (add,
 * replace), the track in the column of the timeline and the two types.
 */
public class FormulaCheck
{
    private static final float EPS = 1.0E-4F;

    private static int failures;

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    private static boolean near(double a, double b)
    {
        return Math.abs(a - b) < EPS;
    }

    private static ModifierEnv env(float tick, ModifierKeyframeContext context, ModifierKeyframeMaps maps, InstanceContext instance)
    {
        return new ModifierEnv(tick, context, maps, instance);
    }

    /** The values of the three axes of a text, for a base value, in a host with no keys. */
    private static double[] axes(FormulaModifier modifier, String text, double base, float tick, InstanceContext instance)
    {
        modifier.formula.set(text);
        modifier.sync(List.of());

        FormulaEvaluation evaluation = modifier.evaluation(env(tick, ModifierKeyframeContext.FORM_DEFAULTS, null, instance));

        return new double[] {evaluation.value(0, base), evaluation.value(1, base), evaluation.value(2, base)};
    }

    private static void checkText()
    {
        check(FormulaText.split("1, 0, 2.5").equals(List.of("1", "0", "2.5")), "three values are split at the commas");
        check(FormulaText.split("sin(var.tick) * 0.1").equals(List.of("sin(var.tick) * 0.1")), "one expression stays one");
        check(FormulaText.split("lerp(0, 1, var.t), 2").equals(List.of("lerp(0, 1, var.t)", "2")), "the commas inside parentheses stay in the expression");
        check(FormulaText.split("").equals(List.of("")) && FormulaText.split(null).equals(List.of("")), "an empty text is one empty expression");
        check(FormulaText.split("1, 2, 3, 4, 5").size() == 3 && FormulaText.hasTooMany("1, 2, 3, 4"), "more than three keep the first three and are flagged");
        check(!FormulaText.hasTooMany("1, 2, 3") && !FormulaText.hasTooMany("f(1, 2, 3, 4)"), "three values, or commas inside a call, are not too many");
        check(FormulaText.indexFor(List.of("a"), 2) == 0, "one expression is the value of every axis");
        check(FormulaText.indexFor(List.of("a", "b"), 1) == 1 && FormulaText.indexFor(List.of("a", "b"), 2) == -1, "with two, the third axis has none");
    }

    private static void checkEvaluation()
    {
        MathModifier math = new MathModifier();
        double[] three = axes(math, "1, 2, 3", 0D, 0F, InstanceContext.ROOT);

        check(near(three[0], 1D) && near(three[1], 2D) && near(three[2], 3D), "each axis takes its own value");

        double[] one = axes(math, "2.5", 0D, 0F, InstanceContext.ROOT);

        check(near(one[0], 2.5D) && near(one[1], 2.5D) && near(one[2], 2.5D), "one value is the value of every axis");

        double[] two = axes(math, "1, 2", 0D, 0F, InstanceContext.ROOT);

        check(near(two[0], 1D) && near(two[1], 2D) && near(two[2], 0D), "the axis with no expression is 0");

        double[] invalid = axes(math, "1 +", 0D, 0F, InstanceContext.ROOT);

        check(near(invalid[0], 0D) && near(invalid[1], 0D), "an invalid formula evaluates to 0 and nothing breaks");

        double[] tick = axes(math, "var.tick", 0D, 7F, InstanceContext.ROOT);

        check(near(tick[0], 7D), "the formula reads the tick the modifier is evaluated at");

        InstanceContext copy = InstanceContext.builder(null, 3, 5).timeOffset(6D).build();
        double[] index = axes(math, "var.index, var.t, var.count", 0D, 20F, copy);

        check(near(index[0], 3D) && near(index[1], 0.75D) && near(index[2], 5D), "a copy reads its own index, t and count (each copy its own value)");

        double[] copyTime = axes(math, "var.copy.time", 0D, 20F, copy);

        check(near(copyTime[0], 14D), "and the time its copy shows");

        double[] base = axes(math, "var.value * 2 + 1", 5D, 0F, InstanceContext.ROOT);

        check(near(base[0], 11D), "var.value is the base value of the component being written");

        double[] functions = axes(math, "clamp(var.value, 0, 1), ease(\"sine_inout\", 0.5)", 3D, 0F, InstanceContext.ROOT);

        check(near(functions[0], 1D) && functions[1] > 0D && functions[1] < 1D, "the functions of the Math profile are there");

        ModifierFormulaRuntime rules = new ModifierFormulaRuntime();

        rules.sync(null, List.of());
        check(!rules.formula("var.value").isValid(), "the runtime of the rules does not have var.value");

        ModifierFormulaRuntime withBase = new ModifierFormulaRuntime(true);

        withBase.sync(null, List.of());
        check(withBase.formula("var.value").isValid(), "the runtime of the modifiers has it");
    }

    private static void checkBlend()
    {
        MathModifier math = new MathModifier();
        String id = math.instanceId.get();
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        ModifierKeyframeBank bank = maps.getActiveBank(id);
        @SuppressWarnings({"unchecked", "rawtypes"})
        KeyframeChannel<String> channel = (KeyframeChannel) maps.getOrCreate(ModifierKeyframePaths.path(id, bank, "formula"), KeyframeFactories.FORMULA);

        channel.insert(0F, "0, 0, 0");
        channel.insert(10F, "10, 20, 30");
        math.sync(List.of());

        setInterp(channel, Interpolations.LINEAR);

        FormulaEvaluation half = math.evaluation(env(5F, ModifierKeyframeContext.FILM_REPLAY, maps, InstanceContext.ROOT));

        check(near(half.value(0, 0D), 5D) && near(half.value(1, 0D), 10D) && near(half.value(2, 0D), 15D), "between two keys with a linear interpolation the two formulas blend");

        FormulaEvaluation start = math.evaluation(env(0F, ModifierKeyframeContext.FILM_REPLAY, maps, InstanceContext.ROOT));
        FormulaEvaluation before = math.evaluation(env(-5F, ModifierKeyframeContext.FILM_REPLAY, maps, InstanceContext.ROOT));
        FormulaEvaluation after = math.evaluation(env(15F, ModifierKeyframeContext.FILM_REPLAY, maps, InstanceContext.ROOT));

        check(near(start.value(0, 0D), 0D) && near(before.value(0, 0D), 0D), "at the first key and before it, the first formula");
        check(near(after.value(0, 0D), 10D), "after the last key, the last formula");

        setInterp(channel, Interpolations.CONST);

        FormulaEvaluation step = math.evaluation(env(5F, ModifierKeyframeContext.FILM_REPLAY, maps, InstanceContext.ROOT));
        FormulaEvaluation stepEnd = math.evaluation(env(10F, ModifierKeyframeContext.FILM_REPLAY, maps, InstanceContext.ROOT));

        check(near(step.value(0, 0D), 0D), "with a constant interpolation the key before rules until the next one");
        check(near(stepEnd.value(0, 0D), 10D), "and the next one from its tick");

        /* Formulas of the tick: both are evaluated at the tick, not at the key */
        channel.removeAll(false);
        channel.insert(0F, "var.tick");
        channel.insert(10F, "var.tick * 3");
        setInterp(channel, Interpolations.LINEAR);

        FormulaEvaluation moving = math.evaluation(env(5F, ModifierKeyframeContext.FILM_REPLAY, maps, InstanceContext.ROOT));

        check(near(moving.value(0, 0D), 5D + (15D - 5D) * 0.5D), "both formulas are evaluated at the tick and then mixed");

        /* Two keys with the same text: nothing to mix */
        channel.removeAll(false);
        channel.insert(0F, "4");
        channel.insert(10F, "4");

        check(near(math.evaluation(env(5F, ModifierKeyframeContext.FILM_REPLAY, maps, InstanceContext.ROOT)).value(0, 0D), 4D), "two keys with the same formula give that formula");

        /* A host with no keys: the stored text */
        math.formula.set("7");

        check(near(math.evaluation(env(5F, ModifierKeyframeContext.FORM_DEFAULTS, null, InstanceContext.ROOT)).value(0, 0D), 7D), "a host with no keys evaluates the stored text");
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void setInterp(KeyframeChannel channel, mchorse.bbs_mod.utils.interps.IInterp interp)
    {
        for (Object key : channel.getKeyframes())
        {
            ((Keyframe) key).getInterpolation().setInterp(interp);
        }
    }

    private static ToDoubleFunction<String> weights(String... ids)
    {
        List<String> list = List.of(ids);

        return (id) -> list.contains(id) ? 1D : 0D;
    }

    private static void checkMath()
    {
        Transform transform = new Transform();

        FormulaMath.add(transform, weights("translate_x"), (axis, base) -> axis == 0 ? 1D : axis == 1 ? 2D : 3D);

        check(near(transform.translate.x, 1D) && near(transform.translate.y, 0D) && near(transform.translate.z, 0D), "Math adds the value of each axis to the components of the mask only");

        FormulaMath.add(transform, weights("translate_x", "translate_y", "translate_z"), (axis, base) -> 1D);

        check(near(transform.translate.x, 2D) && near(transform.translate.y, 1D) && near(transform.translate.z, 1D), "and adds to what is already there, as the Shake does");

        Transform rotated = new Transform();

        FormulaMath.add(rotated, weights("rotate_y"), (axis, base) -> axis == 1 ? 0.5D : 0D);

        check(near(rotated.getEulerRotation(new org.joml.Vector3f()).y, 0.5D), "a rotation is added in radians, as the Shake does");

        Transform scaled = new Transform();

        FormulaMath.add(scaled, weights("scale_x"), (axis, base) -> 0.5D);

        check(near(scaled.scale.x, 1.5D) && near(scaled.scale.y, 1D), "a scale is multiplied by 1 + value, as the Shake does");

        Transform base = new Transform();

        base.translate.set(1F, 2F, 3F);
        FormulaMath.replace(base, weights("translate_x", "translate_y", "translate_z"), (axis, b) -> axis == 0 ? 10D : axis == 1 ? 20D : 30D);

        check(near(base.translate.x, 10D) && near(base.translate.y, 20D) && near(base.translate.z, 30D), "Replace sets the components of the mask to the value");

        Transform half = new Transform();

        half.translate.set(1F, 2F, 3F);
        FormulaMath.replace(half, (id) -> id.startsWith("translate") ? 0.5D : 0D, (axis, b) -> 11D);

        check(near(half.translate.x, 6D) && near(half.translate.y, 6.5D) && near(half.translate.z, 7D), "by the weight: 0 keeps the base, 1 is the value");

        Transform kept = new Transform();

        kept.translate.set(1F, 2F, 3F);
        kept.scale.set(2F, 2F, 2F);
        FormulaMath.replace(kept, weights("translate_x"), (axis, b) -> 9D);

        check(near(kept.translate.x, 9D) && near(kept.translate.y, 2D) && near(kept.scale.x, 2D), "a component that is not in the mask is not touched");

        Transform euler = new Transform();

        euler.rotate.set(0.1F, 0.2F, 0.3F);
        euler.rotationMode = Transform.RotationMode.EULER;
        FormulaMath.replace(euler, weights("rotate_y"), (axis, b) -> 45D);

        check(near(euler.rotate.y, Math.PI / 4D) && near(euler.rotate.x, 0.1D) && near(euler.rotate.z, 0.3D), "Replace writes a rotation in degrees and leaves the other axes");

        Transform scale = new Transform();

        FormulaMath.replace(scale, weights("scale_x", "scale_y", "scale_z"), (axis, b) -> 2D);

        check(near(scale.scale.x, 2D) && near(scale.scale.z, 2D), "a scale is replaced by the factor");

        /* The default formula of a Replace is the base itself */
        ReplaceModifier replace = new ReplaceModifier();
        Transform identity = new Transform();

        identity.translate.set(1F, 2F, 3F);
        identity.rotate.set(0.1F, 0.2F, 0.3F);
        identity.rotationMode = Transform.RotationMode.EULER;
        identity.scale.set(2F, 3F, 4F);
        replace.sync(List.of());

        FormulaEvaluation own = replace.evaluation(env(0F, ModifierKeyframeContext.FORM_DEFAULTS, null, InstanceContext.ROOT));

        FormulaMath.replace(identity, ModifierComponents.all(), own::value);

        check(near(identity.translate.y, 2D) && near(identity.rotate.z, 0.3D) && near(identity.scale.z, 4D), "a Replace with its default formula changes nothing");
    }

    /** Every component of the transform at weight 1. */
    private static final class ModifierComponents
    {
        private static ToDoubleFunction<String> all()
        {
            return (id) -> 1D;
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void checkColumn()
    {
        IModifierType type = ModifierRegistry.INSTANCE.get(MathModifierType.ID);
        MathModifier modifier = new MathModifier();
        String id = modifier.instanceId.get();
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        ModifierKeyframeBank bank = maps.getActiveBank(id);

        check(modifier.get("formula") instanceof BaseKeyframeFactoryValue<?> && modifier.get("formula") instanceof ValueFormula, "the formula is a keyable value of the modifier");
        check(type.getDopeTrackParams().get(0).equals("formula") && type.getAnimatableParams().contains("formula"), "and the first child row of the package");

        KeyframeChannel child = maps.getOrCreate(ModifierKeyframePaths.path(id, bank, "formula"), KeyframeFactories.FORMULA);

        child.insert(10F, "1");
        ModifierKeyframeColumnSync.ensureColumnOnInsert(maps, id, modifier, type, "formula", 10F);

        KeyframeChannel parent = maps.get(ModifierKeyframePaths.path(id, bank, "enabled"));

        check(parent != null && parent.getKeyframes().size() == 1, "a formula key seeds its parent key");

        ModifierKeyframeColumnSync.ensureParentAt(maps, id, modifier, 20F);
        ModifierKeyframeColumnSync.ensureColumnOnInsert(maps, id, modifier, type, "enabled", 20F);

        check(child.getKeyframes().size() == 2, "a parent key seeds its formula key");

        ModifierKeyframeColumnSync.moveChildrenWithParent(maps, id, type, 20F, 5F);

        check(((Keyframe) child.getKeyframes().get(1)).getTick() == 25F, "moving the parent column moves the formula key");

        ModifierKeyframeColumnSync.removeChildrenWithParent(maps, id, type, 25F);

        check(child.getKeyframes().size() == 1, "deleting the parent column deletes it");

        check(KeyframeFactories.FACTORIES.get("formula") == KeyframeFactories.FORMULA || registerAndCheckFactory(), "the factory is registered under its type key");
        check(KeyframeFactories.FORMULA.fromData(new mchorse.bbs_mod.data.types.IntType(3)).isEmpty() && KeyframeFactories.FORMULA.interpolate(null, "a", "b", null, null, 0.9F).equals("a"),
            "the factory reads a bad value as empty and works by steps");
    }

    private static boolean registerAndCheckFactory()
    {
        KeyframeFactories.setup();

        return KeyframeFactories.FACTORIES.get("formula") == KeyframeFactories.FORMULA;
    }

    private static void checkTypes()
    {
        IModifierType math = ModifierRegistry.INSTANCE.get(Link.bbs("math"));
        IModifierType replace = ModifierRegistry.INSTANCE.get(Link.bbs("replace"));

        check(math != null && replace != null && math.getId().equals(MathModifierType.ID) && replace.getId().equals(ReplaceModifierType.ID), "both types are registered");

        if (math == null || replace == null)
        {
            return;
        }

        check(math.create() instanceof MathModifier && replace.create() instanceof ReplaceModifier, "each creates its modifier");
        check(math.getUiCategory() == ModifierUiCategory.TRANSFORM && replace.getUiCategory() == ModifierUiCategory.TRANSFORM, "they sit in the Transform category, as the Shake");
        check(math.getSupportedScopes().equals(List.of(ModifierScope.FORM, ModifierScope.LIMB, ModifierScope.REPLAY)), "with the scopes of the Shake");
        check(math.supportsEnvelope() && math.getAnimatableParams().equals(List.of("formula", "envelope", "enabled")), "the keyed parameters are the formula, the envelope and the switch");
        check(!math.getComponentMaskOptions(ModifierScope.FORM).isEmpty(), "they have the component mask");
        check(new MathModifier().formula.get().equals("0") && new ReplaceModifier().formula.get().equals("var.value"), "a new Math adds 0 and a new Replace keeps the base");

        MathModifier source = new MathModifier();

        source.formula.set("1, sin(var.tick), 3");

        MathModifier loaded = new MathModifier();

        loaded.fromData(source.toData());

        check(loaded.formula.get().equals("1, sin(var.tick), 3"), "the formula is saved and loaded with the modifier");
        check(!ModifierRegistry.INSTANCE.get(Link.bbs("shake")).equals(math), "and is not the Shake");
    }

    public static void main(String[] args)
    {
        if (ModifierRegistry.INSTANCE.get(Link.bbs("math")) == null)
        {
            BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);
        }

        checkText();
        checkEvaluation();
        checkBlend();
        checkMath();
        checkColumn();
        checkTypes();

        if (failures > 0)
        {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }

        System.out.println("FormulaCheck ok");
    }
}
