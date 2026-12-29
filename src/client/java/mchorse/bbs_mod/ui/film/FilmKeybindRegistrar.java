package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dock.FilmDockLayout;
import mchorse.bbs_mod.ui.film.markers.FilmMarkerActions;
import mchorse.bbs_mod.ui.film.views.ViewKeybinds;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.UIUtils;

import java.util.function.Supplier;

/**
 * Registers film-editor keybinds on {@link UIFilmPanel} (and secret-play PAUSE).
 *
 * <p>Cycle-editors keybind stays on {@link FilmEditorModeController}.</p>
 */
public final class FilmKeybindRegistrar
{
    public interface Host
    {
        UIFilmPanel panel();

        UIFilmPreview preview();

        UIClipsPanel cameraEditor();

        FilmDockLayout dock();

        UIElement secretPlay();

        boolean isFlying();

        boolean canBeSeen();

        boolean hasData();

        void setCursor(int tick);

        int getCursor();

        void undo();

        void redo();

        void toggleFlight();

        FilmEditorModeController editorModes();
    }

    private FilmKeybindRegistrar()
    {}

    public static void register(Host host)
    {
        UIFilmPanel panel = host.panel();
        IKey modes = UIKeys.CAMERA_EDITOR_KEYS_MODES_TITLE;
        IKey editor = UIKeys.CAMERA_EDITOR_KEYS_EDITOR_TITLE;
        IKey looping = UIKeys.CAMERA_EDITOR_KEYS_LOOPING_TITLE;
        Supplier<Boolean> active = () -> !host.isFlying();

        panel.keys().register(Keys.PLAUSE, () -> FilmTransportActions.togglePlayback(host.panel())).active(active).category(editor);
        panel.keys().register(Keys.NEXT_CLIP, () -> FilmTransportActions.nextClip(panel)).active(active).category(editor);
        panel.keys().register(Keys.PREV_CLIP, () -> FilmTransportActions.previousClip(panel)).active(active).category(editor);
        panel.keys().register(Keys.NEXT, () -> FilmTransportActions.step(panel, 1)).active(active).category(editor);
        panel.keys().register(Keys.PREV, () -> FilmTransportActions.step(panel, -1)).active(active).category(editor);
        panel.keys().register(Keys.UNDO, host::undo).category(editor);
        panel.keys().register(Keys.REDO, host::redo).category(editor);
        panel.keys().register(Keys.FLIGHT, host::toggleFlight).active(host::hasData).category(modes);
        panel.keys().register(Keys.CAMERA_ALIGN, () -> panel.getCameraRig().alignToView()).active(host::hasData).category(modes);
        panel.keys().register(Keys.VIEW_CAMERA, () -> panel.getViewNavigation().toggleCamera()).strict()
            .active(() -> host.hasData() && !panel.recorder.isRecording() && !panel.getController().isControlling()).category(modes);
        ViewKeybinds.register(panel.keys(), modes, false, () -> panel.getViewNavigation().isAvailable(),
            (side) -> panel.getViewNavigation().look(side), () -> panel.getViewNavigation().frameSelected());
        panel.keys().register(Keys.LOOPING, () ->
        {
            BBSSettings.editorLoop.set(!BBSSettings.editorLoop.get());

            if (!UIFilmStatusIcons.isActive(panel))
            {
                panel.getContext().notifyInfo(UIKeys.CAMERA_EDITOR_KEYS_LOOPING_TOGGLE_NOTIFICATION);
            }
        }).active(active).category(looping);
        panel.keys().register(Keys.LOOPING_SET_MIN, () -> host.cameraEditor().clips.setLoopMin()).active(active).category(looping);
        panel.keys().register(Keys.LOOPING_SET_MAX, () -> host.cameraEditor().clips.setLoopMax()).active(active).category(looping);
        panel.keys().register(Keys.JUMP_FORWARD, () -> FilmTransportActions.jump(panel, 1)).active(active).category(editor);
        panel.keys().register(Keys.JUMP_BACKWARD, () -> FilmTransportActions.jump(panel, -1)).active(active).category(editor);
        panel.keys().register(Keys.MARKER_ADD, () -> FilmMarkerActions.addAtCursor(panel)).active(() -> !host.isFlying() && FilmMarkerActions.canEdit(panel)).category(editor);
        panel.keys().register(Keys.MARKER_NEXT, () -> FilmMarkerActions.next(panel)).active(() -> !host.isFlying() && host.hasData()).category(editor);
        panel.keys().register(Keys.MARKER_PREV, () -> FilmMarkerActions.previous(panel)).active(() -> !host.isFlying() && host.hasData()).category(editor);
        host.editorModes().registerCycleKeybind(panel, editor, active);
        panel.keys().register(Keys.FILM_CONTROLLER_NEXT_DOCK_TAB, () ->
        {
            if (host.dock().cycleDockStackTab(1))
            {
                UIUtils.playClick();
            }
        }).active(active).category(editor);
        panel.keys().register(Keys.FILM_CONTROLLER_PREV_DOCK_TAB, () ->
        {
            if (host.dock().cycleDockStackTab(-1))
            {
                UIUtils.playClick();
            }
        }).active(active).category(editor);
        panel.keys().register(Keys.DOCK_MAXIMIZE, () ->
        {
            if (host.dock().toggleMaximizeUnderCursor())
            {
                UIUtils.playClick();
            }
        }).active(active).category(editor);
        panel.keys().register(Keys.DOCK_UNDO_LAYOUT, () ->
        {
            if (host.dock().undoLayout())
            {
                UIUtils.playClick();
            }
        }).active(active).category(editor);

        host.secretPlay().keys().register(Keys.PLAUSE, () -> FilmTransportActions.togglePlayback(host.panel()))
            .active(() -> !host.isFlying() && !host.canBeSeen() && host.hasData())
            .category(editor);
    }
}
