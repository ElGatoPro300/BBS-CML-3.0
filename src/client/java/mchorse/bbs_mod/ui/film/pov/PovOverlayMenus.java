package mchorse.bbs_mod.ui.film.pov;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.PovOverlayTracks;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import net.minecraft.core.registries.BuiltInRegistries;

import java.util.UUID;

/** Authored dynamic overlay rows share the existing replay channels, context menu and undo. */
public final class PovOverlayMenus
{
    public static void add(ContextMenuManager menu, UIContext context, Replay replay, int tick,
        UIKeyframeSheet clicked, Runnable refresh)
    {
        if (replay == null) return;
        menu.action(Icons.ADD, UIKeys.POV.get("add_status_effect"), () ->
        {
            UIListOverlayPanel picker = new UIListOverlayPanel(UIKeys.POV.get("add_status_effect"), id ->
            {
                BaseValue.edit(replay.pov.overlays.effects, IValueListener.FLAG_UNMERGEABLE, rows ->
                {
                    PovOverlayTracks.Effect row = rows.getOrCreate(id);
                    row.visible.insert(tick, true);
                    row.duration.insert(tick, 200);
                    row.amplifier.insert(tick, 0);
                    row.ambient.insert(tick, false);
                    row.icon.insert(tick, true);
                });
                refresh.run();
            });
            picker.addValues(BuiltInRegistries.MOB_EFFECT.keySet().stream().map(Object::toString).sorted().toList());
            UIOverlay.addOverlay(context, picker, 300, 0.7F);
        });
        menu.action(Icons.ADD, UIKeys.POV.get("add_boss_bar"), () ->
        {
            BaseValue.edit(replay.pov.overlays.bosses, IValueListener.FLAG_UNMERGEABLE, rows ->
            {
                PovOverlayTracks.Boss row = rows.getOrCreate(UUID.randomUUID().toString());
                row.visible.insert(tick, true);
                row.content.properties().forEach(property -> property.seed());
            });
            refresh.run();
        });
        BaseValue value = clicked == null ? null : clicked.channel;
        while (value != null && !(value instanceof PovOverlayTracks.Row)) value = value.getParent();
        if (value instanceof PovOverlayTracks.Row row)
        {
            menu.action(Icons.REMOVE, UIKeys.POV.get("remove_overlay"), () ->
            {
                if (row.getParent() instanceof PovOverlayTracks.Rows<?> rows)
                {
                    BaseValue.edit(rows, IValueListener.FLAG_UNMERGEABLE, edited ->
                    {
                        edited.getAllTyped().remove(row);
                        edited.sync();
                    });
                    refresh.run();
                }
            });
        }
    }

    private PovOverlayMenus()
    {}
}
