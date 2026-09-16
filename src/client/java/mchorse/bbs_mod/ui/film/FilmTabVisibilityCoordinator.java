package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.ui.dashboard.panels.tabs.DataTab;
import mchorse.bbs_mod.ui.dock.DockStackInfo;
import mchorse.bbs_mod.ui.dock.FilmDockLayout;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

import java.util.Map;

/**
 * Shows/hides dock panels and selection chrome based on whether the current tab has a film.
 */
public final class FilmTabVisibilityCoordinator
{
    public interface Host
    {
        DataTab currentDataTab();

        Map<String, UIElement> panelById();

        FilmDockLayout dock();

        UIFilmSelectionPanel selectionPanel();

        UIElement iconBar();

        void updateMainEditorVisibility(boolean hasFilm);

        String mainPanelId();

        String editAreaPanelId();
    }

    private final Host host;

    public FilmTabVisibilityCoordinator(Host host)
    {
        this.host = host;
    }

    public boolean hasFilmInCurrentTab()
    {
        DataTab tab = this.host.currentDataTab();

        return tab != null && tab.dataId != null;
    }

    public boolean isMainPanelActive()
    {
        DockStackInfo mainStack = this.host.dock().getDockStackByPanelId().get(this.host.mainPanelId());

        return mainStack == null || this.host.mainPanelId().equals(mainStack.activePanelId);
    }

    public boolean isEditAreaPanelActive()
    {
        DockStackInfo editAreaStack = this.host.dock().getDockStackByPanelId().get(this.host.editAreaPanelId());

        return editAreaStack == null || this.host.editAreaPanelId().equals(editAreaStack.activePanelId);
    }

    public void updateTabVisibility()
    {
        boolean hasFilm = this.hasFilmInCurrentTab();
        String mainId = this.host.mainPanelId();

        if (!hasFilm)
        {
            for (UIElement panel : this.host.panelById().values())
            {
                panel.setVisible(false);
            }
        }
        else
        {
            for (Map.Entry<String, UIElement> entry : this.host.panelById().entrySet())
            {
                boolean active = mainId.equals(entry.getKey()) || this.host.dock().isDockPanelActive(entry.getKey());

                entry.getValue().setVisible(active);
            }
        }

        this.host.updateMainEditorVisibility(hasFilm);
        this.host.dock().updateDragHandleVisibility(hasFilm);

        this.host.selectionPanel().setVisible(!hasFilm);
        this.host.iconBar().setVisible(hasFilm);
    }
}
