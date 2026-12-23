package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.api.client.editor.FilmInterface;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Puts around the dock of a film editor the bars that the addons ask for. */
public final class FilmInterfaceController
{
    private static final List<Supplier<FilmInterface>> SUPPLIERS = new ArrayList<>();

    private final UIFilmPanel panel;
    /** What the current interface added, to take it away with it */
    private final List<UIElement> added = new ArrayList<>();
    private FilmInterface current = FilmInterface.DEFAULT;
    private UIFilmActorsOverlay actors;

    public static void register(Supplier<FilmInterface> supplier)
    {
        SUPPLIERS.add(supplier);
    }

    private static FilmInterface resolve()
    {
        for (int i = SUPPLIERS.size() - 1; i >= 0; i--)
        {
            FilmInterface result = SUPPLIERS.get(i).get();

            if (result != null)
            {
                return result;
            }
        }

        return FilmInterface.DEFAULT;
    }

    FilmInterfaceController(UIFilmPanel panel)
    {
        this.panel = panel;
    }

    boolean hasMenuBar()
    {
        return this.current.menuBar();
    }

    public void refresh()
    {
        this.apply();
        this.panel.dashboard.syncMenuBar();
        this.panel.requestDockResize();
    }

    /** Without laying out, for an editor that is still being built */
    void apply()
    {
        this.current = resolve();

        this.added.forEach(UIElement::removeFromParent);
        this.added.clear();
        this.mount(this.panel.iconBar, this.current.sideIcons().apply(this.panel));
        this.mount(this.panel.preview.icons, this.current.previewIcons().apply(this.panel));

        this.panel.layoutBars(this.current.tabs(), this.current.sideBar());
        this.panel.preview.setGizmoBarEnabled(this.current.gizmoBar());
    }

    private void mount(UIElement bar, List<? extends UIElement> elements)
    {
        for (UIElement element : elements)
        {
            bar.add(element);
            this.added.add(element);
        }
    }

    public void refreshDock()
    {
        this.panel.dock.clearPanelDragState();
        this.panel.dock.setup(false);
        this.panel.requestDockResize();
    }

    public UIOverlayPanel toggleActors(boolean right, int width)
    {
        if (this.actors != null && this.actors.hasParent())
        {
            this.actors.close();

            return null;
        }

        if (this.panel.dock.getDockStackByPanelId().containsKey(UIFilmPanel.PANEL_REPLAYS_LIST_ID))
        {
            this.panel.focusReplaysListTab();

            return null;
        }

        /* In a window of its own the list is already on screen */
        if (!this.panel.getDockPanels().containsKey(UIFilmPanel.PANEL_REPLAYS_LIST_ID))
        {
            return null;
        }

        this.actors = new UIFilmActorsOverlay(this.panel);

        if (right)
        {
            UIOverlay.addOverlayRight(this.panel.getContext(), this.actors, width);
        }
        else
        {
            UIOverlay.addOverlayLeft(this.panel.getContext(), this.actors, width);
        }

        return this.actors;
    }
}
