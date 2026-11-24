import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.modifiers.formula.FormulaModifier;
import mchorse.bbs_mod.modifiers.formula.MathModifier;
import mchorse.bbs_mod.modifiers.formula.ReplaceModifier;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.runtime.ModifierReplayOverlay;
import mchorse.bbs_mod.modifiers.types.variables.DeclaredVariable;
import mchorse.bbs_mod.modifiers.types.variables.RuleMode;
import mchorse.bbs_mod.modifiers.types.variables.VariableRule;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.settings.SettingsBuilder;

import java.io.File;
import java.util.Set;

/**
 * Checks the Math and Replace modifiers with Variables and with the copies of a generator (MR6): a rule writes the switch and the
 * envelope of a modifier (for one copy and not for the original), a formula reads a variable a Variables modifier declares, and a
 * copy evaluates the formula with its own index and count.
 */
public class FormulaVariablesCheck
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

    private static <T extends FormulaModifier> T onX(T modifier, String formula)
    {
        ModifierReplayBinding binding = new ModifierReplayBinding("binding");

        modifier.formula.set(formula);
        modifier.targetFilter.scope.set(ModifierScope.REPLAY.id);
        binding.setKind(ModifierReplayBindingKind.NUMERIC_TRACK);
        binding.targetPath.set("x");
        binding.channels.set(Set.of("*"));
        modifier.replayBindings.add(binding);

        return modifier;
    }

    private static double x(Form form, double base, float tick, InstanceContext instance)
    {
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");

        return ModifierReplayOverlay.resolveNumericTrackValue(
            "x", base, ModifierKeyframeContext.FILM_REPLAY, maps, tick, form.modifiers, null, null, instance
        );
    }

    private static VariableRule rule(FormulaModifier target, String param, RuleMode mode)
    {
        VariableRule rule = new VariableRule("rule");

        rule.targetModifier.set(target.instanceId.get());
        rule.targetParam.set(param);
        rule.mode.set(mode.id);

        return rule;
    }

    private static void copies()
    {
        Form form = new LabelForm();

        form.modifiers.add(onX(new MathModifier(), "var.index * 10 + var.count"));

        InstanceContext third = InstanceContext.builder(null, 3, 5).timeOffset(4D).build();

        check(near(x(form, 1D, 7F, InstanceContext.ROOT), 1D + InstanceContext.ROOT.getCount()), "the original adds the value of its own index and count (0 x 10 + count)");
        check(near(x(form, 1D, 7F, third), 1D + 35D), "a copy adds the value of its own index and count: 3 x 10 + 5");

        Form replace = new LabelForm();

        replace.modifiers.add(onX(new ReplaceModifier(), "var.index"));

        check(near(x(replace, 99D, 7F, third), 3D), "a Replace sets each copy to its own index");
    }

    private static void rules()
    {
        Form form = new LabelForm();
        MathModifier math = onX(new MathModifier(), "10");
        VariablesModifier variables = new VariablesModifier();
        VariableRule odd = rule(math, "enabled", RuleMode.EVEN_ODD);

        odd.parity.set("odd");
        odd.value.set(0F);
        variables.rules.addRule(odd);
        form.modifiers.add(math);
        form.modifiers.add(variables);

        InstanceContext first = InstanceContext.builder(null, 1, 3).timeOffset(2D).build();
        InstanceContext second = InstanceContext.builder(null, 2, 3).timeOffset(4D).build();

        check(near(x(form, 0D, 7F, first), 0D), "a rule switches the Math off for the odd copy");
        check(near(x(form, 0D, 7F, second), 10D), "and leaves the even one");

        Form faded = new LabelForm();
        ReplaceModifier replace = onX(new ReplaceModifier(), "100");
        VariablesModifier fader = new VariablesModifier();
        VariableRule envelope = rule(replace, "envelope", RuleMode.EXPRESSION);

        envelope.expression.set("var.index / 4");
        fader.rules.addRule(envelope);
        faded.modifiers.add(replace);
        faded.modifiers.add(fader);

        check(near(x(faded, 0D, 7F, second), 50D), "a rule writes the envelope of a Replace per copy: index 2 of 4 mixes half way to 100");
    }

    private static void declared()
    {
        Form form = new LabelForm();
        VariablesModifier variables = new VariablesModifier();
        DeclaredVariable gain = new DeclaredVariable();

        gain.name.set("gain");
        gain.value.set(4F);
        /* A formula sees the variables a Variables modifier publishes, as a rule of another modifier does */
        gain.published.set(true);
        variables.variables.addVariable(gain);
        form.modifiers.add(variables);
        form.modifiers.add(onX(new MathModifier(), "var.gain * 2"));

        check(near(x(form, 1D, 3F, InstanceContext.ROOT), 9D), "a formula reads a variable a Variables modifier publishes (1 + 4 x 2)");

        gain.published.set(false);

        check(near(x(form, 1D, 3F, InstanceContext.ROOT), 1D), "and one that is not published reads 0, as it does for the rules of other modifiers");
    }

    public static void main(String[] args)
    {
        BBSSettings.register(new SettingsBuilder(null, "bbs", new File(System.getProperty("java.io.tmpdir"), "formula-variables-check.json")));
        BBSSettings.modifiersEnabled.set(true);
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);

        copies();
        rules();
        declared();

        if (failures > 0)
        {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }

        System.out.println("FormulaVariablesCheck ok");
    }
}
