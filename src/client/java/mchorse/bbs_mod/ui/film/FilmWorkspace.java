package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.commits.UIFilmCommitsView;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.film.replays.UIReplayPanelsMerged;
import mchorse.bbs_mod.ui.film.views.UIFreeCameraPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

import java.util.LinkedHashMap;
import java.util.Map;

/** Film content mounting and input focus; geometry belongs to the shared dock. */
final class FilmWorkspace extends UIElement
{
    private final UIFilmPanel film;

    /** Hosts Actors and Properties as one dock panel; {@code null} while they are mounted apart. */
    private UIReplayPanelsMerged mergedReplays;

    static IKey label(String id)
    {
        return switch (id)
        {
            case "main" -> UIKeys.FILM_WORKSPACE_CAMERA;
            case "replayTimeline" -> UIKeys.FILM_WORKSPACE_CHANNELS;
            case "actionTimeline" -> UIKeys.FILM_WORKSPACE_ACTIONS;
            case "preview" -> UIKeys.FILM_WORKSPACE_PREVIEW;
            case UIFreeCameraPanel.ID -> UIKeys.FILM_FREE_VIEW_TITLE;
            case UIFilmCommitsView.ID -> UIKeys.COLLAB_COMMITS_TITLE;
            case "editArea" -> UIKeys.FILM_WORKSPACE_INSPECTOR;
            case "replayProps" -> UIKeys.FILM_WORKSPACE_PROPERTIES;
            case "replaysList" -> UIKeys.FILM_WORKSPACE_ACTORS;
            /* Unknown ids are stripped by FilmDockRequiredPanels; never label ghosts as Films. */
            default -> UIKeys.FILM_WORKSPACE_PANELS;
        };
    }

    FilmWorkspace(UIFilmPanel film)
    {
        this.film = film;
    }

    void mount()
    {
        UIElement replayTimeline = new UIElement();
        UIElement actionTimeline = new UIElement();

        this.film.panelById.put("replayTimeline", replayTimeline);
        this.film.panelById.put("actionTimeline", actionTimeline);
        this.film.replayEditor.full(replayTimeline);
        this.film.actionEditor.full(actionTimeline);
        this.add(this.film.main, replayTimeline, actionTimeline, this.film.editArea,
            this.film.cameraEditor, this.film.replayEditor, this.film.actionEditor,
            this.film.preview, this.film.freeCamera, this.film.commitsView,
            this.film.replayEditor.replaysList, this.film.replayEditor.replayProperties);

        if (FilmLayoutController.isReplayPropertiesMerged())
        {
            this.mergeReplayPanels();
        }
    }

    boolean isReplayPanelsMerged()
    {
        return this.mergedReplays != null;
    }

    /**
     * Mounts Actors and Properties as one panel under the {@code replaysList} id. Properties stops
     * being a dock panel of its own, so it leaves {@code panelById}; the caller rebuilds the dock.
     */
    void mergeReplayPanels()
    {
        if (this.mergedReplays != null)
        {
            return;
        }

        UIElement list = this.film.replayEditor.replaysList;
        UIElement properties = this.film.replayEditor.replayProperties;

        /* Exactly one parent at a time: a leftover one keeps rendering and hit-testing */
        list.removeFromParent();
        properties.removeFromParent();
        list.resetFlex();
        properties.resetFlex();

        this.mergedReplays = new UIReplayPanelsMerged(list, properties);
        this.add(this.mergedReplays);
        this.replacePanels(this.mergedReplays, null);
    }

    /** Mounts Actors and Properties apart again, each as its own dock panel. */
    void splitReplayPanels()
    {
        if (this.mergedReplays == null)
        {
            return;
        }

        this.mergedReplays.release();
        this.mergedReplays = null;

        UIElement list = this.film.replayEditor.replaysList;
        UIElement properties = this.film.replayEditor.replayProperties;

        this.add(list, properties);
        this.replacePanels(list, properties);
    }

    /** Swaps the entries of the replay panels in {@code panelById}, keeping the order of the others. */
    private void replacePanels(UIElement list, UIElement properties)
    {
        Map<String, UIElement> entries = new LinkedHashMap<>(this.film.panelById);

        this.film.panelById.clear();

        for (Map.Entry<String, UIElement> entry : entries.entrySet())
        {
            if (UIFilmPanel.PANEL_REPLAY_PROPS_ID.equals(entry.getKey()))
            {
                continue;
            }

            boolean isList = UIFilmPanel.PANEL_REPLAYS_LIST_ID.equals(entry.getKey());

            this.film.panelById.put(entry.getKey(), isList ? list : entry.getValue());

            if (isList && properties != null)
            {
                this.film.panelById.put(UIFilmPanel.PANEL_REPLAY_PROPS_ID, properties);
            }
        }
    }

    @Override
    protected IUIElement childrenMouseClicked(UIContext context)
    {
        for (Map.Entry<String, UIElement> entry : this.film.getDockPanels().entrySet())
        {
            if (entry.getValue().isVisible() && entry.getValue().area.isInside(context))
            {
                this.film.editorModes.focusPanel(entry.getKey());
                break;
            }
        }

        return super.childrenMouseClicked(context);
    }

    @Override
    protected IUIElement childrenKeyPressed(UIContext context)
    {
        int selected = this.film.getPanelIndex();

        for (int i = this.getChildren().size() - 1; i >= 0; i--)
        {
            IUIElement child = this.getChildren().get(i);

            if ((child == this.film.cameraEditor && selected != 0)
                || (child == this.film.replayEditor && selected != 1)
                || (child == this.film.actionEditor && selected != 2) || !child.isEnabled())
            {
                continue;
            }

            IUIElement handled = child.keyPressed(context);

            if (handled != null)
            {
                return handled;
            }
        }

        return null;
    }

    @Override
    public void render(UIContext context)
    {
        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, this.area);
        }
        else
        {
            this.area.render(context.batcher, BBSSettings.surfaceDark());
        }

        super.render(context);
    }
}
