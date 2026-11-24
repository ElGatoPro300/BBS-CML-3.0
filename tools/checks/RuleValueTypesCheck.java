import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableRegistry;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.runtime.ModifierReplayOverlay;
import mchorse.bbs_mod.modifiers.trail.TrailAnchor;
import mchorse.bbs_mod.modifiers.trail.TrailModifier;
import mchorse.bbs_mod.modifiers.trail.TrailModifierType;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleEvaluator;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleHost;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleTargets;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifier;
import mchorse.bbs_mod.modifiers.types.variables.RuleMode;
import mchorse.bbs_mod.modifiers.types.variables.VariableRule;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.settings.SettingsBuilder;

import java.io.File;
import java.util.List;

/** Checks that a rule writes a boolean, an integer, an enum index and a color to a target of that type, and that old rules still read. */
public class RuleValueTypesCheck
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

    private static VariableRule rule(Modifier target, String param, float value)
    {
        VariableRule rule = new VariableRule("rule");

        rule.targetModifier.set(target.instanceId.get());
        rule.targetParam.set(param);
        rule.mode.set(RuleMode.EVERY_N.id);
        rule.n.set(1);
        rule.value.set(value);

        return rule;
    }

    private static ModifierOverrides run(TrailModifier trail, VariableRule... rules)
    {
        VariablesModifier variables = new VariablesModifier();

        for (VariableRule rule : rules)
        {
            variables.rules.addRule(rule);
        }

        return ModifierRuleEvaluator.evaluate(List.of(trail, variables), InstanceContext.ROOT, ModifierKeyframeContext.FILM_REPLAY, new ModifierKeyframeMaps("modifier_keyframes"), 0F);
    }

    public static void main(String[] args)
    {
        BBSSettings.register(new SettingsBuilder(null, "bbs", new File(System.getProperty("java.io.tmpdir"), "rule-value-types-check.json")));
        BBSSettings.modifiersEnabled.set(true);
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);

        /* No built-in type has a color target yet: give the Trail one for the check */
        ExposedVariableRegistry.INSTANCE.register(new TrailModifierType(), ExposedVariable.instance("tint", ValueType.COLOR, 0xFFFFFFFFL, "tint", "tint"));

        TrailModifier trail = new TrailModifier();
        String id = trail.instanceId.get();
        int anchors = TrailAnchor.OPTIONS.size();

        /* The types of the targets */
        check(ModifierRuleTargets.typeOfTarget(trail, "enabled") == ValueType.BOOL, "a boolean parameter is a boolean target");
        check(ModifierRuleTargets.typeOfTarget(trail, "anchor") == ValueType.ENUM, "the anchor of the Trail is an enum target");
        check(ModifierRuleTargets.optionsOfTarget(trail, "anchor").equals(TrailAnchor.OPTIONS), "an enum target knows its options");
        check(ModifierRuleTargets.typeOfTarget(trail, "tint") == ValueType.COLOR, "a color instance variable is a color target");
        check(ModifierRuleTargets.typeOfTarget(trail, "nothing") == null, "an unknown target has no type");

        /* Boolean, enum and color values written by static rules */
        VariableRule off = rule(trail, "enabled", 0F);
        VariableRule anchor = rule(trail, "anchor", 2F);
        VariableRule beyond = rule(trail, "anchor", 99F);
        VariableRule tint = rule(trail, "tint", 0F);

        tint.colorValue.set(0xFF336699);

        ModifierOverrides overrides = run(trail, off, anchor, tint);

        check(overrides != null && overrides.apply(id, "enabled", ValueType.BOOL, 1D) == 0D, "a rule with value 0 switches a boolean off");
        check(overrides != null && (int) overrides.apply(id, "anchor", ValueType.ENUM, 0D, anchors) == 2, "a rule writes an enum index");
        check(overrides != null && (long) overrides.apply(id, "tint", ValueType.COLOR, 0xFFFFFFFFL) == 0xFF336699L, "a rule writes the packed color of its color value, not its float value");

        ModifierOverrides clamped = run(trail, beyond);

        check(clamped != null && (int) clamped.apply(id, "anchor", ValueType.ENUM, 0D, anchors) == anchors - 1, "an enum index beyond the options is clamped to the last one");

        /* var.tick is the present for every copy, var.copy.time the time the copy shows */
        VariablesModifier clocks = new VariablesModifier();
        VariableRule late = rule(trail, "enabled", 0F);
        VariableRule shown = rule(trail, "tint", 0F);
        InstanceContext copy = InstanceContext.builder(null, 1, 3).timeOffset(5D).build();
        ModifierKeyframeMaps clockMaps = new ModifierKeyframeMaps("modifier_keyframes");

        late.mode.set(RuleMode.EXPRESSION.id);
        late.condition.set("var.tick >= 10");
        late.expression.set("0");
        shown.mode.set(RuleMode.EXPRESSION.id);
        shown.condition.set("var.copy.time >= 10");
        shown.expression.set("0");
        clocks.rules.addRule(late);
        clocks.rules.addRule(shown);

        /* The copy shows tick 7 and lags 5 ticks behind: the present is 12 */
        ModifierRuleHost.prepareForInstance(clockMaps, ModifierKeyframeContext.FILM_REPLAY, 7F, List.of(trail, clocks), copy);

        ModifierOverrides clock = clockMaps.getEvaluationOverrides();

        check(clock != null && clock.apply(id, "enabled", ValueType.BOOL, 1D) == 0D, "var.tick is the present (12) for a copy that shows tick 7");
        check(clock == null || !clock.has(id, "tint"), "var.copy.time is the time the copy shows (7), not the present");

        /* Replay entity channels of a copy: the rules see its instance and the present */
        ShakeModifier channel = new ShakeModifier();
        ModifierReplayBinding binding = new ModifierReplayBinding("binding");

        channel.amount.set(1F);
        channel.targetFilter.scope.set(ModifierScope.REPLAY.id);
        binding.setKind(ModifierReplayBindingKind.NUMERIC_TRACK);
        binding.targetPath.set("x");
        binding.channels.set(java.util.Set.of("*"));
        channel.replayBindings.add(binding);

        Form channelForm = new LabelForm();
        VariablesModifier alternate = new VariablesModifier();
        VariableRule odd = new VariableRule("odd");

        odd.targetModifier.set(channel.instanceId.get());
        odd.targetParam.set("enabled");
        odd.mode.set(RuleMode.EVEN_ODD.id);
        odd.parity.set("odd");
        odd.value.set(0F);
        alternate.rules.addRule(odd);
        channelForm.modifiers.add(channel);
        channelForm.modifiers.add(alternate);

        InstanceContext first = InstanceContext.builder(null, 0, 3).build();
        InstanceContext second = InstanceContext.builder(null, 1, 3).build();
        ModifierKeyframeMaps channelMaps = new ModifierKeyframeMaps("modifier_keyframes");
        float evenDelta = ModifierReplayOverlay.resolveNumericTrackDelta("x", ModifierKeyframeContext.FILM_REPLAY, channelMaps, 3F, channelForm.modifiers, null, null, first);
        float oddDelta = ModifierReplayOverlay.resolveNumericTrackDelta("x", ModifierKeyframeContext.FILM_REPLAY, channelMaps, 3F, channelForm.modifiers, null, null, second);
        float rootDelta = ModifierReplayOverlay.resolveNumericTrackDelta("x", ModifierKeyframeContext.FILM_REPLAY, channelMaps, 3F, channelForm.modifiers, null);

        check(Math.abs(evenDelta) > 1.0E-4F && oddDelta == 0F, "a rule over var.index shakes the position of copy 0 and not of copy 1");
        check(Math.abs(rootDelta) > 1.0E-4F, "the original (root instance) is unchanged by the same rule");

        Form lateForm = new LabelForm();
        VariablesModifier late10 = new VariablesModifier();
        VariableRule stop = new VariableRule("stop");

        stop.targetModifier.set(channel.instanceId.get());
        stop.targetParam.set("enabled");
        stop.mode.set(RuleMode.EXPRESSION.id);
        stop.condition.set("var.tick >= 10");
        stop.expression.set("0");
        late10.rules.addRule(stop);
        lateForm.modifiers.add(channel);
        lateForm.modifiers.add(late10);

        InstanceContext lagging = InstanceContext.builder(null, 1, 3).timeOffset(5D).build();

        check(ModifierReplayOverlay.resolveNumericTrackDelta("x", ModifierKeyframeContext.FILM_REPLAY, channelMaps, 7F, lateForm.modifiers, null, null, lagging) == 0F, "var.tick >= 10 stops the shake of a copy that shows tick 7 and lags 5 (the present is 12)");
        check(Math.abs(ModifierReplayOverlay.resolveNumericTrackDelta("x", ModifierKeyframeContext.FILM_REPLAY, channelMaps, 7F, lateForm.modifiers, null)) > 1.0E-4F, "the same time without a lag keeps the shake (tick 7)");

        /* A rule saved before the color value existed reads as before */
        MapType data = (MapType) anchor.toData();

        data.remove("color_value");

        VariableRule old = new VariableRule("rule");

        old.fromData(data);

        check(old.colorValue.get() == 0xFFFFFFFF && old.value.get() == 2F && old.targetParam.get().equals("anchor"), "an old rule keeps its fields and gets the default color");

        if (failures > 0)
        {
            System.out.println("RuleValueTypesCheck FAILED (" + failures + ")");
            System.exit(1);
        }

        System.out.println("RuleValueTypesCheck OK");
    }
}
