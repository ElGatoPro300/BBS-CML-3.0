package mchorse.bbs_mod.ui.film.toolbar.sections;

import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.FilmTransportActions;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.markers.FilmMarkerActions;
import mchorse.bbs_mod.ui.film.toolbar.ToolbarItem;
import mchorse.bbs_mod.ui.film.toolbar.ToolbarSection;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.KeyCombo;

import java.util.function.BooleanSupplier;

/** Playback controls of the replay timeline. */
public final class ReplaySections
{
    private ReplaySections()
    {}

    public static ToolbarSection replay(UIFilmPanel panel)
    {
        BooleanSupplier editing = () -> panel.getData() != null && !panel.isFlying();
        BooleanSupplier loaded = () -> panel.getData() != null;

        return new ToolbarSection(UIKeys.TIMELINE_TOOLBAR_REPLAY, Icons.PLAY).add(
            item(Keys.PLAUSE, Icons.PLAY, () -> FilmTransportActions.togglePlayback(panel), editing),
            ToolbarItem.separator(),
            item(Keys.NEXT, Icons.FRAME_NEXT, () -> FilmTransportActions.step(panel, 1), editing),
            item(Keys.PREV, Icons.FRAME_PREV, () -> FilmTransportActions.step(panel, -1), editing),
            item(Keys.JUMP_FORWARD, Icons.SHIFT_FORWARD, () -> FilmTransportActions.jump(panel, 1), editing),
            item(Keys.JUMP_BACKWARD, Icons.SHIFT_BACKWARD, () -> FilmTransportActions.jump(panel, -1), editing),
            ToolbarItem.separator(),
            item(Keys.NEXT_CLIP, Icons.FORWARD, () -> FilmTransportActions.nextClip(panel), editing),
            item(Keys.PREV_CLIP, Icons.BACKWARD, () -> FilmTransportActions.previousClip(panel), editing),
            ToolbarItem.separator(),
            item(Keys.MARKER_ADD, Icons.BOOKMARK, () -> FilmMarkerActions.addAtCursor(panel), () -> !panel.isFlying() && FilmMarkerActions.canEdit(panel)),
            item(Keys.MARKER_NEXT, Icons.ARROW_RIGHT, () -> FilmMarkerActions.next(panel), editing),
            item(Keys.MARKER_PREV, Icons.ARROW_LEFT, () -> FilmMarkerActions.previous(panel), editing),
            ToolbarItem.separator(),
            item(Keys.FILM_CONTROLLER_RESTART_ACTIONS, Icons.REFRESH, () -> panel.getController().restartActions(), loaded)
        );
    }

    private static ToolbarItem item(KeyCombo combo, Icon icon, Runnable action, BooleanSupplier enabled)
    {
        return ToolbarItem.action(combo.label, action).icon(icon).shortcut(combo).enabledIf(enabled);
    }
}
