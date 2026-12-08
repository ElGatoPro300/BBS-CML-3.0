package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.dock.FilmDockLayout;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.MathUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Film editor focus, independent timeline visibility and inspector selection.
 */
public class FilmEditorModeController
{
    /**
     * Which replay-family timeline owns the shared {@code editArea} inspector.
     * Needed because {@code modifiersTimeline} and {@code replayTimeline} both
     * map to {@link UIReplaysEditor} as the main editor panel.
     */
    private enum ReplayEditOwner
    {
        REPLAY,
        POV,
        MODIFIERS,
        VARIABLES
    }

    public interface Host
    {
        UIClipsPanel cameraEditor();

        UIReplaysEditor replayEditor();

        UIReplaysEditor povEditor();

        UIClipsPanel actionEditor();

        FilmDockLayout dock();

        boolean hasFilmInCurrentTab();

        boolean isEditAreaPanelActive();

        /** Inspector ownership for the Modifiers timeline (shared {@code editArea}). */
        void setModifiersKeyframePropertiesVisible(boolean visible);

        /** Inspector ownership for the Variables timeline (shared {@code editArea}). */
        void setVariablesKeyframePropertiesVisible(boolean visible);

        /** Syncs POV hand gizmo scope and action clips when POV dock visibility changes. */
        void onPovTimelineVisibilityChanged(boolean povActive);

        /** Preview sizing + flight side-effects after a mode switch. */
        void afterEditorModeChanged();
    }

    private static final List<String> EDITOR_TAB_ORDER = List.of(
        UIFilmPanel.PANEL_MAIN_ID,
        "replayTimeline",
        UIFilmPanel.PANEL_VARIABLES_ID,
        UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID,
        UIFilmPanel.PANEL_POV_TIMELINE_ID,
        "actionTimeline"
    );

    private final Host host;
    private final List<UIElement> panels = new ArrayList<>();

    private UIElement selectedMainEditorPanel;
    private ReplayEditOwner replayEditOwner = ReplayEditOwner.REPLAY;

    public FilmEditorModeController(Host host)
    {
        this.host = host;

        UIClipsPanel cameraEditor = host.cameraEditor();
        UIReplaysEditor replayEditor = host.replayEditor();
        UIClipsPanel actionEditor = host.actionEditor();

        this.panels.add(cameraEditor);
        this.panels.add(replayEditor);
        this.panels.add(actionEditor);
        this.selectedMainEditorPanel = cameraEditor;
    }

    /** Shift held cycles backwards; the key is off while {@code active} says so (flying). */
    public void registerCycleKeybind(UIElement keyOwner, IKey category, Supplier<Boolean> active)
    {
        keyOwner.keys().register(Keys.FILM_CONTROLLER_CYCLE_EDITORS, () ->
        {
            this.cycleEditors();
            UIUtils.playClick();
        }).active(active).category(category);
    }

    public void cycleEditors()
    {
        int offset = Window.isShiftPressed() ? -1 : 1;
        FilmDockLayout dock = this.host.dock();

        /* 1. Smart docked mode: when hovering any stacked tab group, cycle every tab
         * inside that stack in its exact visual order (Shift reverses). */
        if (dock != null && dock.cycleDockStackTab(offset))
        {
            return;
        }

        /* 2. Viewport / standalone panel: cycle every film editor/timeline tab mounted
         * in the current layout in its on-screen dock order, syncing the inspector. */
        List<String> available = this.collectAvailableEditorTabs(dock);

        if (available.isEmpty())
        {
            if (dock != null)
            {
                dock.cycleAnyDockStackTab(offset);
            }

            return;
        }

        String current = this.selectedTabId();
        int currentIndex = current == null ? -1 : available.indexOf(current);
        int nextIndex = currentIndex < 0
            ? (offset < 0 ? available.size() - 1 : 0)
            : MathUtils.cycler(currentIndex + offset, available);

        this.showTabById(available.get(nextIndex));
    }

    private List<String> collectAvailableEditorTabs(FilmDockLayout dock)
    {
        if (dock == null)
        {
            return EDITOR_TAB_ORDER;
        }

        List<String> available = new ArrayList<>();

        for (String panelId : dock.getOrderedPanelIds())
        {
            if (EDITOR_TAB_ORDER.contains(panelId) && !available.contains(panelId))
            {
                available.add(panelId);
            }
        }

        return available;
    }

    private void showTabById(String panelId)
    {
        FilmDockLayout dock = this.host.dock();

        if (dock != null && dock.activatePanelInDock(panelId))
        {
            return;
        }

        this.focusPanel(panelId);
    }

    public boolean isPovEditOwner()
    {
        return this.replayEditOwner == ReplayEditOwner.POV;
    }

    public void updateMainEditorVisibility(boolean hasFilm)
    {
        UIClipsPanel cameraEditor = this.host.cameraEditor();
        UIReplaysEditor replayEditor = this.host.replayEditor();
        UIReplaysEditor povEditor = this.host.povEditor();
        UIClipsPanel actionEditor = this.host.actionEditor();
        UIElement selected = this.selectedMainEditorPanel == null ? cameraEditor : this.selectedMainEditorPanel;
        boolean editAreaActive = hasFilm && this.host.isEditAreaPanelActive();
        boolean cameraTimeline = hasFilm && this.host.dock().isDockPanelActive("main");
        boolean replayTimeline = hasFilm && this.host.dock().isDockPanelActive("replayTimeline");
        boolean povTimeline = hasFilm && this.host.dock().isDockPanelActive(UIFilmPanel.PANEL_POV_TIMELINE_ID);
        boolean actionTimeline = hasFilm && this.host.dock().isDockPanelActive("actionTimeline");
        boolean modifiersTimeline = hasFilm && this.host.dock().isDockPanelActive(UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID);
        /* Last click wins when multiple replay-family timelines are dock-active (custom split layouts). */
        boolean povOwnsInspector = selected == replayEditor
            && this.replayEditOwner == ReplayEditOwner.POV
            && povTimeline;
        boolean modifiersOwnInspector = selected == replayEditor
            && this.replayEditOwner == ReplayEditOwner.MODIFIERS
            && modifiersTimeline;
        boolean variablesTimeline = hasFilm && this.host.dock().isDockPanelActive(UIFilmPanel.PANEL_VARIABLES_ID);
        boolean variablesOwnInspector = selected == replayEditor
            && this.replayEditOwner == ReplayEditOwner.VARIABLES
            && variablesTimeline;
        boolean otherOwnInspector = povOwnsInspector || modifiersOwnInspector || variablesOwnInspector;

        cameraEditor.setVisible(cameraTimeline || (editAreaActive && selected == cameraEditor));
        replayEditor.setVisible(replayTimeline || (editAreaActive && selected == replayEditor && !otherOwnInspector));
        povEditor.setVisible(povTimeline || (editAreaActive && povOwnsInspector));
        actionEditor.setVisible(actionTimeline || (editAreaActive && selected == actionEditor));
        cameraEditor.setActiveEditor(selected == cameraEditor);
        actionEditor.setActiveEditor(selected == actionEditor);
        cameraEditor.setTimelineVisible(cameraTimeline);
        replayEditor.setTimelineVisible(replayTimeline);
        povEditor.setTimelineVisible(povTimeline);
        actionEditor.setTimelineVisible(actionTimeline);
        cameraEditor.setPropertiesVisible(editAreaActive && selected == cameraEditor);
        replayEditor.setPropertiesVisible(editAreaActive && selected == replayEditor && !otherOwnInspector);
        povEditor.setPropertiesVisible(editAreaActive && povOwnsInspector);
        actionEditor.setPropertiesVisible(editAreaActive && selected == actionEditor);
        this.host.setModifiersKeyframePropertiesVisible(editAreaActive && modifiersOwnInspector);
        this.host.setVariablesKeyframePropertiesVisible(editAreaActive && variablesOwnInspector);
        this.host.onPovTimelineVisibilityChanged(povTimeline);
    }

    public int getPanelIndex()
    {
        return this.panels.indexOf(this.selectedMainEditorPanel);
    }

    /** @return the id of the dock tab of the editor in use (the replay editor is the one of the owner of its inspector: Channels, POV, Modifiers or Variables), or {@code null} before there is one */
    public String selectedTabId()
    {
        UIElement selected = this.selectedMainEditorPanel;

        if (selected == this.host.cameraEditor())
        {
            return "main";
        }

        if (selected == this.host.actionEditor())
        {
            return "actionTimeline";
        }

        if (selected != this.host.replayEditor())
        {
            return null;
        }

        return switch (this.replayEditOwner)
        {
            case POV -> UIFilmPanel.PANEL_POV_TIMELINE_ID;
            case MODIFIERS -> UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID;
            case VARIABLES -> UIFilmPanel.PANEL_VARIABLES_ID;
            default -> "replayTimeline";
        };
    }

    /**
     * Actors, Properties and the Inspector itself hold no timeline, so they are not listed: opening one of
     * them (they may share a dock stack with the Inspector) keeps the picked keyframe or clip in it.
     */
    public void focusPanel(String panelId)
    {
        UIElement selected = switch (panelId)
        {
            case "main" -> this.host.cameraEditor();
            case "replayTimeline", UIFilmPanel.PANEL_POV_TIMELINE_ID, UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID, UIFilmPanel.PANEL_VARIABLES_ID -> this.host.replayEditor();
            case "actionTimeline" -> this.host.actionEditor();
            default -> null;
        };

        if (selected == null)
        {
            return;
        }

        boolean ownerChanged = this.applyReplayEditOwner(panelId);

        if (selected != this.selectedMainEditorPanel || ownerChanged)
        {
            this.selectedMainEditorPanel = selected;
            this.updateMainEditorVisibility(this.host.hasFilmInCurrentTab());
            this.host.afterEditorModeChanged();
        }
    }

    /**
     * @return true when the replay/pov/modifiers inspector owner changed
     */
    private boolean applyReplayEditOwner(String panelId)
    {
        if (UIFilmPanel.PANEL_POV_TIMELINE_ID.equals(panelId))
        {
            boolean changed = this.replayEditOwner != ReplayEditOwner.POV;

            this.replayEditOwner = ReplayEditOwner.POV;

            return changed;
        }

        if (UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID.equals(panelId))
        {
            boolean changed = this.replayEditOwner != ReplayEditOwner.MODIFIERS;

            this.replayEditOwner = ReplayEditOwner.MODIFIERS;

            return changed;
        }

        if (UIFilmPanel.PANEL_VARIABLES_ID.equals(panelId))
        {
            boolean changed = this.replayEditOwner != ReplayEditOwner.VARIABLES;

            this.replayEditOwner = ReplayEditOwner.VARIABLES;

            return changed;
        }

        if ("replayTimeline".equals(panelId))
        {
            boolean changed = this.replayEditOwner != ReplayEditOwner.REPLAY;

            this.replayEditOwner = ReplayEditOwner.REPLAY;

            return changed;
        }

        return false;
    }

    public void showPanel(int index)
    {
        this.showPanel(this.panels.get(index));
    }

    public void showPanel(UIElement element)
    {
        if (element == this.host.povEditor())
        {
            this.selectedMainEditorPanel = this.host.replayEditor();
            this.replayEditOwner = ReplayEditOwner.POV;
            this.host.dock().activateDockStackTab(UIFilmPanel.PANEL_POV_TIMELINE_ID, UIFilmPanel.PANEL_POV_TIMELINE_ID);
            this.updateMainEditorVisibility(this.host.hasFilmInCurrentTab());
            this.host.afterEditorModeChanged();

            return;
        }

        if (!this.panels.contains(element))
        {
            return;
        }

        this.selectedMainEditorPanel = element;
        String id = element == this.host.cameraEditor() ? "main"
            : element == this.host.replayEditor() ? "replayTimeline" : "actionTimeline";

        if (element == this.host.replayEditor())
        {
            this.replayEditOwner = ReplayEditOwner.REPLAY;
        }

        this.host.dock().activateDockStackTab(id, id);
        this.updateMainEditorVisibility(this.host.hasFilmInCurrentTab());
        this.host.afterEditorModeChanged();
    }

}
