package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.toolbar.ToolbarItem;
import mchorse.bbs_mod.ui.film.toolbar.ToolbarSection;
import mchorse.bbs_mod.ui.film.toolbar.modes.ViewportPointInteraction;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Vector3d;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Places actors by clicking the viewport. */
final class ReplayActorSection
{
    private ReplayActorSection()
    {}

    static ToolbarSection build(UIReplaysEditor editor, UIFilmPanel film)
    {
        BooleanSupplier viewport = () -> film.getData() != null && !film.isFlying() && film.preview.canBeSeen();
        ToolbarItem add = ToolbarItem.action(UIKeys.TIMELINE_TOOLBAR_ADD_REPLAY_AT_CURSOR, () -> pickPoint(film, UIKeys.TIMELINE_INTERACTION_VIEWPORT_ADD,
            (point) -> editor.replaysList.replays.addReplay(point, 0F, MathUtils.toDeg(film.getCamera().rotation.y))))
            .icon(Icons.ADD)
            .enabledIf(viewport);
        ToolbarItem move = ToolbarItem.action(Keys.FILM_CONTROLLER_MOVE_REPLAY_TO_CURSOR.label, () -> pickPoint(film, UIKeys.TIMELINE_INTERACTION_VIEWPORT_MOVE,
            (point) -> editor.moveReplay(point.x, point.y, point.z)))
            .icon(Icons.POINTER)
            .shortcut(Keys.FILM_CONTROLLER_MOVE_REPLAY_TO_CURSOR)
            .enabledIf(() -> viewport.getAsBoolean() && editor.getReplay() != null);

        for (ToolbarItem item : new ToolbarItem[] {add, move})
        {
            item.disabledReason(() -> viewport.getAsBoolean() ? null : UIKeys.TIMELINE_TOOLBAR_DISABLED_VIEWPORT_HIDDEN);
        }

        return new ToolbarSection(UIKeys.TIMELINE_TOOLBAR_ACTOR, Icons.PLAYER).add(add, move);
    }

    private static void pickPoint(UIFilmPanel film, IKey hint, Consumer<Vector3d> action)
    {
        film.preview.getInteractions().enter(new ViewportPointInteraction(hint, film.preview::getViewport,
            (context) -> ReplayViewportInput.traceWorld(film, context, film.preview.getViewport()), action));
    }
}
