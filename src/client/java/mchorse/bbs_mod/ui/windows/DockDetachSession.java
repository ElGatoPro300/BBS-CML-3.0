package mchorse.bbs_mod.ui.windows;

import mchorse.bbs_mod.ui.dock.DockLayoutHost;
import mchorse.bbs_mod.ui.dock.FilmDockLayout;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

/**
 * One panel's original tree position. The persistent layout remains owned by BBS.
 */
final class DockDetachSession
{
    final FilmDockLayout layout;
    final DockLayoutHost host;
    final String panelId;
    final UIElement panel;
    private final PanelTreePosition position;
    private final PanelTreePosition contentPosition;
    final UIBaseMenu ownerMenu;
    final DetachedWindow window;

    DockDetachSession(FilmDockLayout layout, String panelId, UIElement panel, DetachedWindow window)
    {
        this.layout = layout;
        this.host = layout.getHost();
        this.panelId = panelId;
        this.panel = panel;
        this.position = new PanelTreePosition(panel);

        UIFilmPanel film = (UIFilmPanel) this.host;
        UIElement content = switch (panelId)
        {
            case "main" -> film.cameraEditor;
            case "replayTimeline" -> film.replayEditor;
            case UIFilmPanel.PANEL_POV_TIMELINE_ID -> film.povEditor;
            case "actionTimeline" -> film.actionEditor;
            default -> null;
        };

        this.contentPosition = content == null ? null : new PanelTreePosition(content);
        this.ownerMenu = UIScreen.getCurrentMenu();
        this.window = window;
    }

    void mountContent()
    {
        if (this.contentPosition != null)
        {
            this.contentPosition.moveTo(this.panel);
        }
    }

    void attach()
    {
        if (this.contentPosition != null)
        {
            this.contentPosition.restore();
        }

        this.panel.resetFlex();
        this.position.restore();
        this.layout.setup(true);
    }
}
