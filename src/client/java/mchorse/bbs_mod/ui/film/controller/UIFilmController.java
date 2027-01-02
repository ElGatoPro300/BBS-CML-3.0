package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.ActionState;
import mchorse.bbs_mod.api.client.events.EditorViewportEvents;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.clips.CameraClipContext;
import mchorse.bbs_mod.camera.controller.RunnerCameraController;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.film.CameraPreviewTimeline;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.FilmActorHistory;
import mchorse.bbs_mod.film.groups.ReplayGroups;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.window.MousePosition;
import mchorse.bbs_mod.graphics.window.SceneContext;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.platform.GameKeys;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.ui.ValueOnionSkin;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.EditorSpectatorHelper;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.pov.FilmPovHandEditor;
import mchorse.bbs_mod.ui.film.pov.PovKeyframeInsertion;
import mchorse.bbs_mod.ui.film.replays.UIRecordOverlayPanel;
import mchorse.bbs_mod.ui.film.replays.UIReplayList;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditorUtils;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.context.UISimpleContextMenu;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.ui.utils.keys.KeyAction;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.RayTracing;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

import com.mojang.blaze3d.platform.InputConstants;

import io.netty.util.collection.IntObjectHashMap;
import io.netty.util.collection.IntObjectMap;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public class UIFilmController extends UIElement
{
    public static final int CAMERA_MODE_CAMERA = 0;
    public static final int CAMERA_MODE_FREE = 1;
    public static final int CAMERA_MODE_ORBIT = 2;
    public static final int CAMERA_MODE_FIRST_PERSON = 3;
    public static final int CAMERA_MODE_THIRD_PERSON_BACK = 4;
    public static final int CAMERA_MODE_THIRD_PERSON_FRONT = 5;

    public final UIFilmPanel panel;

    public FilmEditorController editorController;
    private Map<String, Integer> actors;

    public final FilmActorControl actorControl;
    public final FilmRecordingSession recordingSession;
    private final FilmControlInteraction controlInteraction = new FilmControlInteraction(this::isOwnActorBody);
    public final FilmPickingController picking;
    public final FilmPovHandEditor handEditor;
    public final FilmPovController povControl;

    private boolean instantKeyframes;

    public final OrbitFilmCameraController orbit = new OrbitFilmCameraController(this);
    private boolean paused;

    public UIFilmController(UIFilmPanel panel)
    {
        this.panel = panel;
        this.actorControl = new FilmActorControl(new ActorControlHost());
        this.recordingSession = new FilmRecordingSession(new RecordingSessionHost());
        this.handEditor = new FilmPovHandEditor(panel);
        this.picking = new FilmPickingController(new PickingHost());
        this.povControl = new FilmPovController(new PovHost());

        IKey category = UIKeys.FILM_CONTROLLER_KEYS_CATEGORY;

        Supplier<Boolean> hasActor = () -> this.getCurrentEntity() != null;
        Supplier<Boolean> hasTwoOrMoreReplays = () -> this.panel.getData() != null && this.panel.getData().replays.getList().size() >= 2;

        this.keys().register(Keys.FILM_CONTROLLER_START_RECORDING, this::pickRecording).active(hasActor).category(category);
        this.keys().register(Keys.FILM_CONTROLLER_INSERT_FRAME, () ->
        {
            this.insertFrame();
            UIUtils.playClick();
        }).active(hasActor).category(category);
        this.keys().register(Keys.FILM_CONTROLLER_TOGGLE_CONTROL, this::toggleControl).category(category);
        this.keys().register(Keys.FILM_CONTROLLER_TOGGLE_ORBIT_MODE, this::toggleOrbitMode).category(category);
        this.keys().register(Keys.FILM_CONTROLLER_TOGGLE_REPLAY_MENU, this::toggleReplayMenu).category(category);
        this.keys().register(Keys.FILM_CONTROLLER_MOVE_REPLAY_TO_CURSOR, () ->
        {
            Area area = this.panel.preview.getViewport();
            UIContext context = this.getContext();
            Level world = Minecraft.getInstance().level;
            Camera camera = this.panel.getCamera();

            HitResult result = RayTracing.rayTrace(
                world,
                RayTracing.fromVector3d(camera.position),
                RayTracing.fromVector3f(camera.getMouseDirection(context.mouseX, context.mouseY, area.x, area.y, area.w, area.h)),
                512F
            );

            if (result.getType() == HitResult.Type.BLOCK)
            {
                this.panel.replayEditor.moveReplay(result.getLocation().x, result.getLocation().y, result.getLocation().z);
            }
        }).active(hasActor).category(category);
        this.keys().register(Keys.FILM_CONTROLLER_RESTART_ACTIONS, this::restartActions).category(category);
        this.keys().register(Keys.FILM_CONTROLLER_TOGGLE_ONION_SKIN, () ->
        {
            this.getOnionSkin().enabled.toggle();

            UIUtils.playClick();
        }).category(category);
        this.keys().register(Keys.FILM_CONTROLLER_OPEN_REPLAYS, () ->
        {
            this.panel.showPanel(this.panel.replayEditor);
        }).category(category);
        this.keys().register(Keys.FILM_CONTROLLER_PREV_REPLAY, () -> this.switchReplay(-1)).active(hasTwoOrMoreReplays).category(category);
        this.keys().register(Keys.FILM_CONTROLLER_NEXT_REPLAY, () -> this.switchReplay(1)).active(hasTwoOrMoreReplays).category(category);

        this.noCulling();
    }

    private void switchReplay(int direction)
    {
        List<Replay> list = this.panel.getData().replays.getList();

        int index = list.indexOf(this.getReplay());
        int newIndex = MathUtils.cycler(index + direction, list);
        Replay replay = list.get(newIndex);

        this.panel.replayEditor.setReplay(replay);
        UIUtils.playClick();
    }

    public boolean isInstantKeyframes()
    {
        return this.instantKeyframes;
    }

    public void toggleInstantKeyframes()
    {
        this.instantKeyframes = !this.instantKeyframes;
    }

    public boolean isPaused()
    {
        return this.paused;
    }

    public void setPaused(boolean paused)
    {
        this.paused = paused;
    }

    public ValueOnionSkin getOnionSkin()
    {
        return BBSSettings.editorOnionSkin;
    }

    private int getTick()
    {
        return this.panel.getCursor();
    }

    private Replay getReplay()
    {
        return this.panel.replayEditor.getReplay();
    }

    public StencilFormFramebuffer getStencil()
    {
        return this.picking.getStencil();
    }

    public IEntity getCurrentEntity()
    {
        if (this.panel.getData() == null)
        {
            return null;
        }

        Replay r = this.panel.replayEditor.getReplay();

        if (r == null)
        {
            return null;
        }

        int idx = this.panel.getData().replays.getList().indexOf(r);

        return idx < 0 ? null : this.getEntities().get(idx);
    }

    /** The entity the orbit camera circles: the one of the replay, or the first replay of a group that is open. */
    public IEntity getOrbitEntity()
    {
        Replay r = this.panel.replayEditor.getReplay();
        Film film = this.panel.getData();

        if (film == null || r == null || !r.isGroup.get())
        {
            return this.getCurrentEntity();
        }

        List<Replay> all = film.replays.getList();
        int index = all.indexOf(r);

        if (index < 0)
        {
            return null;
        }

        for (int below : ReplayGroups.tree(all).descendantsOf(index))
        {
            if (!all.get(below).isGroup.get())
            {
                return this.getEntities().get(below);
            }
        }

        return null;
    }

    public int getPovMode()
    {
        return this.povControl.getPovMode();
    }

    public void setPov(int pov)
    {
        this.povControl.setPov(pov);
    }

    public void restartActions()
    {
        this.panel.notifyServer(ActionState.RESTART);
        this.createEntities();
    }

    public void createEntities()
    {
        this.stopRecording();

        if (this.actorControl.isControlling())
        {
            this.toggleControl();
        }

        this.editorController = new FilmEditorController(this.panel.getData(), this);
        this.editorController.createEntities();

        CameraClipContext context = this.panel.getRunner().getContext();

        context.entities.clear();
        context.entities.putAll(this.editorController.getEntities());
        context.history = new FilmActorHistory(this.editorController);
    }

    public IntObjectMap<IEntity> getEntities()
    {
        return this.editorController == null ? new IntObjectHashMap<>() : this.editorController.getEntities();
    }

    public Map<String, Integer> getActors()
    {
        return this.actors;
    }

    public void updateActors(Map<String, Integer> actors)
    {
        this.actors = actors;
    }

    /* Character control state (facades → FilmActorControl) */

    public IEntity getControlled()
    {
        return this.actorControl.getControlled();
    }

    public boolean isControlling()
    {
        return this.actorControl.isControlling();
    }

    public void toggleControl()
    {
        this.actorControl.toggleControl();
    }

    public boolean canControl()
    {
        return this.actorControl.canControl();
    }

    /**
     * While control has the OS cursor disabled, route LMB/RMB to the vanilla attack/use
     * from the controlled player instead of the editor under the invisible cursor
     */
    public boolean handleControlMousePress(int button)
    {
        if (!this.canControl())
        {
            return false;
        }

        /* Without the mod the actor is not the player, whose own body would hit and use things in the world */
        if (ClientNetwork.isIsBBSModOnServer())
        {
            EditorSpectatorHelper.ensurePlayableForControl();
            this.controlInteraction.press(button);
        }

        return true;
    }

    public boolean handleControlMouseRelease(int button)
    {
        if (!this.canControl())
        {
            return false;
        }

        if (ClientNetwork.isIsBBSModOnServer())
        {
            this.controlInteraction.release(button);
        }

        return true;
    }

    /**
     * Whether the UI mouse should be parked, so the invisible control cursor cannot
     * highlight timeline tracks and other widgets
     */
    public boolean shouldParkUiMouse()
    {
        return this.canControl();
    }

    private boolean isOwnActorBody(Entity entity)
    {
        Replay replay = this.getReplay();
        Integer entityId = replay == null || this.actors == null ? null : this.actors.get(replay.getId());

        return entity instanceof ActorEntity && entityId != null && entityId == entity.getId();
    }

    /* Recording (facades → FilmRecordingSession) */

    public boolean isPlaying()
    {
        boolean playing = !UIOverlay.has(this.getContext()) && this.panel.isRunning();

        if (this.isPaused())
        {
            playing = true;
        }

        return playing;
    }

    public boolean isRecording()
    {
        return this.recordingSession.isRecording();
    }

    public int getRecordingCountdown()
    {
        return this.recordingSession.getRecordingCountdown();
    }

    public List<String> getRecordingGroups()
    {
        return this.recordingSession.getRecordingGroups();
    }

    public void startRecording(List<String> groups)
    {
        this.recordingSession.startRecording(groups);
    }

    public void stopRecording()
    {
        this.recordingSession.stopRecording();
    }

    public void pickRecording()
    {
        this.recordingSession.pickRecording();
    }

    /* Input handling */

    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        if (this.canControl())
        {
            return true;
        }

        if (EditorViewportEvents.FILM_MOUSE_CLICKED.invoker().onMouse(this, context))
        {
            return true;
        }

        if (this.picking.mouseClicked(context))
        {
            return true;
        }

        return super.subMouseClicked(context);
    }

    @Override
    protected boolean subMouseReleased(UIContext context)
    {
        if (this.canControl())
        {
            return true;
        }

        if (EditorViewportEvents.FILM_MOUSE_RELEASED.invoker().onMouse(this, context))
        {
            return true;
        }

        this.picking.mouseReleased(context);

        this.orbit.stop();

        if (this.panel.isFlying() && context.mouseButton == 2)
        {
            this.panel.dashboard.orbit.release();
        }

        return super.subMouseReleased(context);
    }

    @Override
    protected boolean subKeyPressed(UIContext context)
    {
        if (this.canControl())
        {
            if (this.isControlling() && context.isPressed(InputCodes.KEY_ESCAPE))
            {
                this.toggleControl();
                UIUtils.playClick();

                return true;
            }
            else if (context.getKeyAction() == KeyAction.PRESSED && context.getKeyCode() >= InputCodes.KEY_1 && context.getKeyCode() <= InputCodes.KEY_6)
            {
                /* Switch mouse input mode */
                this.actorControl.setMouseMode(context.getKeyCode() - InputCodes.KEY_1);

                return true;
            }

            InputConstants.Key utilKey = GameKeys.of(context.getKeyCode(), context.getScanCode());

            if (this.actorControl.canControlWithKeyboard(utilKey))
            {
                return true;
            }
        }

        return super.subKeyPressed(context);
    }

    public Icon getOrbitModeIcon()
    {
        return this.povControl.getOrbitModeIcon();
    }

    public Icon getOrbitModeIcon(int povMode)
    {
        return this.povControl.getOrbitModeIcon(povMode);
    }

    public void toggleOrbitMode()
    {
        this.povControl.toggleOrbitMode();
    }

    public void toggleReplayMenu()
    {
        if (this.actorControl.isControlling())
        {
            return;
        }

        UISimpleContextMenu menu = new UISimpleContextMenu();

        menu.actions.scroll.scrollItemSize = 30;

        this.getContext().replaceContextMenu((manager) ->
        {
            manager.custom(menu);
            manager.autoKeys();

            for (Replay replay : this.panel.getData().replays.getList())
            {
                int color = this.getReplay() == replay ? BBSSettings.primaryColor(0) : 0;

                manager.action(new ReplayContextAction(replay, IKey.raw(replay.getName()), () ->
                {
                    this.panel.replayEditor.setReplay(replay, false, false);

                    UIReplayList list = this.panel.replayEditor.replaysList.replays;

                    list.scrollToReplay(replay);

                    UIUtils.playClick();
                }, color));
            }
        });
    }

    public void handleCamera(Camera camera, float transition)
    {
        this.povControl.handleCamera(camera, transition);
    }

    public void insertFrame()
    {
        Replay replay = this.getReplay();

        if (replay == null)
        {
            return;
        }

        UIReplaysEditor.ReplayCategory category = this.handEditor.active()
            ? this.panel.povEditor.getCategory()
            : this.panel.replayEditor.getCategory();

        if (category == UIReplaysEditor.ReplayCategory.MODEL)
        {
            return;
        }

        if (category == UIReplaysEditor.ReplayCategory.POSE)
        {
            UIReplaysEditorUtils.insertPoseKeyframesAtTick(replay, this.getTick());
            return;
        }

        if (category.name().startsWith("POV"))
        {
            PovKeyframeInsertion.insert(replay, category, this.getTick());
            return;
        }

        if (category == UIReplaysEditor.ReplayCategory.ACTIONS)
        {
            BaseValue.edit(replay.keyframes, keyframes -> keyframes.record(this.getTick(), this.getCurrentEntity(), List.of(ReplayKeyframes.GROUP_ACTIONS)));

            return;
        }

        /* PLAYER */
        if (Window.isCtrlPressed())
        {
            this.actorControl.toggleMousePointer(false);

            UIRecordOverlayPanel panel = new UIRecordOverlayPanel(
                UIKeys.FILM_CONTROLLER_INSERT_FRAME_TITLE,
                UIKeys.FILM_CONTROLLER_INSERT_FRAME_DESCRIPTION,
                (groups) ->
                {
                    BaseValue.edit(replay.keyframes, (keyframes) ->
                    {
                        keyframes.record(this.getTick(), this.getCurrentEntity(), groups);
                    });
                }
            );

            panel.onClose((event) -> this.actorControl.toggleMousePointer(this.actorControl.isControlling()));

            UIOverlay.addOverlay(this.getContext(), panel);
        }
        else
        {
            List<String> groups = this.actorControl.getInputGroups();

            BaseValue.edit(replay.keyframes, (keyframes) ->
            {
                keyframes.record(this.getTick(), this.getCurrentEntity(), groups);
            });
        }
    }

    /* Update */

    public void update()
    {
        Film film = this.panel.getData();

        if (film == null)
        {
            return;
        }

        RunnerCameraController runner = this.panel.getRunner();

        this.recordingSession.update(runner);

        if (this.editorController != null)
        {
            this.editorController.update();
        }

        if (this.canControl())
        {
            this.actorControl.updateControls();

            if (ClientNetwork.isIsBBSModOnServer())
            {
                this.controlInteraction.updateBlockBreaking(Window.isMouseButtonPressed(InputCodes.MOUSE_BUTTON_LEFT));
            }
        }
    }

    /* Render */

    public void renderHUD(UIContext context, Area area)
    {
        EditorViewportEvents.FILM_FRAME.invoker().onFrame(this, context);

        this.actorControl.renderStickGuides(context, area);
        this.recordingSession.renderRecordingBadge(context, area);
        this.picking.renderChromeHud(context, area);
        this.picking.renderPickingPreview(context, area);

        this.orbit.handleOrbiting(context);
    }

    public void startRenderFrame(float tickDelta)
    {
        this.handEditor.beginFrame();
        if (this.editorController != null)
        {
            this.editorController.startRenderFrame(tickDelta);
        }
    }

    public void renderFrame(SceneContext context)
    {
        if (BBSRendering.isIrisShadowPass())
        {
            if (this.editorController != null)
            {
                this.editorController.renderShadowCasters(context);
            }

            return;
        }

        this.picking.setWorldRenderContext(context);

        GlState.enableDepthTest();

        if (this.editorController != null)
        {
            this.editorController.render(context);

            int povMode = this.panel.getController().getPovMode();

            if (povMode != UIFilmController.CAMERA_MODE_CAMERA && BBSSettings.recordingCameraPreview.get())
            {
                RunnerCameraController runner = this.panel.getRunner();
                int duration = runner.getContext().clips == null ? 0 : runner.getContext().clips.calculateDuration();

                CameraPreviewTimeline.render(runner.getContext().clips, runner.ticks, context.deltaUnfrozen(), duration, runner.getPosition(), context.camera(), context.matrixStack());
            }
        }

        MouseHandler mouse = Minecraft.getInstance().mouseHandler;
        int x = (int) MousePosition.x();
        int y = (int) MousePosition.y();

        this.actorControl.handleControlMouse(x, y);

        GlState.disableDepthTest();
    }

    public boolean isReplayGizmoActive()
    {
        return this.panel.replayEditor.getCategory() == UIReplaysEditor.ReplayCategory.PLAYER
            && !this.panel.recorder.isRecording() && !this.panel.isFlying()
            && !this.actorControl.isControlling() && this.getPovMode() != CAMERA_MODE_FIRST_PERSON
            && !this.panel.getCameraRig().isSelected() && !this.isDrawingPath();
    }

    /** Whether a path is being drawn in the view, which has no gizmo then. */
    public boolean isDrawingPath()
    {
        return this.panel.preview.getPathTool().isActive();
    }

    /** The bone the gizmo is on, or null while it is on something else. */
    public Pair<String, TransformSpace> getBone()
    {
        return this.panel.getCameraRig().isSelected() || this.isDrawingPath() ? null : this.findBone();
    }

    /** The path of the bone the keyframes that are open are of, or {@code null}. */
    String getEditedBone()
    {
        if (this.isDrawingPath())
        {
            return this.panel.preview.getPathTool().getBone();
        }

        UIKeyframeEditor keyframeEditor = this.panel.replayEditor.keyframeEditor;

        return keyframeEditor == null || this.panel.recorder.isRecording() ? null : keyframeEditor.getEditedBone();
    }

    /** The bone that is selected in the keyframes. */
    Pair<String, TransformSpace> findBone()
    {
        if (this.handEditor.active() || this.panel.replayEditor.getCategory() == UIReplaysEditor.ReplayCategory.PLAYER)
        {
            return null;
        }

        UIKeyframeEditor keyframeEditor = this.panel.replayEditor.keyframeEditor;

        return keyframeEditor != null ? keyframeEditor.getBone() : null;
    }

    private final class ActorControlHost implements FilmActorControl.Host
    {
        @Override
        public UIContext uiContext()
        {
            return UIFilmController.this.getContext();
        }

        @Override
        public UIFilmPanel panel()
        {
            return UIFilmController.this.panel;
        }

        @Override
        public IEntity currentEntity()
        {
            return UIFilmController.this.getCurrentEntity();
        }

        @Override
        public IntObjectMap<IEntity> entities()
        {
            return UIFilmController.this.getEntities();
        }

        @Override
        public boolean isRecording()
        {
            return UIFilmController.this.isRecording();
        }

        @Override
        public void stopRecording()
        {
            UIFilmController.this.stopRecording();
        }

        @Override
        public void insertFrame()
        {
            UIFilmController.this.insertFrame();
        }

        @Override
        public boolean isInstantKeyframes()
        {
            return UIFilmController.this.isInstantKeyframes();
        }
    }

    private final class RecordingSessionHost implements FilmRecordingSession.Host
    {
        @Override
        public UIContext uiContext()
        {
            return UIFilmController.this.getContext();
        }

        @Override
        public UIFilmPanel panel()
        {
            return UIFilmController.this.panel;
        }

        @Override
        public FilmActorControl actorControl()
        {
            return UIFilmController.this.actorControl;
        }

        @Override
        public int getTick()
        {
            return UIFilmController.this.getTick();
        }

        @Override
        public Replay getReplay()
        {
            return UIFilmController.this.getReplay();
        }
    }

    private final class PickingHost implements FilmPickingController.Host
    {
        @Override
        public UIContext uiContext()
        {
            return UIFilmController.this.getContext();
        }

        @Override
        public UIFilmPanel panel()
        {
            return UIFilmController.this.panel;
        }

        @Override
        public FilmActorControl actorControl()
        {
            return UIFilmController.this.actorControl;
        }

        @Override
        public IntObjectMap<IEntity> entities()
        {
            return UIFilmController.this.getEntities();
        }

        @Override
        public IEntity currentEntity()
        {
            return UIFilmController.this.getCurrentEntity();
        }

        @Override
        public boolean isPlaying()
        {
            return UIFilmController.this.isPlaying();
        }

        @Override
        public int getPovMode()
        {
            return UIFilmController.this.getPovMode();
        }

        @Override
        public Pair<String, TransformSpace> getBone()
        {
            return UIFilmController.this.getBone();
        }
    }

    private final class PovHost implements FilmPovController.Host
    {
        @Override
        public UIContext uiContext()
        {
            return UIFilmController.this.getContext();
        }

        @Override
        public UIFilmPanel panel()
        {
            return UIFilmController.this.panel;
        }

        @Override
        public FilmActorControl actorControl()
        {
            return UIFilmController.this.actorControl;
        }

        @Override
        public OrbitFilmCameraController orbit()
        {
            return UIFilmController.this.orbit;
        }

        @Override
        public IEntity currentEntity()
        {
            return UIFilmController.this.getCurrentEntity();
        }
    }
}
