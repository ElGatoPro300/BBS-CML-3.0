package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.commits.UIFilmCommitsView;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.ui.timeline.UIModifiersTimelinePanel;
import mchorse.bbs_mod.settings.values.ui.ValueTimelineToolbarDocks;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.film.replays.UIReplayPanelsMerged;
import mchorse.bbs_mod.ui.film.toolbar.sections.TimelineSections;
import mchorse.bbs_mod.ui.film.variables.FilmVariablesHost;
import mchorse.bbs_mod.ui.film.variables.UIVariablesTimelinePanel;
import mchorse.bbs_mod.ui.film.views.FreeViews;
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
            case UIFilmPanel.PANEL_POV_TIMELINE_ID -> UIKeys.POV.get("title");
            case "actionTimeline" -> UIKeys.FILM_WORKSPACE_ACTIONS;
            case UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID -> UIKeys.FILM_WORKSPACE_MODIFIERS;
            case UIFilmPanel.PANEL_VARIABLES_ID -> UIKeys.FILM_WORKSPACE_VARIABLES;
            case "preview" -> UIKeys.FILM_WORKSPACE_PREVIEW;
            case UIFilmCommitsView.ID -> UIKeys.COLLAB_COMMITS_TITLE;
            case "editArea" -> UIKeys.FILM_WORKSPACE_INSPECTOR;
            case "replayProps" -> UIKeys.FILM_WORKSPACE_PROPERTIES;
            case "replaysList" -> UIKeys.FILM_WORKSPACE_ACTORS;
            /* Unknown ids are stripped by FilmDockRequiredPanels; never label ghosts as Films. */
            default -> FreeViews.isView(id) ? FreeViews.getLabel(id) : UIKeys.FILM_WORKSPACE_PANELS;
        };
    }

    FilmWorkspace(UIFilmPanel film)
    {
        this.film = film;
    }

    void mount()
    {
        UIElement replayTimeline = new UIElement();
        UIElement povTimeline = new UIElement();
        UIElement actionTimeline = new UIElement();

        this.film.panelById.put("replayTimeline", replayTimeline);
        this.film.panelById.put(UIFilmPanel.PANEL_POV_TIMELINE_ID, povTimeline);
        this.film.panelById.put("actionTimeline", actionTimeline);
        this.film.replayEditor.full(replayTimeline);
        this.film.povEditor.full(povTimeline);
        this.film.actionEditor.full(actionTimeline);
        this.add(this.film.main, replayTimeline, povTimeline, actionTimeline, this.film.editArea,
            this.film.cameraEditor, this.film.replayEditor, this.film.povEditor, this.film.actionEditor,
            this.film.preview, this.film.commitsView,
            this.film.replayEditor.replaysList, this.film.replayEditor.replayProperties);
        this.film.getFreeViews().getAll().forEach(this::add);

        this.syncModifiersFeature();

        if (FilmLayoutController.isReplayPropertiesMerged())
        {
            this.mergeReplayPanels();
        }
    }

    /**
     * Mount or tear down the Modifiers timeline when
     * {@link BBSSettings#modifiersEnabled} or {@link BBSSettings#constraintsEnabled} toggles without reopening the film.
     * It goes away only with both off.
     */
    void syncModifiersFeature()
    {
        String id = UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID;
        boolean want = ModifiersFeatures.isAnyEnabled();
        UIElement existing = this.film.panelById.get(id);

        if (want)
        {
            if (existing == null)
            {
                UIModifiersTimelinePanel modifiersTimeline = new UIModifiersTimelinePanel(this.film);

                this.film.panelById.put(id, modifiersTimeline);
                this.add(modifiersTimeline);
            }
            else if (existing instanceof UIModifiersTimelinePanel timeline)
            {
                timeline.syncFamilies();
            }
        }
        else if (existing != null)
        {
            existing.removeFromParent();
            this.film.panelById.remove(id);
        }

        this.syncVariablesPanel(want);
    }

    /** The Variables panel follows the Modifiers feature: its tracks are read by the field expressions and rules of the modifiers and the constraints. */
    private void syncVariablesPanel(boolean want)
    {
        String id = UIFilmPanel.PANEL_VARIABLES_ID;
        UIElement existing = this.film.panelById.get(id);

        if (want && existing == null)
        {
            UIVariablesTimelinePanel variables = new UIVariablesTimelinePanel(new FilmVariablesHost(this.film));

            variables.mountToolbar(ValueTimelineToolbarDocks.VARIABLES, TimelineSections.variables(this.film, variables));

            this.film.panelById.put(id, variables);
            this.add(variables);
        }
        else if (!want && existing != null)
        {
            existing.removeFromParent();
            this.film.panelById.remove(id);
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
                || (child == this.film.replayEditor && (selected != 1 || this.film.editorModes.isPovEditOwner()))
                || (child == this.film.povEditor && (selected != 1 || !this.film.editorModes.isPovEditOwner()))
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
