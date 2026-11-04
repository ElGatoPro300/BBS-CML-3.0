package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.ui.timeline.UIModifiersTimelinePanel;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.film.variables.FilmVariablesHost;
import mchorse.bbs_mod.ui.film.variables.UIVariablesTimelinePanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

import java.util.Map;

/** Film content mounting and input focus; geometry belongs to the shared dock. */
final class FilmWorkspace extends UIElement
{
    private final UIFilmPanel film;

    static IKey label(String id)
    {
        return switch (id)
        {
            case "main" -> UIKeys.FILM_WORKSPACE_CAMERA;
            case "replayTimeline" -> UIKeys.FILM_WORKSPACE_CHANNELS;
            case "actionTimeline" -> UIKeys.FILM_WORKSPACE_ACTIONS;
            case UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID -> UIKeys.FILM_WORKSPACE_MODIFIERS;
            case UIFilmPanel.PANEL_VARIABLES_ID -> UIKeys.FILM_WORKSPACE_VARIABLES;
            case "preview" -> UIKeys.FILM_WORKSPACE_PREVIEW;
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
            this.film.preview, this.film.replayEditor.replaysList, this.film.replayEditor.replayProperties);

        this.syncModifiersFeature();
    }

    /**
     * Mount or tear down the Modifiers timeline when
     * {@link BBSSettings#modifiersEnabled} toggles without reopening the film.
     */
    void syncModifiersFeature()
    {
        String id = UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID;
        boolean want = ModifiersFeatures.isEnabled();
        UIElement existing = this.film.panelById.get(id);

        if (want)
        {
            if (existing == null)
            {
                UIModifiersTimelinePanel modifiersTimeline = new UIModifiersTimelinePanel(this.film);

                this.film.panelById.put(id, modifiersTimeline);
                this.add(modifiersTimeline);
            }
        }
        else if (existing != null)
        {
            existing.removeFromParent();
            this.film.panelById.remove(id);
        }

        this.syncVariablesPanel(want);
    }

    /** The Variables panel follows the Modifiers feature: its tracks are read by the field expressions and rules of the modifiers. */
    private void syncVariablesPanel(boolean want)
    {
        String id = UIFilmPanel.PANEL_VARIABLES_ID;
        UIElement existing = this.film.panelById.get(id);

        if (want && existing == null)
        {
            UIVariablesTimelinePanel variables = new UIVariablesTimelinePanel(new FilmVariablesHost(this.film));

            this.film.panelById.put(id, variables);
            this.add(variables);
        }
        else if (!want && existing != null)
        {
            existing.removeFromParent();
            this.film.panelById.remove(id);
        }
    }

    @Override
    protected IUIElement childrenMouseClicked(UIContext context)
    {
        for (Map.Entry<String, UIElement> entry : this.film.panelById.entrySet())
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
