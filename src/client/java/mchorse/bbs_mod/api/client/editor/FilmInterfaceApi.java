package mchorse.bbs_mod.api.client.editor;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.Experimental;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.settings.values.ui.ValueEditorLayout;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;

import java.util.HashSet;

/**
 * Changes the look of the film editor without mixins into it: its bars, with a {@link FilmInterface} registered in
 * {@code RegisterFilmInterfaceEvent}, and the arrangement of its panels, with a {@link FilmLayout}. Client thread only.
 */
@Experimental
public final class FilmInterfaceApi
{
    /** Asks for the {@link FilmInterface} again, after a setting of the addon changed it. Nothing to do with no editor built yet. */
    public static void refresh()
    {
        FilmEditorApi.requireThread();

        UIFilmPanel panel = FilmEditorApi.findPanel();

        if (panel != null)
        {
            panel.interfaceController.refresh();
        }
    }

    /** @return the arrangement of the panels now; keep it to give it back to the user when the addon is turned off */
    public static FilmLayout getLayout()
    {
        FilmEditorApi.requireThread();

        ValueEditorLayout settings = BBSSettings.editorLayoutSettings;

        return new FilmLayout(settings.getFilmLayoutRoot(), settings.getHiddenPanels(ValueEditorLayout.FILM), settings.isDockUnlocked(ValueEditorLayout.FILM));
    }

    /** Arranges the panels and saves it, as if the user had done it: it replaces the layout that the user had. */
    public static void setLayout(FilmLayout layout)
    {
        FilmEditorApi.requireThread();

        ValueEditorLayout settings = BBSSettings.editorLayoutSettings;
        UIFilmPanel panel = FilmEditorApi.findPanel();

        if (panel != null)
        {
            panel.getDock().pushLayoutUndoSnapshot();
        }

        settings.setHiddenPanels(ValueEditorLayout.FILM, new HashSet<>(layout.hiddenPanels()));
        settings.setDockUnlocked(ValueEditorLayout.FILM, layout.unlocked());
        settings.setFilmLayoutRoot(EditorLayoutNode.fromData(layout.root().toData()));

        if (panel != null)
        {
            panel.interfaceController.refreshDock();
        }
    }

    /**
     * Opens the list of actors with their properties in a window over the editor, or closes it. It is for a layout that
     * hides these panels; when the list has a place in the dock, that place is brought to the front instead.
     *
     * @param right the side of the screen the window opens on
     * @return the window, to add keys to it for example, or null when none was opened
     */
    public static UIOverlayPanel toggleActors(boolean right, int width)
    {
        return FilmEditorApi.requireShowing().interfaceController.toggleActors(right, width);
    }

    private FilmInterfaceApi()
    {}
}
