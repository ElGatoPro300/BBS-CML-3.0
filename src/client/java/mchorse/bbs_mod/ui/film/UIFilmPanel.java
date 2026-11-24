package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.ActionState;
import mchorse.bbs_mod.api.client.events.FilmEditorDocumentEvent;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.clips.overwrite.IdleClip;
import mchorse.bbs_mod.camera.controller.CameraController;
import mchorse.bbs_mod.camera.controller.RunnerCameraController;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.collab.commits.UIFilmCommitsView;
import mchorse.bbs_mod.collab.coop.CoopSessionClient;
import mchorse.bbs_mod.collab.film.CollabEditSyncQueue;
import mchorse.bbs_mod.collab.film.CollabFilmCache;
import mchorse.bbs_mod.collab.film.CollabFilmSnapshotClient;
import mchorse.bbs_mod.collab.film.CollabRecordingSync;
import mchorse.bbs_mod.collab.film.CollabUndoSync;
import mchorse.bbs_mod.collab.locks.AssetLockClient;
import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierClipBindingPickHost;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierClipBindingPickSession;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierReplayBindingPickHost;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierReplayBindingPickSession;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierTrackPickInteraction;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.settings.values.ui.ValueEditorLayout;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.DashboardWindowActions;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.IFlightSupported;
import mchorse.bbs_mod.ui.dashboard.panels.UIDataDashboardPanel;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.dashboard.panels.overlay.UICRUDOverlayPanel;
import mchorse.bbs_mod.ui.dashboard.panels.tabs.DataTab;
import mchorse.bbs_mod.ui.dashboard.panels.tabs.UIDataTabs;
import mchorse.bbs_mod.ui.dashboard.utils.IUIOrbitKeysHandler;
import mchorse.bbs_mod.ui.dock.DockLayoutHost;
import mchorse.bbs_mod.ui.dock.FilmDockLayout;
import mchorse.bbs_mod.ui.film.audio.UIAudioRecorder;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.film.utils.UIFilmUndoHandler;
import mchorse.bbs_mod.ui.film.views.FilmSceneAdapter;
import mchorse.bbs_mod.ui.film.views.SceneInteractionScope;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;
import mchorse.bbs_mod.ui.film.views.UIFreeCameraPanel;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.PlayerUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Colors;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;

import net.minecraft.client.MinecraftClient;

import org.joml.Matrix4f;
import org.joml.Vector2i;
import org.joml.Vector3d;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class UIFilmPanel extends UIDataDashboardPanel<Film> implements IFlightSupported, IUIOrbitKeysHandler, ICursor, DockLayoutHost, DashboardWindowActions
{
    RunnerCameraController runner;
    final Position position = new Position(0, 0, 0, 0, 0);

    public UIFilmSelectionPanel selectionPanel;

    private FilmWorkspace workspace;
    private FilmVideoWindows videoWindows;
    public UIElement main;
    public UIElement editArea;
    public UIFilmRecorder recorder;
    public UIFilmPreview preview;
    public UIFreeCameraPanel freeCamera;
    public UIFilmCommitsView commitsView;

    public UIIcon duplicateFilm;

    /* Main editors */
    public UIClipsPanel cameraEditor;
    public UIReplaysEditor replayEditor;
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
    UIFilmUndoHandler undoHandler;

    public final Matrix4f lastView = new Matrix4f();
    public final Matrix4f lastProjection = new Matrix4f();

    private final FilmEditorUserActivity filmUserActivity = new FilmEditorUserActivity();

    UIElement secretPlay;
    UIFilmFullscreenPlaybackBar fullscreenPlaybackBar;

    private boolean newFilm;
    private boolean closingPanel;
    final FilmPresentationController presentation = new FilmPresentationController(this);

    /* Docking: layout panels and drag-to-swap/split */
    final Map<String, UIElement> panelById = new LinkedHashMap<>();
    static final String PANEL_MAIN_ID = "main";
    static final String PANEL_PREVIEW_ID = "preview";
    static final String PANEL_EDIT_AREA_ID = "editArea";
    static final String PANEL_REPLAYS_LIST_ID = "replaysList";
    static final String PANEL_REPLAY_PROPS_ID = "replayProps";
    static final String PANEL_MODIFIERS_TIMELINE_ID = "modifiersTimeline";
    static final String PANEL_VARIABLES_ID = "variables";
    private static final String TAB_CHANNELS_ALIAS = ModifierReplayBindingPickHost.TAB_CHANNELS;
    final FilmDockLayout dock;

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
        this.editArea = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                if (BBSSettings.isSurfaceBlur())
                {
                    UIHomeBackground.renderAuroraSurface(context, this.area);
                }
                else
                {
                    this.area.render(context.batcher, BBSSettings.surfaceLight());
                }

                super.render(context);

                boolean hasVisibleChild = false;

                for (IUIElement child : this.getChildren())
                {
                    if (child.isVisible())
                    {
                        hasVisibleChild = true;
                        break;
                    }
                }

                if (!hasVisibleChild && this.area.w >= 40 && this.area.h >= 40)
                {
                    FontRenderer font = context.batcher.getFont();
                    String msg = font.limitToWidth(UIKeys.FILM_WORKSPACE_INSPECTOR_EMPTY.get(), this.area.w - 10);
                    int tw = font.getWidth(msg);
                    int cx = this.area.mx();
                    int cy = this.area.my();

                    context.batcher.icon(Icons.PROPERTIES, Colors.setA(Colors.WHITE, 0.18F), cx, cy - 14, 0.5F, 0.5F);
                    context.batcher.textShadow(msg, cx - tw / 2, cy + 4, Colors.setA(Colors.WHITE, 0.35F));
                }
            }
        };
        this.preview = new UIFilmPreview(this);
        this.freeCamera = new UIFreeCameraPanel(this);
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

        this.replayEditor = new UIReplaysEditor(this);
        this.replayEditor.setVisible(false);
        this.modifierBindingPick = new ModifierReplayBindingPickSession(this.createBindingPickHost());
        this.modifierClipBindingPick = new ModifierClipBindingPickSession(this.createClipBindingPickHost());
        this.actionEditor = new UIClipsPanel(this, BBSMod.getFactoryActionClips()).target(this.editArea);
        this.actionEditor.setVisible(false);

        this.panelById.put(PANEL_REPLAYS_LIST_ID, this.replayEditor.replaysList);
        this.panelById.put(PANEL_REPLAY_PROPS_ID, this.replayEditor.replayProperties);
        this.panelById.put(UIFreeCameraPanel.ID, this.freeCamera);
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
        this.actionEditor.setUndoId("action_editor");

        UIElement element = new UIElement()
        {
            @Override
            protected boolean subMouseScrolled(UIContext context)
            {
                if (Window.isCtrlPressed() && !UIFilmPanel.this.isFlying())
                {
                    int magnitude = Window.isShiftPressed() ? BBSSettings.editorJump.get() : 1;
                    int newCursor = UIFilmPanel.this.getCursor() + (int) Math.copySign(magnitude, context.mouseWheel);

                    UIFilmPanel.this.setCursor(newCursor);

                    return true;
                }

                return super.subMouseScrolled(context);
            }
        };

        this.add(element);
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

        this.selectionPanel.relative(this).y(UIDataTabs.TABS_HEIGHT_PX).w(1F).h(1F, -UIDataTabs.TABS_HEIGHT_PX);
        this.add(this.selectionPanel);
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
        switch (panelId)
        {
            case PANEL_PREVIEW_ID: return Icons.VIDEO_CAMERA;
            case UIFreeCameraPanel.ID: return Icons.CAMERA;
            case UIFilmCommitsView.ID: return Icons.GRAPH;
            case PANEL_EDIT_AREA_ID: return Icons.EDITOR;
            case PANEL_REPLAYS_LIST_ID: return Icons.LIST;
            case PANEL_REPLAY_PROPS_ID: return Icons.PROPERTIES;
            case PANEL_MAIN_ID: return Icons.FRUSTUM;
            case "replayTimeline": return Icons.SCENE;
            case "actionTimeline": return Icons.ACTION;
            case PANEL_MODIFIERS_TIMELINE_ID: return Icons.WRENCH;
            case PANEL_VARIABLES_ID: return Icons.CURVES;
            default: return Icons.FILE;
        }
    }

    @Override
    public IKey getDockPanelLabel(String panelId)
    {
        if ("replayTimeline".equals(panelId))
        {
            return () -> this.replayEditor.getCategory().name().startsWith("POV")
                ? UIKeys.POV.get("title").get() : UIKeys.FILM_WORKSPACE_CHANNELS.get();
        }
        if (this.videoWindows != null && this.videoWindows.contains(panelId))
        {
            return this.videoWindows.label(panelId);
        }
        return FilmWorkspace.label(panelId);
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
    private ModifierReplayBindingPickHost createBindingPickHost()
    {
        return new ModifierReplayBindingPickHost()
        {
            @Override
            public UIContext uiContext()
            {
                return UIFilmPanel.this.getContext();
            }

            @Override
            public String resolveActiveTimelineTabId()
            {
                if (UIFilmPanel.this.dock.isDockPanelActive(PANEL_MODIFIERS_TIMELINE_ID))
                {
                    return PANEL_MODIFIERS_TIMELINE_ID;
                }

                if (UIFilmPanel.this.dock.isDockPanelActive(TAB_CHANNELS_ALIAS))
                {
                    return TAB_CHANNELS_ALIAS;
                }

                return PANEL_MODIFIERS_TIMELINE_ID;
            }

            @Override
            public void activateTimelineTab(String panelId)
            {
                String id = panelId == null || panelId.isEmpty()
                    ? PANEL_MODIFIERS_TIMELINE_ID
                    : panelId;

                UIFilmPanel.this.dock.activateDockStackTab(PANEL_MODIFIERS_TIMELINE_ID, id);
            }

            @Override
            public UIReplaysEditor.ReplayCategory getReplayCategory()
            {
                return UIFilmPanel.this.replayEditor.getCategory();
            }

            @Override
            public void setReplayCategory(UIReplaysEditor.ReplayCategory category)
            {
                if (category != null)
                {
                    UIFilmPanel.this.replayEditor.setCategory(category);
                }
            }

            @Override
            public ModifierTrackPickInteraction getTrackPickInteraction()
            {
                return UIFilmPanel.this.modifierTrackPick;
            }
        };
    }

    private ModifierClipBindingPickHost createClipBindingPickHost()
    {
        return new ModifierClipBindingPickHost()
        {
            @Override
            public UIContext uiContext()
            {
                return UIFilmPanel.this.getContext();
            }

            @Override
            public Clips getCameraClips()
            {
                Film film = UIFilmPanel.this.getData();

                return film == null ? null : film.camera;
            }

            @Override
            public UIClipsPanel getCameraEditor()
            {
                return UIFilmPanel.this.cameraEditor;
            }

            @Override
            public String resolveActiveTimelineTabId()
            {
                if (UIFilmPanel.this.dock.isDockPanelActive(PANEL_MODIFIERS_TIMELINE_ID))
                {
                    return PANEL_MODIFIERS_TIMELINE_ID;
                }

                if (UIFilmPanel.this.dock.isDockPanelActive(PANEL_MAIN_ID))
                {
                    return PANEL_MAIN_ID;
                }

                return PANEL_MODIFIERS_TIMELINE_ID;
            }

            @Override
            public void focusCameraTimeline()
            {
                if (UIFilmPanel.this.editorModes != null)
                {
                    UIFilmPanel.this.editorModes.showPanel(UIFilmPanel.this.cameraEditor);
                }
            }

            @Override
            public void focusModifiersTimeline()
            {
                if (UIFilmPanel.this.editorModes != null)
                {
                    UIFilmPanel.this.editorModes.focusPanel(PANEL_MODIFIERS_TIMELINE_ID);
                }

                UIFilmPanel.this.dock.activateDockStackTab(
                    PANEL_MODIFIERS_TIMELINE_ID, PANEL_MODIFIERS_TIMELINE_ID
                );
            }

            @Override
            public void pickCameraClip(Clip clip)
            {
                UIFilmPanel.this.cameraEditor.pickClip(clip);
            }

            @Override
            public void embedKeyframeEditor(UIKeyframeEditor editor)
            {
                if (editor != null)
                {
                    UIFilmPanel.this.cameraEditor.embedView(editor);
                }
            }

            @Override
            public void clearEmbedView()
            {
                UIFilmPanel.this.cameraEditor.embedView(null);
            }

            @Override
            public ModifierTrackPickInteraction getTrackPickInteraction()
            {
                return UIFilmPanel.this.modifierTrackPick;
            }

            @Override
            public void wireEmbedTrackPick(UIKeyframeEditor editor, boolean enable)
            {
                if (editor == null || editor.view == null)
                {
                    return;
                }

                if (enable)
                {
                    editor.view.trackPickHandler(sheet ->
                        UIFilmPanel.this.modifierTrackPick.tryPick(sheet)
                    );
                    editor.view.trackPickHighlight(sheet ->
                        UIFilmPanel.this.modifierTrackPick.shouldHighlight(sheet)
                    );
                    editor.view.trackPickActive(UIFilmPanel.this.modifierTrackPick::isActive);
                    editor.view.trackPickCancel(UIFilmPanel.this.modifierTrackPick::cancel);
                }
                else
                {
                    editor.view.trackPickHandler(null);
                    editor.view.trackPickHighlight(null);
                    editor.view.trackPickActive(null);
                    editor.view.trackPickCancel(null);
                }
            }
        };
    }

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

    public void pickClip(Clip clip, UIClipsPanel panel)
    {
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
    }

    public void receiveActions(String filmId, int replayId, int tick, BaseType clips)
    {
        Film film = this.data;

        if (film != null && film.getId().equals(filmId) && CollectionUtils.inRange(film.replays.getList(), replayId))
        {
            BaseValue.edit(film.replays.getList().get(replayId), IValueListener.FLAG_UNMERGEABLE, (replay) ->
            {
                Clips newClips = new Clips("", BBSMod.getFactoryActionClips());

                newClips.fromData(clips);
                replay.actions.copyOver(newClips, tick);
            });
        }

        this.save();
    }

    public void applyRecordedKeyframes(Recorder recorder, Film film)
    {
        if (film == null || (CoopSessionClient.isInSession() && (CoopSessionClient.room == null || !film.getId().equals(CoopSessionClient.room.filmId))))
        {
            if (CoopSessionClient.isCoopTakeActive())
            {
                CoopSessionClient.sendTakeDirect(recorder);
            }

            return;
        }

        FilmRecordingMerge.applyRecordedKeyframes(recorder, film);

        Replay replay = recorder == null ? null : recorder.resolveTarget(film);

        if (replay != null)
        {
            CollabRecordingSync.finishSession(film, replay);
        }
        else if (recorder != null && recorder.isPovClipTake())
        {
            CollabRecordingSync.cancelSession();
        }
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

        if (this.freeCamera != null)
        {
            this.freeCamera.close();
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

        this.lifecycle.close();
    }

    @Override
    public void disappear()
    {
        CollabFilmSnapshotClient.onFilmDisappear(this);

        if (this.freeCamera != null)
        {
            this.freeCamera.close();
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

        IdleClip clip = new IdleClip();
        Camera camera = new Camera();
        MinecraftClient mc = MinecraftClient.getInstance();

        camera.set(mc.player, MathUtils.toRad(mc.options.getFov().getValue()));

        clip.layer.set(8);
        clip.duration.set(BBSSettings.getDefaultDuration());
        clip.fromCamera(camera);
        data.camera.addClip(clip);

        data.stampCreationTimeNow();
        this.presentation.initialize(data);

        this.newFilm = true;
    }

    @Override
    public void fill(Film data)
    {
        Film previous = this.data;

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
        if (this.data != null)
        {
            this.lifecycle.disableContext();
        }

        if (data != null)
        {
            this.undoHandler = new UIFilmUndoHandler(this);

            data.preCallback(this.undoHandler::handlePreValues);
            data.resolution.postCallback((value, flags) ->
            {
                if (this.data == data)
                {
                    this.applyPreviewSizeToBBS();
                }
            });
        }
        else
        {
            this.undoHandler = null;
        }

        this.duplicateFilm.setEnabled(data != null);

        this.actionEditor.setClips(null);
        this.runner.setWork(data == null ? null : data.camera);
        this.cameraEditor.setClips(data == null ? null : data.camera);
        this.replayEditor.setFilm(data);
        this.cameraEditor.pickClip(null);

        this.fillData();
        this.controller.createEntities();

        if (this.newFilm)
        {
            Clip main = this.data.camera.get(0);

            this.cameraEditor.clips.setSelected(main);
            this.cameraEditor.pickClip(main);
            this.getContext().defer(() ->
            {
                if (this.data == data)
                {
                    this.presentation.openProperties();
                }
            });
        }

        this.newFilm = false;

        if (data != null)
        {
            this.filmUserActivity.onFilmOpened();
        }
        else
        {
            this.filmUserActivity.reset();
        }

        this.updateTabVisibility();
    }

    @Override
    public void save()
    {
        if (this.closingPanel && CollabFilmClientNetwork.isConnected() && MinecraftClient.getInstance().getServer() == null && !CollabEditSyncQueue.hasDirtyEdits())
        {
            return;
        }

        super.save();
    }

    @Override
    public void forceSave()
    {
        if (CollabRecordingSync.shouldSuppressFullFilmSaveAfterRecording())
        {
            return;
        }

        CollabEditSyncQueue.flush(this);
        this.presentation.initialize(this.data);
        super.forceSave();
        this.presentation.saved();

        if (this.data != null && CollabFilmClientNetwork.isConnected())
        {
            String filmId = this.data.getId();

            if (!CollabFilmSnapshotClient.consumeCloseSaveBroadcastSuppressed(filmId) && !CollabFilmCache.isCachedFilmLoad(filmId))
            {
                CollabEditSyncQueue.markCommitted();
                CollabFilmClientNetwork.sendFilmSaveSync(filmId, this.data, true);
            }
        }
    }

    void persistThumbnail(Film film, String encoded)
    {
        if (this.data == film && !film.thumbnail.get().equals(encoded))
        {
            film.thumbnail.set(encoded);
            super.forceSave();
        }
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
        if (!BbsOpClientState.canEditPanel(this))
        {
            return;
        }

        if (this.data != null && this.data.getEditBinding() != null)
        {
            this.data.getEditBinding().requestUndo();

            return;
        }

        if (this.data != null && this.undoHandler.getUndoManager().undo(this.data))
        {
            UIUtils.playClick();
            CollabUndoSync.broadcast(this, false);
        }
    }

    public void redo()
    {
        if (!BbsOpClientState.canEditPanel(this))
        {
            return;
        }

        if (this.data != null && this.data.getEditBinding() != null)
        {
            this.data.getEditBinding().requestRedo();

            return;
        }

        if (this.data != null && this.undoHandler.getUndoManager().redo(this.data))
        {
            UIUtils.playClick();
            CollabUndoSync.broadcast(this, true);
        }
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

        if (this.playerToCamera && this.data != null && !this.controller.isControlling())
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
        this.videoWindows.sync();
        this.filmUserActivity.updateActiveTime(MinecraftClient.getInstance(), context, this.getData());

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
    public void renderInWorld(WorldRenderContext context)
    {
        super.renderInWorld(context);

        if (!BBSRendering.isIrisShadowPass())
        {
            this.lastProjection.set(RenderSystem.getProjectionMatrix());
            this.lastView.set(context.matrixStack().peek().getPositionMatrix());
        }

        this.controller.renderFrame(context);

        if (this.freeCamera != null && this.freeCamera.getView() != null)
        {
            SecondarySceneRenderer.get().capturePrimaryOverlay(FilmSceneAdapter.wrap(context), new Position(this.getWorldCamera()), this.freeCamera::renderMarker);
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
        }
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

        /* Modifiers shares the replay editor index but its own dock tab — do not
         * force replayTimeline via showPanel or undo jumps off Modifiers. */
        String tab = data.getString("timeline_tab");

        if (PANEL_MODIFIERS_TIMELINE_ID.equals(tab) || PANEL_VARIABLES_ID.equals(tab))
        {
            /* Stay on the tab the author was on (it may not share a stack with the Modifiers one) */
            this.dock.activateDockStackTab(tab, tab);
        }
        else
        {
            this.showPanel(data.getInt("panel"));
        }

        this.setCursor(data.getInt("tick"));
        this.controller.createEntities();
    }

    @Override
    public void collectUndoData(MapType data)
    {
        super.collectUndoData(data);

        data.putInt("panel", this.getPanelIndex());
        data.putInt("tick", this.getCursor());

        if (this.dock.isDockPanelActive(PANEL_VARIABLES_ID))
        {
            data.putString("timeline_tab", PANEL_VARIABLES_ID);
        }
        else if (this.dock.isDockPanelActive(PANEL_MODIFIERS_TIMELINE_ID))
        {
            data.putString("timeline_tab", PANEL_MODIFIERS_TIMELINE_ID);
        }
    }

    @Override
    protected boolean canSave(UIContext context)
    {
        return !this.recorder.isRecording();
    }
}
