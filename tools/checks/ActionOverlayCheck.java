import mchorse.bbs_mod.cubic.animation.ActionConfig;
import mchorse.bbs_mod.cubic.animation.ActionConfigPatch;
import mchorse.bbs_mod.cubic.animation.ActionOverlayMath;
import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.cubic.animation.ActionsOverlay;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.FormCapabilities;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.overlay.OverlayActionsModifier;
import mchorse.bbs_mod.modifiers.overlay.OverlayActionsModifierType;
import mchorse.bbs_mod.modifiers.overlay.OverlayActionsTrack;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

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

        BaseType bad = new mchorse.bbs_mod.data.types.IntType(3);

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
        ModifierKeyframeBank bank = maps.getActiveBank(id);

        check(OverlayActionsTrack.channelOf(maps, id, bank) == null, "no track exists until a key is made");
        check(OverlayActionsTrack.valueAt(null, 0F) == null, "no track is <none>");

        KeyframeChannel channel = maps.getOrCreate(OverlayActionsTrack.pathOf(id, bank), KeyframeFactories.ACTIONS_OVERLAY);
        ActionConfigPatch first = new ActionConfigPatch();
        ActionConfigPatch second = new ActionConfigPatch();

        first.speed = 2F;
        second.name = "limp";
        channel.insert(10F, overlay("walking", first));
        channel.insert(30F, overlay("idle", second));

        KeyframeChannel<ActionsOverlay> found = OverlayActionsTrack.channelOf(maps, id, bank);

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

        KeyframeChannel<ActionsOverlay> again = OverlayActionsTrack.channelOf(loaded, id, loaded.getActiveBank(id));

        check(again != null && again.getKeyframes().size() == 2, "the track survives a save and a load");
        check(again != null && OverlayActionsTrack.valueAt(again, 31F).slots.get("idle").name.equals("limp")
            && OverlayActionsTrack.valueAt(again, 11F).slots.get("walking").speed == 2F, "the loaded keys keep their marked fields");
    }

    private static void checkType()
    {
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);

        IModifierType type = ModifierRegistry.INSTANCE.get(Link.bbs("overlay_actions"));

        check(type != null && type.getId().equals(OverlayActionsModifierType.ID), "the type is registered");

        if (type == null)
        {
            return;
        }

        check(type.create() instanceof OverlayActionsModifier, "the type creates its modifier");
        check(type.getSupportedScopes().equals(List.of(mchorse.bbs_mod.modifiers.model.ModifierScope.FORM)), "the type has the Form scope only");
        check(!type.supportsEnvelope() && type.getAnimatableParams().equals(List.of("enabled")), "the type has no envelope and only the switch is animatable");
        check(type.supportsStack(ModifierStackKind.REPLAY) && type.supportsStack(ModifierStackKind.STATE), "it lives in a film replay and in an animation state");
        check(!type.supportsStack(ModifierStackKind.FORM) && !type.supportsStack(ModifierStackKind.CLIP), "it never lives in a form or in the clip workspace");

        FormCapabilities model = new FormCapabilities("bbs:model", true, false, Set.of());
        FormCapabilities label = new FormCapabilities("bbs:label", false, false, Set.of());

        check(type.evaluateFormSupport(model).isOk(), "a model form is supported");
        check(!type.evaluateFormSupport(label).isOk() && !type.evaluateFormSupport(null).isOk(), "another form gets the notice that there is nothing to drive");
    }

    public static void main(String[] args)
    {
        checkPatch();
        checkMerge();
        checkData();
        checkFactory();
        checkTrack();
        checkType();

        if (failures > 0)
        {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }

        System.out.println("ActionOverlayCheck ok");
    }
}
