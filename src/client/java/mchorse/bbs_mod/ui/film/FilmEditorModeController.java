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

/**
 * Film editor focus, independent timeline visibility and inspector selection.
 */
public class FilmEditorModeController
{
    public interface Host
    {
        UIClipsPanel cameraEditor();

        UIReplaysEditor replayEditor();

        UIClipsPanel actionEditor();

        FilmDockLayout dock();

        boolean hasFilmInCurrentTab();

        boolean isEditAreaPanelActive();

        /** Inspector ownership for the Modifiers timeline (shared {@code editArea}). */
        void setModifiersKeyframePropertiesVisible(boolean visible);

        /** Preview sizing + flight side-effects after a mode switch. */
        void afterEditorModeChanged();
    }

    private final Host host;
    private final List<UIElement> panels = new ArrayList<>();

    private UIElement selectedMainEditorPanel;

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

    public void registerCycleKeybind(UIElement keyOwner, IKey category)
    {
        keyOwner.keys().register(Keys.FILM_CONTROLLER_CYCLE_EDITORS, () ->
        {
            this.cycleEditors();
            UIUtils.playClick();
        }).category(category);
    }

    public void cycleEditors()
    {
        int next = MathUtils.cycler(this.getPanelIndex() + (Window.isShiftPressed() ? -1 : 1), this.panels);

        this.showPanel(next);
    }

    public void updateMainEditorVisibility(boolean hasFilm)
    {
        UIClipsPanel cameraEditor = this.host.cameraEditor();
        UIReplaysEditor replayEditor = this.host.replayEditor();
        UIClipsPanel actionEditor = this.host.actionEditor();
        UIElement selected = this.selectedMainEditorPanel == null ? cameraEditor : this.selectedMainEditorPanel;
        boolean editAreaActive = hasFilm && this.host.isEditAreaPanelActive();
        boolean cameraTimeline = hasFilm && this.host.dock().isDockPanelActive("main");
        boolean replayTimeline = hasFilm && this.host.dock().isDockPanelActive("replayTimeline");
        boolean actionTimeline = hasFilm && this.host.dock().isDockPanelActive("actionTimeline");
        boolean modifiersTimeline = hasFilm && this.host.dock().isDockPanelActive(UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID);

        cameraEditor.setVisible(cameraTimeline || (editAreaActive && selected == cameraEditor));
        replayEditor.setVisible(replayTimeline || (editAreaActive && selected == replayEditor && !modifiersTimeline));
        actionEditor.setVisible(actionTimeline || (editAreaActive && selected == actionEditor));
        cameraEditor.setTimelineVisible(cameraTimeline);
        replayEditor.setTimelineVisible(replayTimeline);
        actionEditor.setTimelineVisible(actionTimeline);
        cameraEditor.setPropertiesVisible(editAreaActive && selected == cameraEditor);
        /* Modifiers shares editArea with replay; focus maps modifiers → replayEditor, so gate properties. */
        boolean modifiersOwnInspector = modifiersTimeline && selected == replayEditor;

        replayEditor.setPropertiesVisible(editAreaActive && selected == replayEditor && !modifiersOwnInspector);
        actionEditor.setPropertiesVisible(editAreaActive && selected == actionEditor);
        this.host.setModifiersKeyframePropertiesVisible(editAreaActive && modifiersOwnInspector);
    }

    public int getPanelIndex()
    {
        return this.panels.indexOf(this.selectedMainEditorPanel);
    }

    public void focusPanel(String panelId)
    {
        UIElement selected = switch (panelId)
        {
            case "main" -> this.host.cameraEditor();
            case "replayTimeline", "replaysList", "replayProps", UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID -> this.host.replayEditor();
            case "actionTimeline" -> this.host.actionEditor();
            default -> null;
        };

        if (selected != null && selected != this.selectedMainEditorPanel)
        {
            this.selectedMainEditorPanel = selected;
            this.updateMainEditorVisibility(this.host.hasFilmInCurrentTab());
            this.host.afterEditorModeChanged();
        }
    }

    public void showPanel(int index)
    {
        this.showPanel(this.panels.get(index));
    }

    public void showPanel(UIElement element)
    {
        if (!this.panels.contains(element))
        {
            return;
        }

        this.selectedMainEditorPanel = element;
        String id = element == this.host.cameraEditor() ? "main"
            : element == this.host.replayEditor() ? "replayTimeline" : "actionTimeline";
        this.host.dock().activateDockStackTab(id, id);
        this.updateMainEditorVisibility(this.host.hasFilmInCurrentTab());
        this.host.afterEditorModeChanged();
    }

}
