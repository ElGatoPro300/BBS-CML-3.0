import mchorse.bbs_mod.ui.film.pov.UIStatusEffectOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.client.hud.BossBarTracks;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.PovOverlayTracks;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.pov.PovOverlayMenus;
import mchorse.bbs_mod.ui.film.pov.PovTimelineSheets;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor.ReplayCategory;
import mchorse.bbs_mod.ui.forms.editors.UIFormUndoHandler;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.context.UISimpleContextMenu;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIBossBarChoiceKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIKeyframeFactory;
import mchorse.bbs_mod.ui.utils.context.ContextAction;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;

import java.util.ArrayList;
import java.util.List;

/** Exercises the actual native menu/picker and dynamic ValueList undo rather than direct row construction. */
public final class PovUiClientCheckOverlays
{
    /** The picker's rows are private records, found by the id they print; picking one closes the picker. */
    @SuppressWarnings("unchecked")
    private static void pickStatusEffect(UIBaseMenu menu, String id)
    {
        UIList<Object> list = menu.getRoot().getChildren(UIStatusEffectOverlayPanel.class).getFirst().getChildren(UIList.class).getFirst();
        Object row = list.getList().stream().filter(entry -> entry.toString().contains("[id=" + id + ",")).findFirst().orElseThrow();
        list.callback.accept(List.of(row));
    }

    public static UIElement prepare(UIBaseMenu menu)
    {
        require(BossBarTracks.optionLabel("palette", 99).get().equals(UIKeys.BOSS_BAR.get("palette_6").get())
            && BossBarTracks.optionLabel("style", -1).get().equals(UIKeys.BOSS_BAR.get("solid").get()),
            "Older numeric boss keys produced an unresolved choice label");
        Replay replay = new Replay("authored-overlays");
        UIFormUndoHandler undo = new UIFormUndoHandler(menu.main);
        replay.preCallback(undo::handlePreValues);
        ContextMenuManager actions = new ContextMenuManager();
        PovOverlayMenus.add(actions, menu.context, replay, 25, null, () -> {});
        action(actions, "add_boss_bar").run();
        undo.submitUndo();
        require(replay.pov.overlays.bosses.getList().size() == 1, "Native boss menu did not author a row");
        undo.getUndoManager().undo(replay);
        require(replay.pov.overlays.bosses.getList().isEmpty(), "Native boss row creation undo failed");
        undo.getUndoManager().redo(replay);
        require(replay.pov.overlays.bosses.getList().size() == 1, "Native boss row creation redo failed");
        action(actions, "add_status_effect").run();
        pickStatusEffect(menu, "minecraft:speed");
        PovOverlayTracks.Effect effect = replay.pov.overlays.effects.getList().getFirst();
        require(effect.source.get().equals("minecraft:speed") && !effect.active(24F) && !effect.expired(25F)
            && !effect.expired(224F) && effect.expired(225F), "Authored status row lost source-local activation/expiry");
        undo.submitUndo();
        List<UIKeyframeSheet> sheets = new ArrayList<>();
        PovTimelineSheets.add(replay, sheets, ReplayCategory.POV_ACTIONS);
        UIKeyframeSheet clicked = sheets.stream().filter(sheet -> sheet.channel == effect.amplifier).findFirst().orElseThrow();
        ContextMenuManager removal = new ContextMenuManager();
        PovOverlayMenus.add(removal, menu.context, replay, 25, clicked, () -> {});
        action(removal, "remove_overlay").run();
        undo.submitUndo();
        require(replay.pov.overlays.effects.getList().isEmpty(), "Native overlay removal did not remove its clicked row");
        undo.getUndoManager().undo(replay);
        require(replay.pov.overlays.effects.getList().size() == 1, "Native overlay row removal undo failed");
        undo.getUndoManager().redo(replay);
        require(replay.pov.overlays.effects.getList().isEmpty(), "Native overlay row removal redo failed");
        undo.getUndoManager().undo(replay);
        Replay copy = new Replay("overlay-copy");
        copy.fromData(replay.toData());
        require(copy.pov.overlays.effects.getList().size() == 1 && copy.pov.overlays.bosses.getList().size() == 1
            && copy.pov.overlays.effects.getList().getFirst().source.get().equals("minecraft:speed"), "Authored overlay rows did not persist");
        UIElement view = new UIElement();
        UIElement buttons = new UIElement();
        buttons.relative(view).w(1F).h(20).row(4);
        for (ContextAction action : removal.actions) buttons.add(new UIButton(action.label, button -> {}));
        UIKeyframes keys = new UIKeyframes(key -> {});
        sheets.clear();
        PovTimelineSheets.add(copy, sheets, ReplayCategory.POV_ACTIONS);
        for (UIKeyframeSheet sheet : sheets) keys.addSheet(sheet);
        PovOverlayTracks.Boss boss = copy.pov.overlays.bosses.getList().getFirst();
        keys.getGraph().selectKeyframe(boss.content.palette.track.get(0));
        UIKeyframeFactory<?> palette = UIKeyframeFactory.createPanel(boss.content.palette.track.get(0), keys);
        require(palette instanceof UIBossBarChoiceKeyframeFactory, "Native boss palette opened as an unlabelled number");
        menu.main.add(palette);
        UIButton choose = palette.getChildren(UIButton.class).getFirst();
        choose.callback.accept(choose);
        ((UISimpleContextMenu) menu.context.contextMenu).actions.getList().get(5).runnable.run();
        menu.context.closeContextMenu();
        require(boss.content.palette.track.get(0).getValue() == 5D, "Native boss palette choice did not author its keyframe");
        palette.removeFromParent();
        keys.getGraph().selectKeyframe(boss.content.style.track.get(0));
        require(UIKeyframeFactory.createPanel(boss.content.style.track.get(0), keys) instanceof UIBossBarChoiceKeyframeFactory,
            "Native boss segmentation opened as an unlabelled number");
        keys.relative(view).y(25).w(1F).h(1F, -25);
        view.add(buttons, keys);
        menu.main.add(view);
        System.out.println("PASS: actual authored boss/status menus and registry picker, source-local expiry, row add/remove undo/redo and persistence");
        return view;
    }

    private static Runnable action(ContextMenuManager menu, String key)
    {
        return menu.actions.stream().filter(action -> action.label.get().equals(UIKeys.POV.get(key).get())).findFirst().orElseThrow().runnable;
    }

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }
}
