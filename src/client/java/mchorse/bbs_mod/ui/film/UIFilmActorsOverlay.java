package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.replays.UIReplayPanelsMerged;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;

import java.util.Map;

/**
 * The Actors and Properties panels in a window. They are the ones of the dock and not copies, so the selection and the
 * edits are the same; the dock gets them back when the window closes.
 */
final class UIFilmActorsOverlay extends UIOverlayPanel
{
    private final UIFilmPanel panel;
    private final UIElement list;
    /** Null when there is only one element to show: the list, or the panel that already has both */
    private final UIElement properties;
    private final UIElement shown;

    UIFilmActorsOverlay(UIFilmPanel panel)
    {
        super(UIKeys.FILM_WORKSPACE_ACTORS);

        Map<String, UIElement> panels = panel.getDockPanels();
        boolean propertiesHidden = !panel.dock.getDockStackByPanelId().containsKey(UIFilmPanel.PANEL_REPLAY_PROPS_ID);

        this.panel = panel;
        this.list = panels.get(UIFilmPanel.PANEL_REPLAYS_LIST_ID);
        /* The ones that have a place in the dock stay there */
        this.properties = propertiesHidden ? panels.get(UIFilmPanel.PANEL_REPLAY_PROPS_ID) : null;

        this.list.removeFromParent();

        if (this.properties == null)
        {
            this.shown = this.list;
        }
        else
        {
            this.properties.removeFromParent();
            this.shown = new UIReplayPanelsMerged(this.list, this.properties);
        }

        this.shown.full(this.content);
        this.content.add(this.shown);
    }

    @Override
    public void resize()
    {
        /* The dock clears the placement of all of its panels when it is laid out */
        this.shown.full(this.content);
        super.resize();
    }

    @Override
    public void render(UIContext context)
    {
        /* And hides the ones that are not in the layout, which these are not */
        this.shown.setVisible(true);
        this.list.setVisible(true);

        if (this.properties != null)
        {
            this.properties.setVisible(true);
        }

        super.render(context);
    }

    @Override
    public void onClose()
    {
        super.onClose();

        UIElement owner = this.properties == null ? this.content : this.shown;

        /* The setting that merges both panels can have moved them while the window was open */
        if (this.list.getParent() != owner)
        {
            return;
        }

        if (this.shown instanceof UIReplayPanelsMerged merged && this.properties != null)
        {
            merged.release();
            this.panel.getDockParent().add(this.list, this.properties);
        }
        else
        {
            this.list.removeFromParent();
            this.list.resetFlex();
            this.panel.getDockParent().add(this.list);
        }

        this.panel.interfaceController.refreshDock();
    }
}
