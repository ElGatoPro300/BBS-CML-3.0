import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.FormPropertyPaths;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.runtime.ModifierReplayOverlay;
import mchorse.bbs_mod.modifiers.trail.TrailModifier;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifier;
import mchorse.bbs_mod.modifiers.types.variables.RuleMode;
import mchorse.bbs_mod.modifiers.types.variables.VariableRule;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.io.File;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/** Checks that the Replay overlays read the tick of each modifier, so the ones after a Trail see the current tick. */
public class ReplayOrderCheck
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

    private static boolean near(double a, double b)
    {
        return Math.abs(a - b) < 1.0E-4D;
    }

    private static ShakeModifier replayShake(ModifierReplayBindingKind kind, String target)
    {
        ShakeModifier shake = new ShakeModifier();
        ModifierReplayBinding binding = new ModifierReplayBinding("binding");

        shake.amount.set(1F);
        shake.targetFilter.scope.set(ModifierScope.REPLAY.id);
        binding.setKind(kind);
        binding.targetPath.set(target);
        binding.channels.set(Set.of("*"));
        shake.replayBindings.add(binding);

        return shake;
    }

    private static Form stackOf(Modifier... modifiers)
    {
        Form form = new LabelForm();

        for (Modifier modifier : modifiers)
        {
            form.modifiers.add(modifier);
        }

        return form;
    }

    private static double lighting(Form form, float tick, Map<Modifier, Float> ticks)
    {
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");

        form.modifierPlayback.set(ModifierKeyframeContext.FILM_REPLAY, maps, tick);
        form.modifierPlayback.setModifierTicks(ticks);
        ModifierReplayOverlay.applyPropertyOverlays(form, ModifierKeyframeContext.FILM_REPLAY, maps, tick, null);

        return ((Number) FormPropertyPaths.getProperty(form, "lighting").get()).doubleValue();
    }

    public static void main(String[] args)
    {
        BBSSettings.register(new SettingsBuilder(null, "bbs", new File(System.getProperty("java.io.tmpdir"), "replay-order-check.json")));
        BBSSettings.modifiersEnabled.set(true);

        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        ShakeModifier before = replayShake(ModifierReplayBindingKind.NUMERIC_TRACK, "x");
        ShakeModifier after = replayShake(ModifierReplayBindingKind.NUMERIC_TRACK, "x");
        TrailModifier trail = new TrailModifier();
        Form form = stackOf(before, trail, after);
        Map<Modifier, Float> ticks = new IdentityHashMap<>();

        /* A copy of age 7: the modifier after the Trail reads the current tick (10), the one before it the copy's (3) */
        ticks.put(after, 10F);

        /* The entity channel */
        double atCopy = before.replayTrackDelta("x", new ModifierEnv(3F, ModifierKeyframeContext.FILM_REPLAY, maps, InstanceContext.ROOT));
        double atNow = after.replayTrackDelta("x", new ModifierEnv(10F, ModifierKeyframeContext.FILM_REPLAY, maps, InstanceContext.ROOT));
        float plain = ModifierReplayOverlay.resolveNumericTrackDelta("x", ModifierKeyframeContext.FILM_REPLAY, maps, 3F, form.modifiers, null);
        float ordered = ModifierReplayOverlay.resolveNumericTrackDelta("x", ModifierKeyframeContext.FILM_REPLAY, maps, 3F, form.modifiers, null, ticks);

        check(Math.abs(atCopy) > 1.0E-4D && Math.abs(atNow) > 1.0E-4D && !near(atCopy, atNow), "the shake gives different offsets at the copy's tick and at the current tick");
        check(near(plain, 2D * atCopy), "without ticks every modifier reads the tick of the copy (the order is ignored)");
        check(near(ordered, atCopy + atNow), "with ticks the modifier after the Trail reads the current tick and the one before it the copy's");
        check(near(ModifierReplayOverlay.resolveNumericTrackDelta("x", ModifierKeyframeContext.FILM_REPLAY, maps, 3F, form.modifiers, null, null), plain), "no ticks is the old behavior");
        check(near(ModifierReplayOverlay.overlayNumericTrack("x", 5F, ModifierKeyframeContext.FILM_REPLAY, maps, 3F, form.modifiers, null, ticks), 5D + ordered), "the overlay of a channel adds the ordered offset to the base");

        /* The body yaw is a normal track: the head of a baked copy is corrected by the difference (HeadYawCompensation), so it follows the ticks */
        ShakeModifier bodyBefore = replayShake(ModifierReplayBindingKind.NUMERIC_TRACK, "bodyYaw");
        ShakeModifier bodyAfter = replayShake(ModifierReplayBindingKind.NUMERIC_TRACK, "bodyYaw");
        Form bodyForm = stackOf(bodyBefore, new TrailModifier(), bodyAfter);
        Map<Modifier, Float> bodyTicks = new IdentityHashMap<>();

        bodyTicks.put(bodyAfter, 10F);

        float bodyPlain = ModifierReplayOverlay.resolveNumericTrackDelta("bodyYaw", ModifierKeyframeContext.FILM_REPLAY, maps, 3F, bodyForm.modifiers, null);
        float bodyOrdered = ModifierReplayOverlay.resolveNumericTrackDelta("bodyYaw", ModifierKeyframeContext.FILM_REPLAY, maps, 3F, bodyForm.modifiers, null, bodyTicks);

        check(Math.abs(bodyPlain) > 1.0E-4F && !near(bodyOrdered, bodyPlain), "the body yaw follows the per-modifier ticks like any track");

        /* ... and a rule over the Shake that sees the copy changes it for that copy only */
        Form ruledBody = new LabelForm();
        ShakeModifier bodyShake = replayShake(ModifierReplayBindingKind.NUMERIC_TRACK, "bodyYaw");
        VariablesModifier bodyRules = new VariablesModifier();
        VariableRule oddOff = new VariableRule("odd");
        VariableRule lateOff = new VariableRule("late");

        oddOff.targetModifier.set(bodyShake.instanceId.get());
        oddOff.targetParam.set("enabled");
        oddOff.mode.set(RuleMode.EVEN_ODD.id);
        oddOff.parity.set("odd");
        oddOff.value.set(0F);
        lateOff.targetModifier.set(bodyShake.instanceId.get());
        lateOff.targetParam.set("enabled");
        lateOff.mode.set(RuleMode.EXPRESSION.id);
        lateOff.condition.set("var.tick >= 10");
        lateOff.expression.set("0");
        bodyRules.rules.addRule(oddOff);
        bodyRules.rules.addRule(lateOff);
        ruledBody.modifiers.add(bodyShake);
        ruledBody.modifiers.add(bodyRules);

        InstanceContext oddCopy = InstanceContext.builder(null, 1, 3).timeOffset(5D).build();
        float rootBody = ModifierReplayOverlay.resolveNumericTrackDelta("bodyYaw", ModifierKeyframeContext.FILM_REPLAY, maps, 7F, ruledBody.modifiers, null);
        float copyBody = ModifierReplayOverlay.resolveNumericTrackDelta("bodyYaw", ModifierKeyframeContext.FILM_REPLAY, maps, 7F, ruledBody.modifiers, null, null, oddCopy);
        float copyPosition = ModifierReplayOverlay.resolveNumericTrackDelta("x", ModifierKeyframeContext.FILM_REPLAY, maps, 7F, ruledBody.modifiers, null, null, oddCopy);

        check(Math.abs(rootBody) > 1.0E-4F && copyBody == 0F, "a rule over var.index or var.tick stops the body yaw shake of a copy and not the original's");
        check(copyPosition == 0F, "as it does for any other track");

        /* Which tracks of the entity a film modifier is bound to: none means nothing may write the transform of the entity */
        check(ModifierReplayOverlay.entityTransformTracks(stackOf().modifiers, null).isEmpty(), "no modifier, no entity track");
        check(ModifierReplayOverlay.entityTransformTracks(stackOf(replayShake(ModifierReplayBindingKind.FORM_VALUE, "lighting")).modifiers, null).isEmpty(), "a form value binding does not touch the transform of the entity");
        check(ModifierReplayOverlay.entityTransformTracks(stackOf(replayShake(ModifierReplayBindingKind.NUMERIC_TRACK, "fall")).modifiers, null).isEmpty(), "a track that is not a position or an angle is left alone too");
        check(ModifierReplayOverlay.entityTransformTracks(stackOf(replayShake(ModifierReplayBindingKind.NUMERIC_TRACK, "bodyYaw"), replayShake(ModifierReplayBindingKind.NUMERIC_TRACK, "x")).modifiers, null).equals(java.util.Set.of("bodyYaw", "x")), "the tracks a Replay Shake is bound to are the ones written");

        ShakeModifier silenced = replayShake(ModifierReplayBindingKind.NUMERIC_TRACK, "z");

        silenced.muted.set(true);

        check(ModifierReplayOverlay.entityTransformTracks(stackOf(silenced).modifiers, null).isEmpty(), "a muted Shake binds nothing");

        /* A form value, through the frame of the form */
        ShakeModifier valueBefore = replayShake(ModifierReplayBindingKind.FORM_VALUE, "lighting");
        ShakeModifier valueAfter = replayShake(ModifierReplayBindingKind.FORM_VALUE, "lighting");
        Form both = stackOf(valueBefore, new TrailModifier(), valueAfter);
        Map<Modifier, Float> valueTicks = new IdentityHashMap<>();

        valueTicks.put(valueAfter, 10F);

        double base = lighting(stackOf(), 3F, null);
        double onlyBefore = lighting(stackOf(replayShake(ModifierReplayBindingKind.FORM_VALUE, "lighting")), 3F, null) - base;
        double onlyAfter = lighting(stackOf(replayShake(ModifierReplayBindingKind.FORM_VALUE, "lighting")), 10F, null) - base;
        double together = lighting(both, 3F, valueTicks) - base;
        double flat = lighting(stackOf(replayShake(ModifierReplayBindingKind.FORM_VALUE, "lighting"), new TrailModifier(), replayShake(ModifierReplayBindingKind.FORM_VALUE, "lighting")), 3F, null) - base;

        check(Math.abs(onlyBefore) > 1.0E-4D && !near(onlyBefore, onlyAfter), "a form value moves differently at the copy's tick and at the current tick");
        check(near(together, onlyBefore + onlyAfter), "the form-value overlay of the modifier after the Trail reads the current tick");
        check(near(flat, 2D * onlyBefore), "without ticks the form-value overlay ignores the order");

        /* Can a form-value binding aim at a pose property? (informative: decides whether the pose could still be baked) */
        ModelForm model = new ModelForm();

        System.out.println("INFO pose property overlay provider: " + KeyframeFactories.resolveOverlayProvider(model.pose));

        if (failures > 0)
        {
            System.out.println("ReplayOrderCheck FAILED (" + failures + ")");
            System.exit(1);
        }

        System.out.println("ReplayOrderCheck OK");
    }
}
