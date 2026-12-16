import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.utils.UIModelOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.film.pov.PovTimelineSheets;
import mchorse.bbs_mod.ui.film.replays.ReplayChannelSheetBuilder;
import mchorse.bbs_mod.ui.film.replays.UIReplayCategoryBar;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor.ReplayCategory;
import mchorse.bbs_mod.ui.forms.editors.UIFormUndoHandler;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeTrackLayout;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIModelKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIPovActiveHandKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIPovItemPoseKeyframeFactory;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Pose;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/** Every direct native hand channel is editable, with model and held-item pose inspectors. */
public final class PovUiClientCheckHandTracks
{
    private static UIReplayCategoryBar checkNavigation()
    {
        AtomicReference<ReplayCategory> channels = new AtomicReference<>(ReplayCategory.MODEL);
        AtomicReference<ReplayCategory> selected = new AtomicReference<>(ReplayCategory.POV_HUD);
        UIReplayCategoryBar channelTabs = new UIReplayCategoryBar(channels::get, channels::set, false);
        UIReplayCategoryBar tabs = new UIReplayCategoryBar(selected::get, selected::set, true);
        List<ReplayCategory> pov = UIReplayCategoryBar.categories(true);

        if (pov.stream().anyMatch((category) -> !category.isPov())
            || UIReplayCategoryBar.categories(false).stream().anyMatch(ReplayCategory::isPov))
        {
            throw new AssertionError("The POV and Channels bars share categories");
        }

        for (int i = 0; i < pov.size(); i++)
        {
            UIIcon tab = (UIIcon) tabs.getTab(i);

            tab.callback.accept(tab);

            if (selected.get() != pov.get(i)) throw new AssertionError("A POV tab did not open its category: " + pov.get(i));
        }

        if (channels.get() != ReplayCategory.MODEL) throw new AssertionError("Picking POV tabs moved the Channels panel");
        UIIcon first = (UIIcon) channelTabs.getTab(0);
        first.callback.accept(first);
        if (channels.get() != UIReplayCategoryBar.categories(false).get(0) || selected.get() != pov.get(pov.size() - 1))
        {
            throw new AssertionError("The Channels bar did not pick for its own panel only");
        }

        Replay replay = new Replay("pov-navigation");
        replay.pov.enabled.set(true);
        ModelForm form = new ModelForm();
        replay.form.set(form);
        replay.pov.hand.poseTracks.registerChannel("pose.bones.right_arm", KeyframeFactories.POSE_TRANSFORM);
        ReplayChannelSheetBuilder.Result hands = ReplayChannelSheetBuilder.build(replay, ReplayCategory.POV_HAND);
        UIKeyframeSheet pose = hands.sheets.stream().filter(sheet -> sheet.channel == replay.pov.hand.pose).findFirst().orElseThrow();
        if (hands.poseTabs.get(pose).stream().noneMatch(sheet -> sheet.channel == replay.pov.hand.poseTracks.get("pose.bones.right_arm")))
            throw new AssertionError("POV bone tracks are not disclosed below their hand pose");
        ReplayChannelSheetBuilder.Result hud = ReplayChannelSheetBuilder.build(replay, ReplayCategory.POV_HUD);
        UIKeyframeSheet layout = hud.sheets.stream().filter(sheet -> sheet.channel == replay.pov.hud.layout).findFirst().orElseThrow();
        if (hud.poseTabs.get(layout).size() != 5) throw new AssertionError("POV HUD layouts lost their common disclosure parent");
        ReplayChannelSheetBuilder.Result all = ReplayChannelSheetBuilder.build(replay, ReplayCategory.POV);
        if (all.sheets.stream().filter(sheet -> sheet.channel == replay.pov.hand.pose).count() != 1
            || all.sheets.stream().filter(sheet -> sheet.channel == replay.pov.hud.layout).count() != 1)
            throw new AssertionError("The POV aggregate did not include each hand and HUD track once");
        if (ReplayChannelSheetBuilder.build(replay, ReplayCategory.ALL).sheets.stream().anyMatch(sheet -> sheet.id.startsWith("pov/")))
            throw new AssertionError("The Channels aggregate included POV data");
        System.out.println("PASS: POV and Channels tabs stay apart, grouped bones/HUD layouts and isolated aggregates");
        selected.set(ReplayCategory.POV_HAND);
        return tabs;
    }

    public static UIElement prepare(UIBaseMenu menu)
    {
        UIReplayCategoryBar navigation = checkNavigation();
        Replay replay = new Replay("hand-tracks");
        ModelForm source = new ModelForm();
        source.model.set("player/steve");
        replay.form.set(source);
        List<UIKeyframeSheet> sheets = new ArrayList<>();
        PovTimelineSheets.add(replay, sheets, ReplayCategory.POV_HAND);
        for (BaseValue value : replay.pov.hand.getAll())
        {
            if (value instanceof KeyframeChannel<?> channel && sheets.stream().noneMatch(sheet -> sheet.channel == channel))
            {
                throw new AssertionError("A native hand channel has no editable timeline sheet: " + channel.getId());
            }
        }
        Pose pose = new Pose();
        pose.get("main");
        pose.get("off");
        replay.pov.hand.itemPose.insert(0F, pose);
        replay.pov.hand.model.insert(0F, "player/steve");
        replay.pov.hand.activeHand.insert(0F, 0);
        UIKeyframes keys = new UIKeyframes(key -> {});
        for (UIKeyframeElement element : UIKeyframeTrackLayout.arrange(sheets, Map.of())) keys.addElement(element);
        keys.getGraph().selectKeyframe(replay.pov.hand.itemPose.get(0));
        UIKeyframeFactory<?> factory = UIKeyframeFactory.createPanel(replay.pov.hand.itemPose.get(0), keys);
        if (!(factory instanceof UIPovItemPoseKeyframeFactory items)
            || !items.poseEditor.groups.getList().containsAll(List.of("main", "off")))
        {
            throw new AssertionError("Held-item poses did not open their two stable native item roots");
        }
        UIFormUndoHandler undo = new UIFormUndoHandler(menu.main);
        replay.preCallback(undo::handlePreValues);
        items.poseEditor.selectBone("main");
        items.poseEditor.transform.setT(Axis.X, 0.5D, 0D, 0D);
        if (replay.pov.hand.itemPose.get(0).getValue().get("main").translate.x != 0.5F
            || replay.pov.hand.itemPose.get(0).getValue().get("off").translate.x != 0F)
        {
            throw new AssertionError("Native item-pose editing changed the wrong held item");
        }
        undo.submitUndo();
        undo.getUndoManager().undo(replay);
        if (replay.pov.hand.itemPose.get(0).getValue().get("main").translate.x != 0F) throw new AssertionError("Held-item pose undo failed");
        undo.getUndoManager().redo(replay);
        if (replay.pov.hand.itemPose.get(0).getValue().get("main").translate.x != 0.5F) throw new AssertionError("Held-item pose redo failed");
        keys.getGraph().selectKeyframe(replay.pov.hand.model.get(0));
        UIKeyframeFactory<?> model = UIKeyframeFactory.createPanel(replay.pov.hand.model.get(0), keys);
        if (!(model instanceof UIModelKeyframeFactory)) throw new AssertionError("The hand model keyframe did not expose a native model picker");
        menu.main.add(model);
        UIButton picker = model.getChildren(UIButton.class).stream().filter(button -> button.label.get().equals(UIKeys.FORMS_EDITOR_MODEL_PICK_MODEL.get())).findFirst().orElseThrow();
        picker.callback.accept(picker);
        UIModelOverlayPanel overlay = menu.getRoot().getChildren(UIModelOverlayPanel.class).getFirst();
        overlay.getChildren(UIStringList.class).getFirst().callback.accept(List.of("emoticons/steve"));
        if (!replay.pov.hand.model.get(0).getValue().equals("emoticons/steve") || !source.model.get().equals("player/steve"))
        {
            throw new AssertionError("Picking a keyframed hand model changed the shared source form");
        }
        overlay.close();
        model.removeFromParent();
        keys.getGraph().selectKeyframe(replay.pov.hand.activeHand.get(0));
        if (!(UIKeyframeFactory.createPanel(replay.pov.hand.activeHand.get(0), keys) instanceof UIPovActiveHandKeyframeFactory))
        {
            throw new AssertionError("Item-use hand state has no localized native choice control");
        }
        keys.getGraph().selectKeyframe(replay.pov.hand.itemPose.get(0));
        UIElement view = new UIElement();
        keys.relative(view).w(0.6F).h(1F);
        UIKeyframeFactory<?> inspector = UIKeyframeFactory.createPanel(replay.pov.hand.itemPose.get(0), keys);
        inspector.relative(view).x(0.6F).w(0.4F).h(1F);
        navigation.relative(view).x(0).y(0).w(0.6F).h(20);
        view.add(keys, inspector, navigation);
        menu.main.add(view);
        System.out.println("PASS: complete native hand sheet coverage, model picker, held-item pose edits and undo/redo");
        return view;
    }
}
