package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.ActionState;
import mchorse.bbs_mod.api.client.editor.FilmInterface;
import mchorse.bbs_mod.api.client.events.FilmEditorDocumentEvent;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.controller.CameraController;
import mchorse.bbs_mod.camera.controller.RunnerCameraController;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.render.LevelRenderContexts;
import mchorse.bbs_mod.collab.commits.UIFilmCommitsView;
import mchorse.bbs_mod.collab.film.CollabEditSyncQueue;
import mchorse.bbs_mod.collab.film.CollabFilmSnapshotClient;
import mchorse.bbs_mod.collab.locks.AssetLockClient;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.film.RenderQueue;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierClipBindingPickSession;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierReplayBindingPickSession;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierTrackPickInteraction;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.settings.values.ui.ValueEditorLayout;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.DashboardWindowActions;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.IFlightSupported;
import mchorse.bbs_mod.ui.dashboard.panels.UIDataDashboardPanel;
import mchorse.bbs_mod.ui.dashboard.panels.overlay.UICRUDOverlayPanel;
import mchorse.bbs_mod.ui.dashboard.panels.tabs.DataTab;
import mchorse.bbs_mod.ui.dashboard.utils.IUIOrbitKeysHandler;
import mchorse.bbs_mod.ui.dock.DockLayoutHost;
import mchorse.bbs_mod.ui.dock.DockStackInfo;
import mchorse.bbs_mod.ui.dock.FilmDockLayout;
import mchorse.bbs_mod.ui.film.audio.UIAudioRecorder;
import mchorse.bbs_mod.ui.film.controller.FilmCameraRig;
import mchorse.bbs_mod.ui.film.controller.MainViewNavigation;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.film.utils.UIFilmUndoHandler;
import mchorse.bbs_mod.ui.film.views.FilmSceneAdapter;
import mchorse.bbs_mod.ui.film.views.FreeViews;
import mchorse.bbs_mod.ui.film.views.SceneInteractionScope;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.PlayerUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.repos.FilmRepository;

import net.fabricmc.fabric.api.client.rendering.v1.level.AbstractLevelRenderContext;

import net.minecraft.client.Minecraft;

import org.joml.Matrix4f;
import org.joml.Vector2i;
import org.joml.Vector3d;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class UIFilmPanel extends UIDataDashboardPanel<Film> implements IFlightSupported, IUIOrbitKeysHandler, ICursor, DockLayoutHost, DashboardWindowActions
{
    RunnerCameraController runner;
    final Position position = new Position(0, 0, 0, 0, 0);
    private final RenderQueue renderQueue = new RenderQueue();

    public UIFilmSelectionPanel selectionPanel;

    private FilmWorkspace workspace;
    private FilmVideoWindows videoWindows;
    public UIElement main;
    public UIElement editArea;
    public UIFilmRecorder recorder;
    public UIFilmPreview preview;
    private FreeViews freeViews;
    public UIFilmCommitsView commitsView;

    public UIIcon duplicateFilm;

    /* Main editors */
    public UIClipsPanel cameraEditor;
    public UIReplaysEditor replayEditor;
    public UIReplaysEditor povEditor;
    public UIClipsPanel actionEditor;

    /** Shared Replay/Clip track pick; undo via Value preNotify. */
    public final ModifierTrackPickInteraction modifierTrackPick = new ModifierTrackPickInteraction();
    /** Film Add-binding wizard → Channels pick → restore Modifiers. */
    public final ModifierReplayBindingPickSession modifierBindingPick;
    /** Clip workspace Add-binding: camera clip → embed track → restore Modifiers. */
    public final ModifierClipBindingPickSession modifierClipBindingPick;

    private FilmLayoutController layoutController;

    FilmEditorModeController editorModes;
    private FilmLifecycleController lifecycle;
    final FilmFlightLook flightLook = new FilmFlightLook(this);
    private FilmShellActions shellActions;
    FilmEditorTickLogic tickLogic;
    FilmTabVisibilityCoordinator tabVisibility;

    private Camera camera = new Camera();
    public boolean playerToCamera;

    /* Entity control */
    UIFilmController controller = new UIFilmController(this);
    private final FilmCameraRig cameraRig = new FilmCameraRig(this);
    private final MainViewNavigation viewNavigation = new MainViewNavigation(this);
    UIFilmUndoHandler undoHandler;

    public final Matrix4f lastView = new Matrix4f();
    public final Matrix4f lastProjection = new Matrix4f();

    private final FilmEditorUserActivity filmUserActivity = new FilmEditorUserActivity();

    UIElement secretPlay;
    UIFilmFullscreenPlaybackBar fullscreenPlaybackBar;

    private boolean closingPanel;
    private boolean replaysStale;
    private long saveFlashStart = -1L;
    final FilmPresentationController presentation = new FilmPresentationController(this);
    private final FilmDocumentController documentController = new FilmDocumentController(this);

    /* Docking: layout panels and drag-to-swap/split */
    final Map<String, UIElement> panelById = new LinkedHashMap<>();
    static final String PANEL_MAIN_ID = "main";
    static final String PANEL_PREVIEW_ID = "preview";
    static final String PANEL_EDIT_AREA_ID = "editArea";
    static final String PANEL_REPLAYS_LIST_ID = "replaysList";
    static final String PANEL_REPLAY_PROPS_ID = "replayProps";
    public static final String PANEL_POV_TIMELINE_ID = "povTimeline";
    static final String PANEL_MODIFIERS_TIMELINE_ID = "modifiersTimeline";
    static final String PANEL_VARIABLES_ID = "variables";
    final FilmDockLayout dock;
    public final FilmInterfaceController interfaceController = new FilmInterfaceController(this);

    /**
     * Initialize the camera editor with a camera profile.
     */
    public UIFilmPanel(UIDashboard dashboard)
    {
        super(dashboard);
        this.enableTabs();
        this.playerToCamera = BBSSettings.editorPlayerFollowsCamera.get();

        this.lifecycle = new FilmLifecycleController(FilmPanelHostWiring.lifecycle(this));

        this.runner = new RunnerCameraController(this, (playing) ->
        {
            this.lifecycle.notifyServer(playing ? ActionState.PLAY : ActionState.PAUSE);
            this.getController().handEditor.playbackChanged(playing);
        });
        this.runner.getContext().captureSnapshots();

        this.recorder = new UIFilmRecorder(this);

        this.main = new UIElement();
        this.editArea = FilmPanelChrome.createEditArea();
        this.preview = new UIFilmPreview(this);
        this.freeViews = new FreeViews(this);
        this.commitsView = new UIFilmCommitsView(() -> this.data == null ? "" : this.data.getId());
        this.panelById.put(PANEL_MAIN_ID, this.main);
        this.panelById.put(PANEL_PREVIEW_ID, this.preview);
        this.panelById.put(PANEL_EDIT_AREA_ID, this.editArea);

        /* Editors */
        this.cameraEditor = new UIClipsPanel(this, BBSMod.getFactoryCameraClips()).target(this.editArea);
        this.cameraEditor.full(this.main);

        this.cameraEditor.clips.context((menu) ->
        {
            UIAudioRecorder.addOption(this, menu);
        });

        this.replayEditor = new UIReplaysEditor(this, false);
        this.replayEditor.setVisible(false);
        this.povEditor = new UIReplaysEditor(this, true);
        this.povEditor.setVisible(false);
        this.modifierBindingPick = new ModifierReplayBindingPickSession(FilmModifierBindingHosts.replayBindingHost(this));
        this.modifierClipBindingPick = new ModifierClipBindingPickSession(FilmModifierBindingHosts.clipBindingHost(this));
        this.actionEditor = new UIClipsPanel(this, BBSMod.getFactoryActionClips()).target(this.editArea);
        this.actionEditor.setVisible(false);

        this.panelById.put(PANEL_REPLAYS_LIST_ID, this.replayEditor.replaysList);
        this.panelById.put(PANEL_REPLAY_PROPS_ID, this.replayEditor.replayProperties);
        this.freeViews.register(this.panelById);
        this.panelById.put(UIFilmCommitsView.ID, this.commitsView);
        this.dock = new FilmDockLayout(this);

        this.tickLogic = new FilmEditorTickLogic(FilmPanelHostWiring.tickLogic(this));
        this.tabVisibility = new FilmTabVisibilityCoordinator(FilmPanelHostWiring.tabVisibility(this));
        this.editorModes = new FilmEditorModeController(FilmPanelHostWiring.editorModes(this));
        this.layoutController = new FilmLayoutController(this);

        this.workspace = new FilmWorkspace(this);
        this.workspace.full(this.editor);
        this.workspace.mount();
        this.videoWindows = new FilmVideoWindows(this);
        this.editor.add(this.workspace, new UIRenderable(this.dock::renderDropZoneHighlight));
        this.dock.installDragHandles();
        this.add(this.controller);
        this.overlay.namesList.setFileIcon(Icons.FILM);

        this.secretPlay = new UIElement();
        this.fullscreenPlaybackBar = new UIFilmFullscreenPlaybackBar(this);
        FilmKeybindRegistrar.register(FilmPanelHostWiring.keybinds(this));

        this.selectionPanel = new UIFilmSelectionPanel(this);

        this.fill(null);

        this.dock.setup(false);

        /* Live gate: experimental modifiers on/off without world restart. */
        BBSSettings.modifiersEnabled.postCallback((v, f) -> this.syncExperimentalModifiersFeature());

        this.setUndoId("film_panel");
        this.cameraEditor.setUndoId("camera_editor");
        this.replayEditor.setUndoId("replay_editor");
        this.povEditor.setUndoId("pov_editor");
        this.actionEditor.setUndoId("action_editor");

        this.add(FilmPanelChrome.createCursorScrollInterceptor(this));
        this.add(new UIFilmPanelUndoKeys(this).full(this));

        IValueListener refreshPreviewOnVideoResolution = (v, f) ->
        {
            if (this.isVisible()) this.applyPreviewSizeToBBS();
        };
        BBSSettings.videoSettings.width.postCallback((v, f) -> this.presentation.defaultsChanged());
        BBSSettings.videoSettings.height.postCallback((v, f) -> this.presentation.defaultsChanged());
        BBSSettings.editorPreviewSizeMode.postCallback(refreshPreviewOnVideoResolution);
        BBSSettings.editorPreviewCustomWidth.postCallback(refreshPreviewOnVideoResolution);
        BBSSettings.editorPreviewCustomHeight.postCallback(refreshPreviewOnVideoResolution);
        BBSSettings.editorPreviewResolutionScale.postCallback(refreshPreviewOnVideoResolution);
        BBSSettings.editorMergeReplayProperties.postCallback((v, f) -> this.replayPanelsModeChanged());

        this.selectionPanel.full(this.editor);
        this.add(this.selectionPanel);
        this.interfaceController.apply();
    }

    void layoutBars(boolean tabs, FilmInterface.SideBar sideBar)
    {
        this.layoutBars(tabs, sideBar != FilmInterface.SideBar.NONE, sideBar == FilmInterface.SideBar.LEFT);
    }

    @Override
    public boolean hasMenuBar()
    {
        return this.interfaceController.hasMenuBar();
    }

    /** The setting outlives dashboards, so a callback left by a discarded panel must not act. */
    private void replayPanelsModeChanged()
    {
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();

        if (dashboard != null && dashboard.getPanel(UIFilmPanel.class) == this)
        {
            this.layoutController.applyReplayPanelsMode(this.workspace);
        }
    }

    FilmShellActions ensureShellActions()
    {
        if (this.shellActions == null)
        {
            this.shellActions = new FilmShellActions(FilmPanelHostWiring.shellActions(this));
        }

        return this.shellActions;
    }

    @Override
    public boolean isLayoutLocked()
    {
        return this.layoutController == null || this.layoutController.isLocked();
    }

    /** Dock headers already reserve space for panel controls. */
    public int getEditPanelTopOffsetPx()
    {
        return 0;
    }

    @Override
    protected boolean hasSidebar()
    {
        return false;
    }

    @Override
    protected void openDataManager()
    {
        this.dashboard.openAsset();
    }

    @Override
    public void fillToolsMenu(ContextMenuManager menu)
    {
        this.ensureShellActions().fillEditorToolsMenu(menu);
    }

    @Override
    public void fillHistoryToolsMenu(ContextMenuManager menu)
    {
        this.ensureShellActions().fillHistoryToolsMenu(menu);
    }

    @Override
    public void fillCollabToolsMenu(ContextMenuManager menu)
    {
        this.ensureShellActions().fillCollabToolsMenu(menu);
    }

    @Override
    public void fillPanelsMenu(ContextMenuManager menu)
    {
        this.layoutController.fillPanelsMenu(menu);
    }

    @Override
    public void fillLayoutMenu(ContextMenuManager menu)
    {
        this.layoutController.fillLayoutMenu(menu);
    }

    @Override
    public IKey getNewTabLabel()
    {
        return UIKeys.FILM_TABS_NEW_TAB;
    }

    @Override
    public boolean isWorkspace()
    {
        return true;
    }

    @Override
    public Icon getTabIcon(DataTab tab)
    {
        return this.isNewTab(tab) ? Icons.FOLDER : Icons.FILM;
    }

    public void renameFilmId(String from, String to)
    {
        this.ensureShellActions().renameFilmId(from, to);
    }

    public void renameFilmFolder(String fromPath, String name)
    {
        this.ensureShellActions().renameFilmFolder(fromPath, name);
    }

    public void deleteFilmIds(Set<String> ids)
    {
        this.ensureShellActions().deleteFilmIds(ids);
    }

    public void deleteFilmFolders(Set<String> folderPaths)
    {
        this.ensureShellActions().deleteFilmFolders(folderPaths);
    }

    public void updateTabVisibility()
    {
        this.tabVisibility.updateTabVisibility();
    }

    @Override
    public Icon getDockPanelIcon(String panelId)
    {
        return FilmPanelChrome.getDockPanelIcon(panelId);
    }

    @Override
    public IKey getDockPanelLabel(String panelId)
    {
        return FilmPanelChrome.getDockPanelLabel(this, this.videoWindows, panelId);
    }

    @Override
    public void fillDockPanelMenu(ContextMenuManager menu, String panelId)
    {
        this.layoutController.fillDockPanelMenu(menu, panelId);
    }

    @Override
    public boolean canFloatDockPanel(String panelId)
    {
        return this.videoWindows != null && this.videoWindows.contains(panelId);
    }

    @Override
    public void floatDockPanel(String panelId)
    {
        this.videoWindows.detach(panelId);
    }

    void hideVideoReference(String panelId)
    {
        this.videoWindows.hide(panelId);
    }

    @Override
    public void onDockPanelActivated(String panelId)
    {
        this.editorModes.focusPanel(panelId);
    }

    @Override
    public UIElement getDockParent()
    {
        return this.workspace;
    }

    @Override
    public Map<String, UIElement> getDockPanels()
    {
        return BBSModClient.getWindows().dockPanels(this, this.panelById);
    }

    @Override
    public UIElement getSplitterInsertAnchor()
    {
        return this.main;
    }

    public FilmDockLayout getDock()
    {
        return this.dock;
    }

    @Override
    public EditorLayoutNode getLayoutRoot()
    {
        return BBSSettings.editorLayoutSettings.getFilmLayoutRoot();
    }

    @Override
    public void setLayoutRoot(EditorLayoutNode root)
    {
        BBSSettings.editorLayoutSettings.setFilmLayoutRoot(root);
    }

    @Override
    public List<EditorLayoutNode.SplitterNode> getSplitters()
    {
        return BBSSettings.editorLayoutSettings.getFilmSplitters();
    }

    @Override
    public void setSplitterRatio(int index, float ratio)
    {
        BBSSettings.editorLayoutSettings.setFilmSplitterRatio(index, ratio);
    }

    @Override
    public EditorLayoutNode ensureRequiredPanels(EditorLayoutNode root)
    {
        return this.layoutController.ensurePanels(root);
    }

    /**
     * Mount/remove the Modifiers timeline panel and re-ensure the film dock when
     * {@link BBSSettings#modifiersEnabled} changes.
     */
    private void syncExperimentalModifiersFeature()
    {
        if (this.workspace != null)
        {
            this.workspace.syncModifiersFeature();
        }

        EditorLayoutNode root = BBSSettings.editorLayoutSettings.getFilmLayoutRoot();

        BBSSettings.editorLayoutSettings.setFilmLayoutRoot(this.ensureRequiredPanels(root));

        if (this.dock != null)
        {
            this.dock.clearPanelDragState();
            this.dock.setup(false);
            this.requestDockResize();
        }

        this.updateTabVisibility();
    }

    @Override
    public Set<String> getHiddenDockPanels()
    {
        return BBSSettings.editorLayoutSettings.getHiddenPanels(ValueEditorLayout.FILM);
    }

    @Override
    public void setHiddenDockPanels(Set<String> hidden)
    {
        BBSSettings.editorLayoutSettings.setHiddenPanels(ValueEditorLayout.FILM, hidden);
    }

    @Override
    public boolean isDockLayoutInteractionEnabled()
    {
        return this.getData() != null;
    }

    @Override
    public void onDockLayoutApplied()
    {
        this.updateTabVisibility();
    }

    @Override
    public void onSplitterDragEnd()
    {
        this.setLayoutRoot(this.getLayoutRoot());
        this.applyPreviewSizeToBBS();
    }

    @Override
    public void requestDockResize()
    {
        this.resize();
        this.resize();
    }

    @Override
    public UIContext getDockContext()
    {
        return this.getContext();
    }

    @Override
    protected boolean shouldAutoOpenListOnFirstResize()
    {
        return false;
    }

    @Override
    public void resize()
    {
        super.resize();
        this.dock.refreshViewport();
        this.updateTabVisibility();

        this.dock.syncSplitterHandleBoundsIfReady();

        if (this.editor.area.w >= FilmDockLayout.EDITOR_MIN_SIZE_FOR_PX_HANDLES && this.editor.area.h >= FilmDockLayout.EDITOR_MIN_SIZE_FOR_PX_HANDLES)
        {
            this.editor.resize();
        }

        boolean anySplitterDragging = this.dock.isAnySplitterDragging();

        if (!this.recorder.isExporting() && !anySplitterDragging
            && this.preview.area.w >= 2 && this.preview.area.h >= 2)
        {
            this.applyPreviewSizeToBBS();
        }
    }

    /**
     * Sets BBS fake window size to export resolution (from video settings).
     * Use when starting record, or when entering F1 fullscreen in film panel.
     */
    public static void applyExportSizeToBBS()
    {
        UIBaseMenu menu = UIScreen.getCurrentMenu();
        UIFilmPanel panel = menu instanceof UIDashboard dashboard ? dashboard.getPanel(UIFilmPanel.class) : null;
        FilmPreviewSizing.applyExportSizeToBBS(panel == null ? null : panel.getData());
    }

    /**
     * Restores BBS fake window size to the preview block size. Call after recording
     * ends so the preview is no longer at export resolution.
     */
    public void restorePreviewSize()
    {
        this.applyPreviewSizeToBBS();
    }

    /**
     * Applies the preview or export size to BBSRendering. Callers on this panel decide
     * when; {@link FilmPreviewSizing} owns the math.
     */
    void applyPreviewSizeToBBS()
    {
        FilmPreviewSizing.applyPreviewSizeToBBS(
            this.data,
            this.recorder.isExporting(),
            this.getPanelIndex() == 0,
            this.preview.getViewportWidth(),
            this.preview.getViewportHeight());
    }

    /**
     * Brings the inspector tab ({@code editArea}) to the front of its dock stack, so what was just picked (a clip, a keyframe) shows its properties. It does nothing when the
     * inspector is not in a stack with other tabs, is already the active one or is in a window of its own, nor while an undo or a redo restores the selection.
     */
    public void focusInspectorTab()
    {
        if (this.undoHandler != null && this.undoHandler.isApplyingUndo())
        {
            return;
        }

        if (BBSModClient.getWindows().isDetached(this, PANEL_EDIT_AREA_ID))
        {
            return;
        }

        DockStackInfo stack = this.dock.getDockStackByPanelId().get(PANEL_EDIT_AREA_ID);

        if (stack == null || !stack.isStacked() || PANEL_EDIT_AREA_ID.equals(stack.activePanelId))
        {
            return;
        }

        this.dock.activateDockStackTab(stack.getAnchorPanelId(), PANEL_EDIT_AREA_ID);
    }

    /**
     * Brings the replay timeline tab to the front of its dock stack and makes it the editor in use, so a pick in the viewport (a limb of a form, a replay) drives its pose keyframes
     * and not the ones of a timeline that was in front. It does nothing when that timeline is already the active tab.
     */
    public void focusReplayTimelineTab()
    {
        if (this.dock.isDockPanelActive("replayTimeline"))
        {
            return;
        }

        this.editorModes.focusPanel("replayTimeline");
        this.dock.activateDockStackTab("replayTimeline", "replayTimeline");
    }

    /**
     * Brings the replays list tab (Actors) to the front of its dock stack, as 2.2 does after an Alt pick of a replay in the viewport. With Actors and Properties merged in one
     * panel the list is that panel. It does nothing when the list is not in a stack with other tabs, is the active tab already or is in a window of its own.
     */
    public void focusReplaysListTab()
    {
        if (BBSModClient.getWindows().isDetached(this, PANEL_REPLAYS_LIST_ID))
        {
            return;
        }

        DockStackInfo stack = this.dock.getDockStackByPanelId().get(PANEL_REPLAYS_LIST_ID);

        if (stack == null || !stack.isStacked() || PANEL_REPLAYS_LIST_ID.equals(stack.activePanelId))
        {
            return;
        }

        this.dock.activateDockStackTab(stack.getAnchorPanelId(), PANEL_REPLAYS_LIST_ID);
    }

    public void pickClip(Clip clip, UIClipsPanel panel)
    {
        if (clip != null)
        {
            this.focusInspectorTab();
        }

        if (panel == this.cameraEditor)
        {
            this.setFlight(false);
        }
    }

    public int getPanelIndex()
    {
        return this.editorModes.getPanelIndex();
    }

    public void showPanel(int index)
    {
        this.editorModes.showPanel(index);
    }

    public void showPanel(UIElement element)
    {
        this.editorModes.showPanel(element);
    }

    public UIFilmController getController()
    {
        return this.controller;
    }

    public UIFilmUndoHandler getUndoHandler()
    {
        return this.undoHandler;
    }

    public FreeViews getFreeViews()
    {
        return this.freeViews;
    }

    /** The camera of the film as an object of the scene. */
    public MainViewNavigation getViewNavigation()
    {
        return this.viewNavigation;
    }

    public FilmCameraRig getCameraRig()
    {
        return this.cameraRig;
    }

    public RunnerCameraController getRunner()
    {
        return this.runner;
    }

    @Override
    protected UICRUDOverlayPanel createOverlayPanel()
    {
        return this.ensureShellActions().createOverlayPanel();
    }

    public void dupeCurrentFilmTo(String name)
    {
        this.ensureShellActions().dupeCurrentFilmTo(name);
    }

    @Override
    public void open()
    {
        super.open();
        this.lifecycle.open();

        if (this.replaysStale)
        {
            this.refreshReplays();
        }
    }

    /** Shows the replays and tracks that a take added; a panel that is not on screen does it when it opens. */
    public void showRecordedReplays()
    {
        if (UIScreen.getCurrentMenu() == this.dashboard)
        {
            this.refreshReplays();
        }
        else
        {
            this.replaysStale = true;
        }
    }

    private void refreshReplays()
    {
        this.replaysStale = false;
        this.replayEditor.replaysList.replays.refreshReplayList();
        this.replayEditor.updateChannelsList();
        this.getController().createEntities();
    }

    public void receiveActions(String filmId, int replayId, int tick, BaseType clips)
    {
        this.documentController.receiveActions(filmId, replayId, tick, clips);
    }

    public void applyRecordedKeyframes(Recorder recorder, Film film)
    {
        this.documentController.applyRecordedKeyframes(recorder, film);
    }

    @Override
    public void appear()
    {
        super.appear();
        this.lifecycle.appear();

        if (this.data == null && this.selectionPanel != null)
        {
            this.selectionPanel.refresh();
        }
        else if (this.data != null)
        {
            CollabFilmSnapshotClient.onFilmAppear(this);
        }
    }

    @Override
    public void close()
    {
        CollabFilmSnapshotClient.onFilmClosed(this, this.data);
        AssetLockClient.setCurrentFilm(null);

        if (this.freeViews != null)
        {
            this.freeViews.close();
        }

        this.closingPanel = true;

        try
        {
            super.close();
        }
        finally
        {
            this.closingPanel = false;
        }

        this.videoWindows.releasePlayers();
        this.lifecycle.close();
    }

    @Override
    public void disappear()
    {
        CollabFilmSnapshotClient.onFilmDisappear(this);

        if (this.freeViews != null)
        {
            this.freeViews.close();
        }

        super.disappear();
        this.videoWindows.releasePlayers();
        this.lifecycle.disappear();
    }

    @Override
    public boolean needsBackground()
    {
        return true;
    }

    @Override
    public boolean canPause()
    {
        return false;
    }

    @Override
    public boolean canRefresh()
    {
        return false;
    }

    @Override
    public ContentType getType()
    {
        return ContentType.FILMS;
    }

    @Override
    public IKey getTitle()
    {
        return UIKeys.FILM_TITLE;
    }

    @Override
    public void fillDefaultData(Film data)
    {
        super.fillDefaultData(data);

        this.documentController.fillDefaultData(data);
    }

    /** When the document was last saved, for the save icon to flash; -1 before the first save. */
    public long getSaveFlashStart()
    {
        return this.saveFlashStart;
    }

    @Override
    protected void notifySaved(UIContext context)
    {
        if (UIFilmStatusIcons.isActive(this))
        {
            this.saveFlashStart = System.currentTimeMillis();
        }
        else
        {
            super.notifySaved(context);
        }
    }

    public RenderQueue getRenderQueue()
    {
        return this.renderQueue;
    }

    public void openRenderQueueOverlay()
    {
        UIOverlay.addOverlay(this.getContext(), new UIRenderQueueOverlayPanel(this), 0.78F, 0.74F);
    }

    public void openBackupsOverlay()
    {
        if (this.data == null || this.getContext() == null)
        {
            return;
        }

        UIOverlay.addOverlay(this.getContext(), new UIFilmBackupsOverlayPanel(this), 380, 0.65F);
    }

    public void restoreBackupFilm(Film restored, String displayLabel)
    {
        if (restored == null || this.data == null)
        {
            return;
        }

        String filmId = this.data.getId();

        restored.setId(filmId);

        if (this.getType().getRepository() instanceof FilmRepository repository)
        {
            repository.save(filmId, restored.toData().asMap(), (saved) ->
            {
                if (!saved)
                {
                    if (this.getContext() != null)
                    {
                        this.getContext().notifyError(UIKeys.FILM_BACKUPS_LOAD_FAILED);
                    }

                    return;
                }

                this.fill(restored);
                this.documentController.markClean();
                CollabEditSyncQueue.markCommitted();

                if (this.getContext() != null)
                {
                    this.getContext().notifySuccess(UIKeys.FILM_BACKUPS_RESTORED.format(displayLabel));
                }
            });
        }
    }

    @Override
    public void fill(Film data)
    {
        Film previous = this.data;

        if (previous != null && previous != data)
        {
            CollabFilmSnapshotClient.onFilmTabClosed(this, previous);
        }

        CollabEditSyncQueue.reset();
        AssetLockClient.setCurrentFilm(data != null ? data.getId() : null);
        this.notifyServer(ActionState.STOP);
        super.fill(data);
        this.notifyServer(ActionState.RESTART);

        if (data != null)
        {
            CollabFilmSnapshotClient.onFilmFilled(this, data);
        }

        if (previous != data)
        {
            BBSMod.events.post(new FilmEditorDocumentEvent(this, previous, data));
        }
    }

    @Override
    protected void fillData(Film data)
    {
        this.documentController.fillData(data, this.lifecycle, this.filmUserActivity);
    }

    @Override
    protected boolean supportsDirtyTracking()
    {
        return true;
    }

    @Override
    public boolean hasUnsavedChanges()
    {
        return this.documentController.hasUnsavedChanges();
    }

    @Override
    protected void onSaveFailed()
    {
        this.documentController.markDirty();
    }

    public void markUnsavedChanges()
    {
        this.documentController.markDirty();
    }

    @Override
    public void save()
    {
        if (this.documentController.shouldSkipCloseSave(this.closingPanel))
        {
            return;
        }

        if (!this.hasUnsavedChanges())
        {
            return;
        }

        super.save();
    }

    @Override
    public void forceSave()
    {
        if (this.documentController.shouldSuppressForceSave())
        {
            this.dropSaveConfirmation();

            return;
        }

        this.documentController.beforeForceSave();
        super.forceSave();
        this.documentController.afterForceSave();
    }

    /**
     * Saves the film in full at once, even in the short time after a recording in which full saves are held back. The actions of a recording reach the editor after the recording was sent
     * to the server (they are captured there), and that was sent without them: held back, the film that the server plays never got them.
     */
    public void forceSaveNow()
    {
        this.documentController.beforeForceSave();
        super.forceSave();
        this.documentController.afterForceSave();
    }

    void persistThumbnail(Film film, String encoded)
    {
        if (this.data == film && !film.thumbnail.get().equals(encoded))
        {
            this.documentController.runWithoutDirty(() -> film.thumbnail.set(encoded));
            super.forceSave();
        }
    }

    /** Fills the editor with a film that code created, with the defaults of a new one. */
    public void fillNewFilm(Film film)
    {
        this.fillDefaultData(film);
        this.documentController.skipDetails();
        this.fill(film);
    }

    public void openFilmProperties()
    {
        this.presentation.openProperties();
    }

    @Override
    public void fillNames(Collection<String> names)
    {
        super.fillNames(names);

        if (this.selectionPanel != null)
        {
            this.selectionPanel.fillNames(names);
        }
    }

    public void undo()
    {
        this.documentController.undo();
        this.dashboard.getEasterEggs().onUndoPerformed();
    }

    public void redo()
    {
        this.documentController.redo();
    }

    public boolean isFlying()
    {
        return this.lifecycle.isFlying();
    }

    public void toggleFlight()
    {
        this.lifecycle.toggleFlight();
    }

    /**
     * Set flight mode
     */
    public void setFlight(boolean flight)
    {
        this.lifecycle.setFlight(flight);
    }

    public FilmFlightLook getFlightLook()
    {
        return this.flightLook;
    }

    public Vector2i getLoopingRange()
    {
        return this.tickLogic.getLoopingRange();
    }

    @Override
    public void update()
    {
        if (this.getContext() != null && this.secretPlay.getParent() == null)
        {
            this.getContext().menu.getRoot().add(this.secretPlay);
        }

        if (this.getContext() != null && this.fullscreenPlaybackBar.getParent() == null)
        {
            this.fullscreenPlaybackBar.attachToRoot();
        }

        this.playerToCamera = BBSSettings.editorPlayerFollowsCamera.get();
        this.controller.update();

        /* Only with the camera POV: the player has to be where the film camera is, not where the orbit or the flight look from */
        if (this.playerToCamera && this.data != null && !this.controller.isControlling() && this.controller.getPovMode() == UIFilmController.CAMERA_MODE_CAMERA)
        {
            this.teleportToCamera();
        }

        super.update();
    }

    /* Rendering code */

    @Override
    public void renderPanelBackground(UIContext context)
    {
        super.renderPanelBackground(context);

        /* With the interface hidden render() doesn't run, but detached windows can still edit the film */
        this.videoWindows.sync(context);

        if (this.undoHandler != null && !this.recorder.isExporting())
        {
            this.undoHandler.submitUndo();
        }

        this.preview.renderMenuBackdrop(context);
        this.tickLogic.update(context);
    }

    @Override
    protected void renderBackground(UIContext context)
    {
        super.renderBackground(context);

    }

    /**
     * Draw everything on the screen
     */
    @Override
    protected boolean subKeyPressed(UIContext context)
    {
        /* Consume Esc before UIBaseMenu closes the dashboard (2.2 interaction mode). */
        if (context.isPressed(Keys.CLOSE))
        {
            if (this.modifierClipBindingPick != null && this.modifierClipBindingPick.isActive())
            {
                this.modifierClipBindingPick.cancel();

                return true;
            }

            if (this.modifierTrackPick.isActive())
            {
                this.modifierTrackPick.cancel();

                return true;
            }
        }

        return super.subKeyPressed(context);
    }

    @Override
    public void render(UIContext context)
    {
        this.presentation.capture(BBSRendering.getTexture());
        this.videoWindows.sync(context);
        this.filmUserActivity.updateActiveTime(Minecraft.getInstance(), context, this.getData());

        if (this.controller.isControlling())
        {
            context.mouseX = context.mouseY = -1;
        }

        this.controller.orbit.update(context);

        if (this.undoHandler != null)
        {
            this.undoHandler.submitUndo();
        }

        this.tickLogic.update(context);

        this.area.render(context.batcher, BBSSettings.surfaceLight());

        if (this.editor.isVisible())
        {
            this.preview.area.render(context.batcher, Colors.A75);
        }

        super.render(context);

        this.filmUserActivity.maybeWarnFarFromCamera(context, this.camera);
    }

    @Override
    public void startRenderFrame(float tickDelta)
    {
        super.startRenderFrame(tickDelta);

        this.controller.startRenderFrame(tickDelta);
    }

    @Override
    public void renderInWorld(AbstractLevelRenderContext context)
    {
        super.renderInWorld(context);

        if (!BBSRendering.isIrisShadowPass())
        {
            this.lastProjection.set(BBSRendering.getProjectionMatrix());
            this.lastView.set(BBSRendering.getModelViewMatrix());
            if (LevelRenderContexts.poseStack(context) != null)
            {
                this.lastView.mul(LevelRenderContexts.poseStack(context).last().pose());
            }
        }

        this.controller.renderFrame(context);

        if (this.freeViews != null && this.freeViews.isDrawing())
        {
            SecondarySceneRenderer.get().capturePrimaryOverlay(FilmSceneAdapter.wrap(context), new Position(this.getWorldCamera()), this.freeViews::renderMarkers);
        }
    }

    /* IUICameraWorkDelegate implementation */

    public void notifyServer(ActionState state)
    {
        this.lifecycle.notifyServer(state);
    }

    public Camera getCamera()
    {
        SceneInteractionScope scope = SecondarySceneRenderer.get().getInteraction();

        if (scope != null && scope.film == this)
        {
            return scope.camera;
        }

        return this.camera;
    }

    /**
     * Fills {@code camera} with world position and the view/projection matrices used to draw the
     * film preview and capture world gizmos ({@link #lastView} / {@link #lastProjection}).
     */
    public void copyViewportCamera(Camera camera)
    {
        if (camera == null)
        {
            return;
        }

        camera.copy(this.getWorldCamera());
        camera.view.set(this.lastView);
        camera.projection.set(this.lastProjection);
    }

    public Camera getWorldCamera()
    {
        return BBSModClient.getCameraController().camera;
    }

    public CameraController getCameraController()
    {
        return BBSModClient.getCameraController();
    }

    @Override
    public int getCursor()
    {
        return this.runner.ticks;
    }

    @Override
    public void setCursor(int value)
    {
        this.tickLogic.markFlightEdit();

        this.runner.ticks = Math.max(0, value);
        this.controller.handEditor.updateCamera();

        this.notifyServer(ActionState.SEEK);
    }

    public boolean isRunning()
    {
        return this.runner.isRunning();
    }

    public void togglePlayback()
    {
        this.setFlight(false);

        this.runner.toggle(this.getCursor());
        this.tickLogic.setLastRunning(this.runner.isRunning());

        if (this.runner.isRunning())
        {
            this.cameraEditor.clips.scale.shiftIntoMiddle(this.getCursor());

            if (this.replayEditor.keyframeEditor != null)
            {
                this.replayEditor.keyframeEditor.view.getXAxis().shiftIntoMiddle(this.getCursor());
            }

            if (this.povEditor.keyframeEditor != null)
            {
                this.povEditor.keyframeEditor.view.getXAxis().shiftIntoMiddle(this.getCursor());
            }
        }
    }

    public boolean isPovTimelineActive()
    {
        return this.povEditor != null && this.dock != null && this.dock.isDockPanelActive(PANEL_POV_TIMELINE_ID);
    }

    public void syncActionEditorClips()
    {
        if (this.actionEditor == null)
        {
            return;
        }

        var replay = this.replayEditor == null ? null : this.replayEditor.getReplay();
        boolean usePovActions = replay != null
            && this.dock != null
            && this.dock.isDockPanelActive(PANEL_POV_TIMELINE_ID)
            && this.povEditor != null
            && this.povEditor.getCategory() == UIReplaysEditor.ReplayCategory.POV_ACTIONS;

        this.actionEditor.setClips(replay == null ? null : (usePovActions ? replay.pov.actions : replay.actions));
    }

    public boolean canUseKeybinds()
    {
        return !this.isFlying();
    }

    public void fillData()
    {
        this.cameraEditor.fillData();
        this.actionEditor.fillData();

        if (this.replayEditor.keyframeEditor != null && this.replayEditor.keyframeEditor.editor != null)
        {
            this.replayEditor.keyframeEditor.editor.update();
        }

        if (this.povEditor.keyframeEditor != null && this.povEditor.keyframeEditor.editor != null)
        {
            this.povEditor.keyframeEditor.editor.update();
        }
    }

    public void teleportToCamera()
    {
        Camera camera = this.getCamera();
        Vector3d cameraPos = camera.position;
        double x = cameraPos.x;
        double y = cameraPos.y;
        double z = cameraPos.z;

        PlayerUtils.teleport(x, y, z, MathUtils.toDeg(camera.rotation.y) - 180F, MathUtils.toDeg(camera.rotation.x));
    }

    public void setPlayerToCamera(boolean value)
    {
        this.playerToCamera = value;
        BBSSettings.editorPlayerFollowsCamera.set(value);
    }

    public boolean checkShowNoCamera()
    {
        boolean noCamera = this.getData().camera.calculateDuration() <= 0;

        if (noCamera)
        {
            UIOverlay.addOverlay(this.getContext(), new UIMessageOverlayPanel(
                UIKeys.FILM_NO_CAMERA_TITLE,
                UIKeys.FILM_NO_CAMERA_DESCRIPTION
            ));
        }

        return noCamera;
    }

    public void updateActors(String filmId, Map<String, Integer> actors)
    {
        if (this.data != null && this.data.getId().equals(filmId))
        {
            this.controller.updateActors(actors);
        }
    }

    @Override
    public boolean handleKeyPressed(UIContext context)
    {
        return this.controller.orbit.keyPressed(context, this.preview.area);
    }

    @Override
    public void applyUndoData(MapType data)
    {
        super.applyUndoData(data);

        this.documentController.applyUndoData(data);
    }

    @Override
    public void collectUndoData(MapType data)
    {
        super.collectUndoData(data);

        this.documentController.collectUndoData(data);
    }

    @Override
    protected boolean canSave(UIContext context)
    {
        return !this.recorder.isRecording()
            && !this.recorder.isExporting()
            && !Window.isMouseButtonPressed(0)
            && !Window.isMouseButtonPressed(1)
            && !Window.isMouseButtonPressed(2);
    }
}
