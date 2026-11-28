package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.actions.ActionState;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.controller.CameraController;
import mchorse.bbs_mod.camera.controller.RunnerCameraController;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ui.timeline.UIModifiersTimelinePanel;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.tabs.DataTab;
import mchorse.bbs_mod.ui.dock.FilmDockLayout;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.film.utils.UIFilmUndoHandler;
import mchorse.bbs_mod.ui.film.variables.UIVariablesTimelinePanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;

import java.util.Map;

/**
 * Package-local Host adapters for film-shell collaborators.
 *
 * <p>Keeps anonymous Host classes out of {@link UIFilmPanel}. Uses package-visible
 * panel fields/methods (same package).</p>
 */
final class FilmPanelHostWiring
{
    private FilmPanelHostWiring()
    {}

    static FilmLifecycleController.Host lifecycle(UIFilmPanel panel)
    {
        return new LifecycleHost(panel);
    }

    static FilmEditorTickLogic.Host tickLogic(UIFilmPanel panel)
    {
        return new TickLogicHost(panel);
    }

    static FilmEditorModeController.Host editorModes(UIFilmPanel panel)
    {
        return new EditorModesHost(panel);
    }

    static FilmKeybindRegistrar.Host keybinds(UIFilmPanel panel)
    {
        return new KeybindsHost(panel);
    }

    static FilmShellActions.Host shellActions(UIFilmPanel panel)
    {
        return new ShellActionsHost(panel);
    }

    static FilmTabVisibilityCoordinator.Host tabVisibility(UIFilmPanel panel)
    {
        return new TabVisibilityHost(panel);
    }

    private static final class LifecycleHost implements FilmLifecycleController.Host
    {
        private final UIFilmPanel panel;

        private LifecycleHost(UIFilmPanel panel)
        {
            this.panel = panel;
        }

        @Override
        public FilmFlightLook flightLook()
        {
            return this.panel.flightLook;
        }

        @Override
        public UIDashboard dashboard()
        {
            return this.panel.dashboard;
        }

        @Override
        public RunnerCameraController runner()
        {
            return this.panel.runner;
        }

        @Override
        public Film data()
        {
            return this.panel.getData();
        }

        @Override
        public UIFilmUndoHandler undoHandler()
        {
            return this.panel.undoHandler;
        }

        @Override
        public UIClipsPanel cameraEditor()
        {
            return this.panel.cameraEditor;
        }

        @Override
        public UIReplaysEditor replayEditor()
        {
            return this.panel.replayEditor;
        }

        @Override
        public UIElement secretPlay()
        {
            return this.panel.secretPlay;
        }

        @Override
        public UIFilmFullscreenPlaybackBar fullscreenPlaybackBar()
        {
            return this.panel.fullscreenPlaybackBar;
        }

        @Override
        public UIContext uiContext()
        {
            return this.panel.getContext();
        }

        @Override
        public CameraController cameraController()
        {
            return this.panel.getCameraController();
        }

        @Override
        public Position flightPosition()
        {
            return this.panel.position;
        }

        @Override
        public Position lastFlightPosition()
        {
            return this.panel.tickLogic.lastFlightPosition();
        }

        @Override
        public boolean isRunning()
        {
            return this.panel.isRunning();
        }

        @Override
        public int getCursor()
        {
            return this.panel.getCursor();
        }

        @Override
        public void fillData()
        {
            this.panel.fillData();
        }

        @Override
        public void applyRecordedKeyframes(Recorder recorder, Film film)
        {
            this.panel.applyRecordedKeyframes(recorder, film);
        }
    }

    private static final class TickLogicHost implements FilmEditorTickLogic.Host
    {
        private final UIFilmPanel panel;

        private TickLogicHost(UIFilmPanel panel)
        {
            this.panel = panel;
        }

        @Override
        public FilmFlightLook flightLook()
        {
            return this.panel.flightLook;
        }

        @Override
        public UIDashboard dashboard()
        {
            return this.panel.dashboard;
        }

        @Override
        public UIClipsPanel cameraEditor()
        {
            return this.panel.cameraEditor;
        }

        @Override
        public UIFilmController controller()
        {
            return this.panel.controller;
        }

        @Override
        public UIFilmRecorder recorder()
        {
            return this.panel.recorder;
        }

        @Override
        public RunnerCameraController runner()
        {
            return this.panel.runner;
        }

        @Override
        public Film data()
        {
            return this.panel.getData();
        }

        @Override
        public Position flightPosition()
        {
            return this.panel.position;
        }

        @Override
        public Camera getCamera()
        {
            return this.panel.getCamera();
        }

        @Override
        public boolean isRunning()
        {
            return this.panel.isRunning();
        }

        @Override
        public int getCursor()
        {
            return this.panel.getCursor();
        }

        @Override
        public void setCursor(int tick)
        {
            this.panel.setCursor(tick);
        }

        @Override
        public void notifyServer(ActionState state)
        {
            this.panel.notifyServer(state);
        }

        @Override
        public int getPovMode()
        {
            return this.panel.controller.getPovMode();
        }
    }

    private static final class EditorModesHost implements FilmEditorModeController.Host
    {
        private final UIFilmPanel panel;
        private boolean lastPovActive;

        private EditorModesHost(UIFilmPanel panel)
        {
            this.panel = panel;
        }

        @Override
        public UIClipsPanel cameraEditor()
        {
            return this.panel.cameraEditor;
        }

        @Override
        public UIReplaysEditor replayEditor()
        {
            return this.panel.replayEditor;
        }

        @Override
        public UIReplaysEditor povEditor()
        {
            return this.panel.povEditor;
        }

        @Override
        public UIClipsPanel actionEditor()
        {
            return this.panel.actionEditor;
        }

        @Override
        public FilmDockLayout dock()
        {
            return this.panel.dock;
        }

        @Override
        public boolean hasFilmInCurrentTab()
        {
            return this.panel.tabVisibility.hasFilmInCurrentTab();
        }

        @Override
        public boolean isEditAreaPanelActive()
        {
            return this.panel.tabVisibility.isEditAreaPanelActive();
        }

        @Override
        public void setModifiersKeyframePropertiesVisible(boolean visible)
        {
            UIElement element = this.panel.panelById.get(UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID);

            if (element instanceof UIModifiersTimelinePanel modifiers)
            {
                modifiers.setPropertiesVisible(visible);
            }
        }

        @Override
        public void setVariablesKeyframePropertiesVisible(boolean visible)
        {
            UIElement element = this.panel.panelById.get(UIFilmPanel.PANEL_VARIABLES_ID);

            if (element instanceof UIVariablesTimelinePanel variables)
            {
                variables.setPropertiesVisible(visible);
            }
        }

        @Override
        public void onPovTimelineVisibilityChanged(boolean povActive)
        {
            if (povActive != this.lastPovActive)
            {
                this.lastPovActive = povActive;
                this.panel.getController().handEditor.changeScope(povActive);
                this.panel.syncActionEditorClips();
            }
        }

        @Override
        public void afterEditorModeChanged()
        {
            this.panel.applyPreviewSizeToBBS();

            if (this.panel.isFlying())
            {
                this.panel.toggleFlight();
            }
        }

    }

    private static final class KeybindsHost implements FilmKeybindRegistrar.Host
    {
        private final UIFilmPanel panel;

        private KeybindsHost(UIFilmPanel panel)
        {
            this.panel = panel;
        }

        @Override
        public UIFilmPanel panel()
        {
            return this.panel;
        }

        @Override
        public UIFilmPreview preview()
        {
            return this.panel.preview;
        }

        @Override
        public UIClipsPanel cameraEditor()
        {
            return this.panel.cameraEditor;
        }

        @Override
        public FilmDockLayout dock()
        {
            return this.panel.dock;
        }

        @Override
        public UIElement secretPlay()
        {
            return this.panel.secretPlay;
        }

        @Override
        public boolean isFlying()
        {
            return this.panel.isFlying();
        }

        @Override
        public boolean canBeSeen()
        {
            return this.panel.canBeSeen();
        }

        @Override
        public boolean hasData()
        {
            return this.panel.getData() != null;
        }

        @Override
        public void setCursor(int tick)
        {
            this.panel.setCursor(tick);
        }

        @Override
        public int getCursor()
        {
            return this.panel.getCursor();
        }

        @Override
        public void undo()
        {
            this.panel.undo();
        }

        @Override
        public void redo()
        {
            this.panel.redo();
        }

        @Override
        public void toggleFlight()
        {
            this.panel.toggleFlight();
        }

        @Override
        public FilmEditorModeController editorModes()
        {
            return this.panel.editorModes;
        }
    }

    private static final class ShellActionsHost implements FilmShellActions.Host
    {
        private final UIFilmPanel panel;

        private ShellActionsHost(UIFilmPanel panel)
        {
            this.panel = panel;
        }

        @Override
        public UIFilmPanel panel()
        {
            return this.panel;
        }

        @Override
        public Film data()
        {
            return this.panel.getData();
        }

        @Override
        public Film getData()
        {
            return this.panel.getData();
        }

        @Override
        public IKey getTitle()
        {
            return this.panel.getTitle();
        }

        @Override
        public UIContext uiContext()
        {
            return this.panel.getContext();
        }

        @Override
        public int getCursor()
        {
            return this.panel.getCursor();
        }

        @Override
        public Camera getCamera()
        {
            return this.panel.getCamera();
        }

        @Override
        public UIFilmOverlayPanel overlay()
        {
            return (UIFilmOverlayPanel) this.panel.overlay;
        }

        @Override
        public void setDuplicateFilmIcon(UIIcon icon)
        {
            this.panel.duplicateFilm = icon;
        }

        @Override
        public void pickData(String id)
        {
            this.panel.pickData(id);
        }

        @Override
        public void save()
        {
            this.panel.save();
        }

        @Override
        public void fill(Film data)
        {
            this.panel.fill(data);
        }

        @Override
        public void onDataRenamed(String from, String to)
        {
            this.panel.onDataRenamed(from, to);
        }

        @Override
        public void onDataFolderRenamed(String fromPath, String name)
        {
            this.panel.onDataFolderRenamed(fromPath, name);
        }

        @Override
        public void onDataRemoved(String id)
        {
            this.panel.onDataRemoved(id);
        }

        @Override
        public void onDataFolderRemoved(String folder)
        {
            this.panel.onDataFolderRemoved(folder);
        }

        @Override
        public void updateTabVisibility()
        {
            this.panel.updateTabVisibility();
        }
    }

    private static final class TabVisibilityHost implements FilmTabVisibilityCoordinator.Host
    {
        private final UIFilmPanel panel;

        private TabVisibilityHost(UIFilmPanel panel)
        {
            this.panel = panel;
        }

        @Override
        public DataTab currentDataTab()
        {
            return this.panel.getCurrentDataTab();
        }

        @Override
        public Map<String, UIElement> panelById()
        {
            return this.panel.panelById;
        }

        @Override
        public FilmDockLayout dock()
        {
            return this.panel.dock;
        }

        @Override
        public UIFilmSelectionPanel selectionPanel()
        {
            return this.panel.selectionPanel;
        }

        @Override
        public void updateMainEditorVisibility(boolean hasFilm)
        {
            this.panel.editorModes.updateMainEditorVisibility(hasFilm);
        }

        @Override
        public String editAreaPanelId()
        {
            return UIFilmPanel.PANEL_EDIT_AREA_ID;
        }
    }
}
