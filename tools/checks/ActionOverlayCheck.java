import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.animation.ActionConfig;
import mchorse.bbs_mod.cubic.animation.ActionConfigPatch;
import mchorse.bbs_mod.cubic.animation.ActionOverlayMath;
import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.cubic.animation.ActionsOverlay;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableFamily;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeColumnSync;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.FormCapabilities;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.overlay.OverlayActionsApplier;
import mchorse.bbs_mod.modifiers.overlay.OverlayActionsModifier;
import mchorse.bbs_mod.modifiers.overlay.OverlayActionsModifierType;
import mchorse.bbs_mod.modifiers.overlay.OverlayActionsTrack;
import mchorse.bbs_mod.modifiers.overlay.OverlayActionsVariables;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.types.variables.RuleMode;
import mchorse.bbs_mod.modifiers.types.variables.VariableRule;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.io.File;
import java.util.List;
import java.util.Set;

/**
 * Checks the data and the maths of the Action Overlay (AO1): a patch writes only the fields it marks (also a value equal to the
 * default), a slot that is absent changes nothing, overlays compose in stack order, the data keeps the mark as the presence of the
 * key, the keys work by steps and survive a save, and the type is registered and gated as an Overlay.
 */
public class ActionOverlayCheck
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

    private static ActionsConfig base()
    {
        ActionsConfig config = new ActionsConfig();
        ActionConfig walking = new ActionConfig("walk");

        walking.speed = 2F;
        walking.fade = 8F;
        walking.loop = false;
        config.actions.put("walking", walking);

        ActionConfig idle = new ActionConfig("idle_anim");

        idle.syncGroup = "legs";
        config.actions.put("idle", idle);

        return config;
    }

    private static ActionsOverlay overlay(String slot, ActionConfigPatch patch)
    {
        ActionsOverlay overlay = new ActionsOverlay();

        overlay.slots.put(slot, patch);

        return overlay;
    }

    private static void checkPatch()
    {
        ActionConfigPatch patch = new ActionConfigPatch();

        check(patch.isEmpty(), "a new patch marks nothing");

        patch.speed = 1F;

        check(!patch.isEmpty(), "a patch with a field marked is not empty");

        ActionConfig config = new ActionConfig("walk");

        config.speed = 2F;
        config.fade = 8F;
        patch.applyTo(config);

        check(config.speed == 1F, "a marked field equal to the default is still forced");
        check(config.fade == 8F && config.name.equals("walk") && config.loop, "the fields that are not marked stay as they were");

        ActionConfigPatch fade = new ActionConfigPatch();

        fade.fade = -3F;
        fade.applyTo(config);

        check(config.fade == 0F, "the fade keeps the floor of a config read from data");

        ActionConfigPatch off = new ActionConfigPatch();

        off.name = "";
        off.applyTo(config);

        check(config.name.isEmpty(), "an empty name is a mark: it switches the slot off");

        ActionConfigPatch lower = new ActionConfigPatch();
        ActionConfigPatch upper = new ActionConfigPatch();

        lower.speed = 2F;
        lower.loop = true;
        upper.speed = 3F;
        upper.name = "run";
        lower.overlay(upper);

        check(lower.speed == 3F && lower.loop != null && lower.loop && "run".equals(lower.name), "an upper patch wins on what it marks and leaves the rest");
        check(lower.copy().equals(lower) && lower.copy() != lower, "a copy is equal and independent");
    }

    private static void checkMerge()
    {
        ActionsConfig base = base();
        ActionConfigPatch patch = new ActionConfigPatch();

        patch.speed = 0.5F;

        ActionsConfig merged = ActionOverlayMath.merge(base, overlay("walking", patch));

        check(merged.actions.get("walking").speed == 0.5F, "the marked field of a slot is overridden");
        check(merged.actions.get("walking").name.equals("walk") && merged.actions.get("walking").fade == 8F && !merged.actions.get("walking").loop,
            "the other fields of the slot stay as the layer below has them");
        check(merged.actions.get("idle").equals(base.actions.get("idle")), "a slot the overlay does not list stays as it was");
        check(base.actions.get("walking").speed == 2F, "the config below is not changed");

        ActionsConfig absent = ActionOverlayMath.merge(base, overlay("swipe", patch));

        check(absent.actions.get("swipe") != null && absent.actions.get("swipe").name.equals("swipe") && absent.actions.get("swipe").speed == 0.5F,
            "a slot the layer below does not list starts from the default one of its role");

        ActionsConfig empty = ActionOverlayMath.merge(base, overlay("walking", new ActionConfigPatch()));

        check(empty.equals(base), "a slot with no marked field changes nothing");
        check(ActionOverlayMath.merge(base, new ActionsOverlay()).equals(base), "an empty overlay changes nothing");
        check(ActionOverlayMath.merge(base, (ActionsOverlay) null).equals(base), "no overlay changes nothing");

        ActionConfigPatch first = new ActionConfigPatch();
        ActionConfigPatch second = new ActionConfigPatch();

        first.speed = 3F;
        first.fade = 1F;
        second.speed = 4F;

        ActionsConfig stacked = ActionOverlayMath.merge(base, List.of(overlay("walking", first), overlay("walking", second)));

        check(stacked.actions.get("walking").speed == 4F, "of two overlays the last one wins on the field both mark");
        check(stacked.actions.get("walking").fade == 1F, "the first one keeps the field the second does not mark");

        ActionConfigPatch name = new ActionConfigPatch();

        name.name = "limp";

        check(ActionOverlayMath.merge(base, overlay("walking", name)).actions.get("walking").name.equals("limp"), "the animation of a slot can be overridden");
    }

    private static void checkData()
    {
        ActionConfigPatch patch = new ActionConfigPatch();

        patch.speed = 1.5F;
        patch.loop = true;
        patch.syncGroup = "";

        ActionsOverlay overlay = overlay("walking", patch);
        MapType data = overlay.toData();

        check(data.get("walking").asMap().has("speed") && data.get("walking").asMap().has("loop") && data.get("walking").asMap().has("sync_group"),
            "the marked fields are written");
        check(!data.get("walking").asMap().has("fade") && !data.get("walking").asMap().has("name"), "the fields that are not marked are not written");

        ActionsOverlay loaded = new ActionsOverlay();

        loaded.fromData(data);

        check(loaded.equals(overlay), "the data round trip keeps the marks, also a mark equal to the default");
        check(loaded.slots.get("walking").fade == null && loaded.slots.get("walking").speed == 1.5F && "".equals(loaded.slots.get("walking").syncGroup),
            "a field that was not written is not marked after loading; one written empty is");

        ActionsOverlay kept = new ActionsOverlay();

        kept.slots.put("idle", new ActionConfigPatch());
        ActionsOverlay keptLoaded = new ActionsOverlay();

        keptLoaded.fromData(kept.toData());

        check(keptLoaded.slots.containsKey("idle") && keptLoaded.slots.get("idle").isEmpty(), "a slot with no marked field is kept as it is");
        check(keptLoaded.isEmpty() && new ActionsOverlay().isEmpty() && !overlay.isEmpty(), "an overlay is empty when no slot marks a field");

        ActionsOverlay copy = overlay.copy();

        copy.slots.get("walking").speed = 9F;

        check(overlay.slots.get("walking").speed == 1.5F, "a copy of an overlay is independent");
    }

    private static void checkFactory()
    {
        ActionConfigPatch first = new ActionConfigPatch();
        ActionConfigPatch second = new ActionConfigPatch();

        first.speed = 1F;
        second.speed = 2F;

        ActionsOverlay a = overlay("walking", first);
        ActionsOverlay b = overlay("walking", second);

        check(KeyframeFactories.ACTIONS_OVERLAY.interpolate(null, a, b, null, null, 0.9F) == a, "the keys work by steps: the previous key rules");
        check(KeyframeFactories.ACTIONS_OVERLAY.createEmpty().isEmpty(), "a new key marks nothing");

        BaseType bad = new IntType(3);

        check(KeyframeFactories.ACTIONS_OVERLAY.fromData(bad).isEmpty(), "data that is not a map loads as an empty overlay");

        KeyframeFactories.setup();

        check(KeyframeFactories.FACTORIES.get("actions_overlay") == KeyframeFactories.ACTIONS_OVERLAY, "the factory is registered under its type key");
        check(KeyframeFactories.FACTORIES.get("actions_config") == KeyframeFactories.ACTIONS_CONFIG, "the factory of the actions track is untouched");
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void checkTrack()
    {
        OverlayActionsModifier modifier = new OverlayActionsModifier();
        String id = modifier.instanceId.get();
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        check(OverlayActionsTrack.channelOf(maps, id) == null, "no track exists until a key is made");
        check(OverlayActionsTrack.valueAt(null, 0F) == null, "no track is <none>");

        KeyframeChannel channel = maps.getOrCreate(OverlayActionsTrack.pathOf(id), KeyframeFactories.ACTIONS_OVERLAY);
        ActionConfigPatch first = new ActionConfigPatch();
        ActionConfigPatch second = new ActionConfigPatch();

        first.speed = 2F;
        second.name = "limp";
        channel.insert(10F, overlay("walking", first));
        channel.insert(30F, overlay("idle", second));

        KeyframeChannel<ActionsOverlay> found = OverlayActionsTrack.channelOf(maps, id);

        check(found == channel, "the channel is found by the path of the modifier");
        check(OverlayActionsTrack.valueAt(found, 0F).slots.containsKey("walking"), "before the first key the first key rules, as in every channel");
        check(OverlayActionsTrack.valueAt(found, 20F).slots.containsKey("walking") && !OverlayActionsTrack.valueAt(found, 20F).slots.containsKey("idle"),
            "between two keys the previous one rules");
        check(OverlayActionsTrack.valueAt(found, 30F).slots.containsKey("idle") && !OverlayActionsTrack.valueAt(found, 99F).slots.containsKey("walking"),
            "from a key on, that key rules and a slot it does not list is <none>");

        ActionsConfig merged = ActionOverlayMath.merge(base(), OverlayActionsTrack.valueAt(found, 12F));

        check(merged.actions.get("walking").speed == 2F, "the value of the track at a tick feeds the merge");

        ModifierKeyframeMaps loaded = new ModifierKeyframeMaps("modifier_keyframes");

        loaded.fromData(maps.toData());

        KeyframeChannel<ActionsOverlay> again = OverlayActionsTrack.channelOf(loaded, id);

        check(again != null && again.getKeyframes().size() == 2, "the track survives a save and a load");
        check(again != null && OverlayActionsTrack.valueAt(again, 31F).slots.get("idle").name.equals("limp")
            && OverlayActionsTrack.valueAt(again, 11F).slots.get("walking").speed == 2F, "the loaded keys keep their marked fields");
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void keyOverlay(ModifierKeyframeMaps maps, OverlayActionsModifier modifier, float tick, ActionsOverlay value)
    {
        String id = modifier.instanceId.get();
        KeyframeChannel channel = maps.getOrCreate(OverlayActionsTrack.pathOf(id), KeyframeFactories.ACTIONS_OVERLAY);

        channel.insert(tick, value);
    }

    private static ActionsOverlay speedOf(String slot, float speed)
    {
        ActionConfigPatch patch = new ActionConfigPatch();

        patch.speed = speed;

        return overlay(slot, patch);
    }

    private static ActionsConfig apply(ActionsConfig base, ModifierStack stack, ModifierKeyframeMaps maps, float tick)
    {
        return OverlayActionsApplier.apply(base, new LabelForm(), stack, ModifierKeyframeContext.FILM_REPLAY, maps, tick, InstanceContext.ROOT);
    }

    private static void checkApplier()
    {
        ActionsConfig base = base();
        ModifierStack stack = new ModifierStack(ModifiersConstants.CONTEXT_STACK_ID, ModifierStackKind.REPLAY);
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        OverlayActionsModifier lower = new OverlayActionsModifier();
        OverlayActionsModifier upper = new OverlayActionsModifier();

        check(apply(base, stack, maps, 0F) == base, "a stack with no overlay returns the config below itself");
        check(!OverlayActionsApplier.hasOverlay(stack) && !OverlayActionsApplier.hasOverlay(null), "an empty or missing stack has no overlay");

        stack.addModifier(lower);

        check(OverlayActionsApplier.hasOverlay(stack), "a stack with an overlay says so");
        check(apply(base, stack, maps, 0F) == base, "an overlay with no keys changes nothing");
        check(apply(base, stack, null, 0F) == base, "without the keys of a host (the form editor, a live entity) nothing applies");
        check(apply(base, null, maps, 0F) == base, "without a context stack nothing applies");

        keyOverlay(maps, lower, 10F, speedOf("walking", 3F));
        check(apply(base, stack, maps, 12F).actions.get("walking").speed == 3F, "an overlay with a key changes the slot");
        check(base.actions.get("walking").speed == 2F, "the config below is not changed");

        lower.muted.set(true);
        check(apply(base, stack, maps, 12F) == base, "a muted overlay does nothing");
        lower.muted.set(false);
        lower.enabled.set(false);
        check(apply(base, stack, maps, 12F) == base, "an overlay that is switched off does nothing");
        lower.enabled.set(true);

        stack.addModifier(upper);
        keyOverlay(maps, upper, 0F, speedOf("walking", 5F));

        check(apply(base, stack, maps, 12F).actions.get("walking").speed == 5F, "of two overlays the one later in the stack wins");

        ModifierStack reversed = new ModifierStack(ModifiersConstants.CONTEXT_STACK_ID, ModifierStackKind.REPLAY);

        reversed.addModifier(upper);
        reversed.addModifier(lower);

        check(apply(base, reversed, maps, 12F).actions.get("walking").speed == 3F, "and the order of the stack decides it");

        ActionsOverlay none = new ActionsOverlay();

        keyOverlay(maps, upper, 20F, none);

        check(apply(base, stack, maps, 25F).actions.get("walking").speed == 3F, "a key with no slot is <none>: the layer below rules again");
        check(apply(base, stack, maps, 5F).actions.get("walking").speed == 5F, "and before that key the overlay still rules");

        VariablesModifier variables = new VariablesModifier();
        VariableRule rule = new VariableRule("rule");

        rule.targetModifier.set(upper.instanceId.get());
        rule.targetParam.set("enabled");
        rule.mode.set(RuleMode.EVERY_N.id);
        rule.n.set(1);
        rule.value.set(0F);
        variables.rules.addRule(rule);
        stack.addModifier(variables);

        check(apply(base, stack, maps, 5F).actions.get("walking").speed == 3F, "a rule on the switch of an overlay turns it off");
    }

    private static VariableRule rule(VariablesModifier variables, OverlayActionsModifier target, String param, float value)
    {
        VariableRule rule = new VariableRule("rule" + variables.rules.getAllTyped().size());

        rule.targetModifier.set(target.instanceId.get());
        rule.targetParam.set(param);
        rule.mode.set(RuleMode.EVERY_N.id);
        rule.n.set(1);
        rule.value.set(value);
        variables.rules.addRule(rule);

        return rule;
    }

    private static ActionsConfig applyNamed(ActionsConfig base, ModifierStack stack, ModifierKeyframeMaps maps, float tick, List<String> animations)
    {
        return OverlayActionsApplier.apply(base, new LabelForm(), stack, ModifierKeyframeContext.FILM_REPLAY, maps, tick, InstanceContext.ROOT, () -> animations);
    }

    private static void checkFields()
    {
        List<String> animations = List.of("alt", "idle", "run");
        ActionConfig config = new ActionConfig("idle");

        check(ActionOverlayMath.read(config, "animation", animations) == 2D, "the animation is read as its index plus one");
        check(ActionOverlayMath.read(new ActionConfig("missing"), "animation", animations) == 0D, "an animation the model does not list reads as none");
        check(Double.isNaN(ActionOverlayMath.read(config, "bones", animations)), "a field with no variable reads as NaN");

        ActionOverlayMath.write(config, "animation", 3D, animations);
        check(config.name.equals("run"), "an index writes the animation of that position");
        ActionOverlayMath.write(config, "animation", 0D, animations);
        check(config.name.isEmpty(), "index 0 is no animation");
        ActionOverlayMath.write(config, "animation", 2D, animations);
        ActionOverlayMath.write(config, "animation", 9D, animations);
        ActionOverlayMath.write(config, "animation", -1D, animations);
        check(config.name.equals("idle"), "an index outside the list is ignored");

        ActionOverlayMath.write(config, "speed", 2.5D, animations);
        ActionOverlayMath.write(config, "fade", -4D, animations);
        ActionOverlayMath.write(config, "tick", 2.6D, animations);
        ActionOverlayMath.write(config, "loop", 0.4D, animations);
        ActionOverlayMath.write(config, "smooth", 0.5D, animations);
        ActionOverlayMath.write(config, "priority", 3D, animations);

        check(config.speed == 2.5F && config.fade == 0F && config.tick == 3 && !config.loop && config.smooth && config.priority == 3,
            "numbers are written as they are (fade floored), a switch is on from 0.5");
        check(OverlayActionsVariables.SLOT.parse("limb.walking.fade_out") != null && OverlayActionsVariables.SLOT.parse("limb.walking.fade_out").param().equals("fade_out")
            && OverlayActionsVariables.SLOT.parse("limb.crouching_idle.speed").bone().equals("crouching_idle"), "the variables of a slot are parsed as limb.<slot>.<field>");
        check(OverlayActionsVariables.SLOT.members() == ExposedVariableFamily.Members.ACTIONS
            && OverlayActionsVariables.SLOT.example().equals("limb.<slot>.animation"), "the family has action slots for members");
    }

    private static void checkRules()
    {
        ActionsConfig base = base();
        List<String> animations = List.of("alt", "idle", "run");
        ModifierStack stack = new ModifierStack(ModifiersConstants.CONTEXT_STACK_ID, ModifierStackKind.REPLAY);
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        OverlayActionsModifier lower = new OverlayActionsModifier();
        OverlayActionsModifier upper = new OverlayActionsModifier();
        VariablesModifier variables = new VariablesModifier();

        stack.addModifier(lower);
        stack.addModifier(upper);
        stack.addModifier(variables);

        check(applyNamed(base, stack, maps, 0F, animations) == base, "no key and no rule changes nothing");

        VariableRule speed = rule(variables, lower, "limb.walking.speed", 7F);

        check(applyNamed(base, stack, maps, 0F, animations).actions.get("walking").speed == 7F, "a rule writes a field of a slot with no key");
        check(base.actions.get("walking").speed == 2F, "the config below is not changed by a rule");

        keyOverlay(maps, lower, 0F, speedOf("walking", 3F));
        check(applyNamed(base, stack, maps, 0F, animations).actions.get("walking").speed == 7F, "a rule writes on top of what the key gives");
        check(applyNamed(base, stack, maps, 0F, animations).actions.get("walking").fade == 8F, "and leaves the other fields of the slot");

        speed.targetParam.set("limb.swipe.speed");
        check(applyNamed(base, stack, maps, 0F, animations).actions.get("swipe").speed == 7F, "a rule on a slot the layers below do not list starts from its default");

        speed.targetParam.set("limb.walking.animation");
        speed.value.set(3F);
        check(applyNamed(base, stack, maps, 0F, animations).actions.get("walking").name.equals("run"), "a rule changes the animation by index");
        speed.value.set(0F);
        check(applyNamed(base, stack, maps, 0F, animations).actions.get("walking").name.isEmpty(), "index 0 switches the slot off");
        speed.value.set(9F);
        check(applyNamed(base, stack, maps, 0F, animations).actions.get("walking").name.equals("walk"), "an index outside the list leaves the animation");

        speed.targetParam.set("limb.walking.loop");
        speed.value.set(1F);
        check(applyNamed(base, stack, maps, 0F, animations).actions.get("walking").loop, "a rule turns a switch on");

        speed.targetParam.set("limb.walking.speed");
        speed.value.set(7F);
        keyOverlay(maps, upper, 0F, speedOf("walking", 5F));
        check(applyNamed(base, stack, maps, 0F, animations).actions.get("walking").speed == 5F, "an overlay above wins over the rule of one below on the field it marks");

        upper.enabled.set(false);
        check(applyNamed(base, stack, maps, 0F, animations).actions.get("walking").speed == 7F, "a switched-off overlay leaves its key out");
        lower.enabled.set(false);
        check(applyNamed(base, stack, maps, 0F, animations) == base, "and a switched-off overlay leaves its rules out");
        lower.enabled.set(true);
        upper.enabled.set(true);

        speed.targetParam.set("limb.bp.walking.speed");
        check(applyNamed(base, stack, maps, 0F, animations).actions.get("walking").speed == 5F, "a variable that is not of the family is ignored");
        speed.targetParam.set("limb.self.speed");
        check(applyNamed(base, stack, maps, 0F, animations).actions.get("walking").speed == 5F, "the base of the form is not a slot");
    }

    /** The decision of AO5b: a copy needs a variant only when its config read at its instance differs from the root one at the same tick. */
    private static void checkPerCopy()
    {
        ActionsConfig base = base();
        ModifierStack stack = new ModifierStack(ModifiersConstants.CONTEXT_STACK_ID, ModifierStackKind.REPLAY);
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        OverlayActionsModifier overlay = new OverlayActionsModifier();
        VariablesModifier variables = new VariablesModifier();

        stack.addModifier(overlay);
        stack.addModifier(variables);
        keyOverlay(maps, overlay, 10F, speedOf("walking", 3F));

        InstanceContext first = InstanceContext.builder(null, 1, 4).timeOffset(5D).build();
        InstanceContext last = InstanceContext.builder(null, 3, 4).timeOffset(15D).build();

        ActionsConfig root = OverlayActionsApplier.apply(base, new LabelForm(), stack, ModifierKeyframeContext.FILM_REPLAY, maps, 20F, InstanceContext.ROOT);
        ActionsConfig own = OverlayActionsApplier.apply(base, new LabelForm(), stack, ModifierKeyframeContext.FILM_REPLAY, maps, 20F, last);

        check(root.equals(own), "a difference that comes from time alone (a key) is the same for the copy and the root: no variant");

        VariableRule curve = new VariableRule("curve");

        curve.targetModifier.set(overlay.instanceId.get());
        curve.targetParam.set("limb.walking.speed");
        curve.mode.set(RuleMode.CURVE.id);
        curve.fromValue.set(1F);
        curve.toValue.set(5F);
        variables.rules.addRule(curve);

        ActionsConfig rootRule = OverlayActionsApplier.apply(base, new LabelForm(), stack, ModifierKeyframeContext.FILM_REPLAY, maps, 20F, InstanceContext.ROOT);
        ActionsConfig firstRule = OverlayActionsApplier.apply(base, new LabelForm(), stack, ModifierKeyframeContext.FILM_REPLAY, maps, 20F, first);
        ActionsConfig lastRule = OverlayActionsApplier.apply(base, new LabelForm(), stack, ModifierKeyframeContext.FILM_REPLAY, maps, 20F, last);

        check(rootRule.actions.get("walking").speed == 1F, "a rule over the place of the copy gives the root the start of the curve");
        check(!firstRule.equals(rootRule) && !lastRule.equals(rootRule), "and a copy a config of its own: it needs a variant");
        check(lastRule.actions.get("walking").speed == 5F && firstRule.actions.get("walking").speed > 1F && firstRule.actions.get("walking").speed < 5F,
            "each copy has the value of its place");

        ActionsConfig again = OverlayActionsApplier.apply(base, new LabelForm(), stack, ModifierKeyframeContext.FILM_REPLAY, maps, 20F, last);

        check(again.equals(lastRule), "the same copy at the same time gives an equal config, so its variant is not reconfigured");
    }

    private static void checkOwner()
    {
        check(OverlayActionsApplier.ownsStack(ModifierKeyframeContext.FILM_REPLAY, false), "the root form of a replay owns its stack");
        check(!OverlayActionsApplier.ownsStack(ModifierKeyframeContext.FILM_REPLAY, true), "a form nested in a replay does not");
        check(OverlayActionsApplier.ownsStack(ModifierKeyframeContext.ANIMATION_STATE, false), "the form a state is on owns the stack of the state");
        check(OverlayActionsApplier.ownsStack(ModifierKeyframeContext.ANIMATION_STATE, true), "also when it is nested: the state is its own");
    }

    private static boolean hasKey(KeyframeChannel<?> channel, float tick)
    {
        if (channel != null)
        {
            for (Keyframe<?> key : channel.getKeyframes())
            {
                if (Math.abs(key.getTick() - tick) < 1.0E-3F)
                {
                    return true;
                }
            }
        }

        return false;
    }

    /**
     * The column of the timeline: the {@code enabled} parent key and the track of the actions as its child row, kept together by the
     * shared {@code ModifierKeyframeColumnSync} like the parameters of every other modifier.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void checkColumn()
    {
        if (ModifierRegistry.INSTANCE.get(Link.bbs("overlay_actions")) == null)
        {
            BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);
        }

        IModifierType type = ModifierRegistry.INSTANCE.get(Link.bbs("overlay_actions"));
        OverlayActionsModifier modifier = new OverlayActionsModifier();
        String id = modifier.instanceId.get();
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        check(type.getDopeTrackParams().equals(List.of("actions")) && type.getAnimatableParams().contains("actions"), "the track of the actions is the child row of the package");
        check(modifier.get("actions") instanceof BaseKeyframeFactoryValue<?>, "and a keyable value of the modifier, as every parameter is");
        check(!type.showsDopeParam(modifier, "actions") && type.showsDopeParam(modifier, "other"), "the timeline builds that sheet itself");

        /* A child key makes its parent */
        KeyframeChannel child = maps.getOrCreate(OverlayActionsTrack.pathOf(id), KeyframeFactories.ACTIONS_OVERLAY);

        child.insert(10F, speedOf("walking", 3F));
        ModifierKeyframeColumnSync.ensureColumnOnInsert(maps, id, modifier, type, "actions", 10F);

        KeyframeChannel parent = maps.get(ModifierKeyframePaths.path(id, "enabled"));

        check(hasKey(parent, 10F), "a key of the actions seeds the parent key at its tick");

        /* A parent key seeds its child, with a copy of the value the track has there */
        ModifierKeyframeColumnSync.ensureParentAt(maps, id, modifier, 20F);
        ModifierKeyframeColumnSync.ensureColumnOnInsert(maps, id, modifier, type, "enabled", 20F);

        check(hasKey(child, 20F), "a parent key seeds the child key at its tick");

        ActionsOverlay first = (ActionsOverlay) ((Keyframe) child.getKeyframes().get(0)).getValue();
        ActionsOverlay second = (ActionsOverlay) ((Keyframe) child.getKeyframes().get(1)).getValue();

        check(first.equals(second) && first != second, "the seeded key holds a copy: two keys never share one value");

        second.slots.get("walking").speed = 9F;

        check(first.slots.get("walking").speed == 3F, "so editing the new key does not change the one before it");

        /* Moving the parent moves the child */
        ModifierKeyframeColumnSync.moveChildrenWithParent(maps, id, type, 20F, 5F);

        check(hasKey(child, 25F) && !hasKey(child, 20F), "moving the parent column moves the child key with it");

        /* Moving a child binds a parent at the destination and drops the one it left childless */
        ModifierKeyframeColumnSync.ensureParentAt(maps, id, modifier, 40F);
        ModifierKeyframeColumnSync.removeChildlessParentAt(maps, id, type, 25F);

        check(hasKey(parent, 40F) && !hasKey(parent, 25F), "a parent with no child left at its tick is dropped, and the destination has one");

        /* Deleting the parent deletes the child */
        ModifierKeyframeColumnSync.removeChildrenWithParent(maps, id, type, 10F);

        check(!hasKey(child, 10F), "deleting the parent column deletes the child key");
    }

    /** A slot switched off keeps its marks and values but applies none of them, and they come back when it is switched on. */
    private static void checkSlotOff()
    {
        ActionsConfig base = base();
        ActionConfigPatch patch = new ActionConfigPatch();

        patch.speed = 0.5F;
        patch.name = "limp";

        ActionsOverlay overlay = overlay("walking", patch);

        check(ActionOverlayMath.merge(base, overlay).actions.get("walking").name.equals("limp"), "a slot that is on applies its marks");

        patch.active = false;

        check(ActionOverlayMath.merge(base, overlay).equals(base), "a slot that is off applies nothing: the layers below decide it");
        check(overlay.isEmpty() && patch.speed == 0.5F && "limp".equals(patch.name), "an overlay with only a slot off is empty, and the slot keeps its marks");

        ActionsOverlay loaded = new ActionsOverlay();

        loaded.fromData(overlay.toData());

        check(loaded.equals(overlay) && !loaded.slots.get("walking").active && loaded.slots.get("walking").speed == 0.5F, "the off state and the marks survive a save");
        check(overlay.copy().equals(overlay) && !overlay.copy().slots.get("walking").active, "and a copy");

        patch.active = true;

        check(ActionOverlayMath.merge(base, overlay).actions.get("walking").speed == 0.5F, "switched on again it applies what it had");
        check(!overlay.toData().get("walking").asMap().has("active"), "a slot that is on is stored as it always was");
    }

    private static void checkType()
    {
        if (ModifierRegistry.INSTANCE.get(Link.bbs("overlay_actions")) == null)
        {
            BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);
        }

        IModifierType type = ModifierRegistry.INSTANCE.get(Link.bbs("overlay_actions"));

        check(type != null && type.getId().equals(OverlayActionsModifierType.ID), "the type is registered");

        if (type == null)
        {
            return;
        }

        check(type.create() instanceof OverlayActionsModifier, "the type creates its modifier");
        check(type.getSupportedScopes().equals(List.of(ModifierScope.FORM)), "the type has the Form scope only");
        check(!type.supportsEnvelope() && type.getAnimatableParams().equals(List.of("enabled", "actions")), "the type has no envelope and keys the switch and the track of the actions");
        check(type.getVariableFamilies().equals(List.of(OverlayActionsVariables.SLOT)), "the type exposes the family of its slots");
        check(type.supportsStack(ModifierStackKind.REPLAY) && type.supportsStack(ModifierStackKind.STATE), "it lives in a film replay and in an animation state");
        check(!type.supportsStack(ModifierStackKind.FORM) && !type.supportsStack(ModifierStackKind.CLIP), "it never lives in a form or in the clip workspace");

        FormCapabilities model = new FormCapabilities("bbs:model", true, false, Set.of());
        FormCapabilities label = new FormCapabilities("bbs:label", false, false, Set.of());

        check(type.evaluateFormSupport(model).isOk(), "a model form is supported");
        check(!type.evaluateFormSupport(label).isOk() && !type.evaluateFormSupport(null).isOk(), "another form gets the notice that there is nothing to drive");
    }

    public static void main(String[] args)
    {
        /* A form reads the settings when it is made */
        BBSSettings.register(new SettingsBuilder(null, "bbs", new File(System.getProperty("java.io.tmpdir"), "action-overlay-check.json")));

        checkPatch();
        checkMerge();
        checkData();
        checkFactory();
        checkTrack();
        checkApplier();
        checkFields();
        checkRules();
        checkPerCopy();
        checkOwner();
        checkColumn();
        checkSlotOff();
        checkType();

        if (failures > 0)
        {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }

        System.out.println("ActionOverlayCheck ok");
    }
}
