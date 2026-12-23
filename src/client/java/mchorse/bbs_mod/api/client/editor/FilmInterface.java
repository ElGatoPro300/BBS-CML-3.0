package mchorse.bbs_mod.api.client.editor;

import mchorse.bbs_mod.api.Experimental;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * Which bars the film editor has around its dock, and what an addon adds to them. Start from {@link #DEFAULT} and change
 * what is needed with the {@code with} methods.
 *
 * <p>The menu bar is the way to the settings and to the other editors: an interface without it needs icons for them.</p>
 *
 * @param menuBar the menu bar of the dashboard, while the film editor is the open panel
 * @param tabs the strip with the open projects
 * @param sideBar where the column of icons is; it has the list of films and the save button
 * @param gizmoBar the gizmo buttons of the preview; the preview takes their room when they are not there
 * @param sideIcons makes the elements that go after the ones of the column, 20 pixels wide
 * @param previewIcons makes the elements that go after the buttons under the preview
 */
@Experimental
public record FilmInterface(boolean menuBar, boolean tabs, SideBar sideBar, boolean gizmoBar,
    Function<UIFilmPanel, List<? extends UIElement>> sideIcons, Function<UIFilmPanel, List<? extends UIElement>> previewIcons)
{
    /** The interface of BBS */
    public static final FilmInterface DEFAULT = new FilmInterface(true, true, SideBar.NONE, true, (panel) -> List.of(), (panel) -> List.of());

    public FilmInterface
    {
        Objects.requireNonNull(sideBar, "Side bar");
        Objects.requireNonNull(sideIcons, "Side icons");
        Objects.requireNonNull(previewIcons, "Preview icons");
    }

    public FilmInterface withMenuBar(boolean menuBar)
    {
        return new FilmInterface(menuBar, this.tabs, this.sideBar, this.gizmoBar, this.sideIcons, this.previewIcons);
    }

    public FilmInterface withTabs(boolean tabs)
    {
        return new FilmInterface(this.menuBar, tabs, this.sideBar, this.gizmoBar, this.sideIcons, this.previewIcons);
    }

    public FilmInterface withSideBar(SideBar sideBar, Function<UIFilmPanel, List<? extends UIElement>> icons)
    {
        return new FilmInterface(this.menuBar, this.tabs, sideBar, this.gizmoBar, icons, this.previewIcons);
    }

    public FilmInterface withGizmoBar(boolean gizmoBar)
    {
        return new FilmInterface(this.menuBar, this.tabs, this.sideBar, gizmoBar, this.sideIcons, this.previewIcons);
    }

    public FilmInterface withPreviewIcons(Function<UIFilmPanel, List<? extends UIElement>> icons)
    {
        return new FilmInterface(this.menuBar, this.tabs, this.sideBar, this.gizmoBar, this.sideIcons, icons);
    }

    public enum SideBar
    {
        NONE,
        LEFT,
        RIGHT
    }
}
