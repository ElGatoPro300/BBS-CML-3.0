package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.render.LevelRenderContexts;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.FilmControllerContext;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.RenderTypeDrawScissor;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.pov.FilmPovHandEditor;
import mchorse.bbs_mod.ui.film.pov.PovHandEditScene;
import mchorse.bbs_mod.ui.film.replays.PoseBoneHierarchy;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditorUtils;
import mchorse.bbs_mod.ui.film.views.SceneInteractionScope;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;
import mchorse.bbs_mod.ui.film.views.ViewPickingController;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.ui.utils.GizmoInteraction;
import mchorse.bbs_mod.ui.utils.GizmoViewport;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.ui.windows.DetachedWindow;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;

import net.fabricmc.fabric.api.client.rendering.v1.level.AbstractLevelRenderContext;

import net.minecraft.client.Minecraft;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.CompareOp;

import io.netty.util.collection.IntObjectMap;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/**
 * Stencil picking, gizmo arming, alt-pick replay, picker preview, and residual HUD chrome.
 */
public class FilmPickingController implements GizmoViewport
{
    public interface Host
    {
        UIContext uiContext();

        UIFilmPanel panel();

        FilmActorControl actorControl();

        IntObjectMap<IEntity> entities();

        IEntity currentEntity();

        boolean isPlaying();

        int getPovMode();

        Pair<String, TransformSpace> getBone();
    }

    private final Host host;

    private IEntity hoveredEntity;
    private final StencilFormFramebuffer stencil = new StencilFormFramebuffer();
    private final StencilMap stencilMap = new StencilMap();
    private final GizmoInteraction gizmo = new GizmoInteraction(this);
    private AbstractLevelRenderContext worldRenderContext;
    private ReplayGizmoTransform replayTransform;
    private CameraGizmoTransform cameraTransform;
    private final Map<IEntity, Integer> altPickingColors = new IdentityHashMap<>();
    /** Armed by a widget that wants a replay: the view then highlights replays as with Alt, and a click gives the one under the mouse. */
    private Consumer<Replay> pickRequest;
    private final Map<Integer, PovHandEditScene.Target> handTargets = new HashMap<>();

    public FilmPickingController(Host host)
    {
        this.host = host;
    }

    /** Arms the view: the next click on a replay is given to the callback instead of selecting it; Escape or a click on nothing cancels. */
    public void requestPick(Consumer<Replay> callback)
    {
        this.pickRequest = callback;
    }

    public void cancelPick()
    {
        this.pickRequest = null;
    }

    public boolean isPickRequested()
    {
        return this.pickRequest != null;
    }

    public Host getHost()
    {
        return this.host;
    }

    public StencilFormFramebuffer getStencil()
    {
        return this.stencil;
    }

    public void setLevelRenderContext(AbstractLevelRenderContext context)
    {
        this.worldRenderContext = context;
    }

    private FilmPovHandEditor hands()
    {
        return this.host.panel().getController().handEditor;
    }

    private FilmCameraRig rig()
    {
        return this.host.panel().getCameraRig();
    }

    private boolean isMainView()
    {
        return !(this instanceof ViewPickingController);
    }

    protected PovHandEditScene handScene()
    {
        return this.hands().primaryScene();
    }

    private Camera handCamera()
    {
        SceneInteractionScope scope = SecondarySceneRenderer.get().getInteraction();
        return scope != null && scope.film == this.host.panel() ? scope.camera : null;
    }

    /**
     * @return true if the click was consumed by gizmo or alt-pick
     */
    public boolean mouseClicked(UIContext context)
    {
        if (!this.getGizmoArea().isInside(context) || this.host.panel().isFlying() || this.host.actorControl().isControlling())
        {
            return false;
        }

        /* Someone waits for a place of the world: what is around the gizmo is a place too */
        if (this.isMainView() && this.host.panel().preview.getInteractions().isActive())
        {
            return false;
        }

        if (this.pickRequest != null)
        {
            Consumer<Replay> callback = this.pickRequest;
            IEntity picked = this.hoveredEntity;
            int index = picked == null ? -1 : CollectionUtils.getKey(this.host.entities(), picked);

            this.pickRequest = null;

            if (context.mouseButton == 0 && index >= 0)
            {
                callback.accept(this.host.panel().getData().replays.getList().get(index));
            }

            return true;
        }

        if (this.hands().active() && context.mouseButton == 0)
        {
            if (!(this instanceof ViewPickingController))
            {
                this.updatePicking(context, this.getGizmoArea());
            }
            if (this.canUseGizmo() && (this.gizmo.mouseClickedHandle(context)
                || (!Window.isCtrlPressed() && !Window.isShiftPressed() && this.gizmo.mouseClickedSphere(context))))
            {
                return true;
            }
            if (!this.hands().select(this.handScene(), this.handTargets.get(this.stencil.getIndex())))
            {
                this.hands().clearSelection();
            }
            return true;
        }

        if (this.canUseGizmo() && (this.gizmo.mouseClickedHandle(context)
            || (!Window.isCtrlPressed() && !Window.isShiftPressed() && this.gizmo.mouseClickedSphere(context))))
        {
            return true;
        }

        if (this.rig().click(context, this.getGizmoArea(), this.isMainView()))
        {
            return true;
        }

        if (context.mouseButton == 0 && Window.isAltPressed() && this.hoveredEntity != null)
        {
            this.pickEntity(this.hoveredEntity);

            return true;
        }

        return false;
    }

    public void mouseReleased(UIContext context)
    {
        if (context.mouseButton == 0)
        {
            this.gizmo.mouseReleased(context);
            this.gizmo.stop();
            this.clearReplayTransform();
        }
    }

    @Override
    public StencilFormFramebuffer getGizmoStencil()
    {
        return this.stencil;
    }

    @Override
    public Matrix4f getGizmoProjection()
    {
        PovHandEditScene scene = this.handScene();
        if (this.hands().active() && this.hands().valid(scene))
        {
            return this.hands().projection(scene, this.handCamera());
        }
        return this.host.panel().lastProjection;
    }

    @Override
    public Area getGizmoArea()
    {
        return this.host.panel().preview.getViewport();
    }

    @Override
    public boolean startGizmo(UIContext context, int stencilIndex)
    {
        if (this.worldRenderContext == null || !this.canUseGizmo())
        {
            return false;
        }

        if (!(this instanceof ViewPickingController))
        {
            SecondarySceneRenderer.get().setPrimaryEditingContext(context);
        }

        if (this.hands().active())
        {
            return this.hands().startGizmo(this.handScene(), this.handCamera(), this.getGizmoArea(), context, stencilIndex);
        }

        if (this.rig().hasGizmo(this.isMainView()))
        {
            return this.startCameraGizmo(context, stencilIndex);
        }

        if (this.host.panel().getController().isReplayGizmoActive())
        {
            if (this.host.panel().isRunning())
            {
                this.host.panel().togglePlayback();
            }

            this.clearReplayTransform();
            this.replayTransform = new ReplayGizmoTransform(this.host);
            /* Invisible so pumpIfHidden drives the drag; do not panel.add —
             * promotePendingPick / gizmo.update run during renderPickingPreview
             * and would ConcurrentModificationException on the film children. */
            this.replayTransform.setVisible(false);
            GizmoDrag replayDrag = new FilmGizmoDrag(this.host, this.worldRenderContext).buildReplay(this.replayTransform);

            if (replayDrag != null && Gizmo.INSTANCE.start(stencilIndex, context.mouseX, context.mouseY, this.replayTransform, replayDrag))
            {
                return true;
            }

            this.clearReplayTransform();

            return false;
        }

        UIPropTransform transform = UIReplaysEditorUtils.getEditableTransform(this.host.panel().replayEditor.keyframeEditor);
        GizmoDrag drag = new FilmGizmoDrag(this.host, this.worldRenderContext).build(transform);

        return drag != null && Gizmo.INSTANCE.start(stencilIndex, context.mouseX, context.mouseY, transform, drag);
    }

    private boolean startCameraGizmo(UIContext context, int stencilIndex)
    {
        if (this.host.panel().isRunning())
        {
            this.host.panel().togglePlayback();
        }

        this.clearReplayTransform();
        this.cameraTransform = new CameraGizmoTransform(this.host, this.rig(), this.rig().findClip());
        /* Invisible for the same reason as the transform of the replay */
        this.cameraTransform.setVisible(false);

        GizmoDrag drag = new FilmGizmoDrag(this.host, this.worldRenderContext).buildCamera(this.cameraTransform.getStart().angle);

        if (drag != null && Gizmo.INSTANCE.start(stencilIndex, context.mouseX, context.mouseY, this.cameraTransform, drag))
        {
            return true;
        }

        this.clearReplayTransform();

        return false;
    }

    private void clearReplayTransform()
    {
        /* Adapter is never panel-mounted; nulling is enough. */
        this.replayTransform = null;
        this.cameraTransform = null;
    }

    private boolean canUseGizmo()
    {
        if (this.hands().active())
        {
            return UIBaseMenu.shouldRenderAxes() && !Window.isAltPressed()
                && this.hands().currentTarget(this.handScene(), this.handCamera()) != null;
        }

        if (this.rig().hasGizmo(this.isMainView()))
        {
            return UIBaseMenu.shouldRenderAxes() && !Window.isAltPressed() && this.pickRequest == null
                && !this.host.panel().isFlying() && !this.host.actorControl().isControlling();
        }

        return UIBaseMenu.shouldRenderAxes() && !Window.isAltPressed() && this.pickRequest == null
            && !this.host.panel().isFlying() && !this.host.actorControl().isControlling()
            && this.host.getPovMode() != UIFilmController.CAMERA_MODE_FIRST_PERSON
            && !this.host.panel().recorder.isRecording() && this.host.currentEntity() != null
            && (this.host.panel().getController().isReplayGizmoActive() || this.host.getBone() != null);
    }

    @Override
    public Grip getGrip(Form form, String bone)
    {
        if (this.hands().active() || this.host.panel().getController().isReplayGizmoActive() || this.rig().hasGizmo(this.isMainView())
            || !MarkedBonePicking.allows(form, bone))
        {
            return Grip.NONE;
        }

        Pair<String, TransformSpace> current = this.host.getBone();

        return current == null ? Grip.NONE : current.a.equals(StringUtils.combinePaths(FormUtils.getPath(form), bone)) ? Grip.CURRENT : Grip.OTHER;
    }

    /** Drags the bone that a press just picked, if the cursor moves before the release. */
    public void grab(UIContext context, Pair<Form, String> pair)
    {
        this.gizmo.grab(context, pair.a, pair.b);
    }

    @Override
    public void pickGizmoForm(UIContext context, Form form, String bone)
    {
        if (this.hands().active())
        {
            this.hands().select(this.handScene(), this.handTargets.get(this.stencil.getIndex()));
            return;
        }

        if (this.host.panel().getController().isReplayGizmoActive())
        {
            return;
        }

        UIReplaysEditorUtils.pickFormWithOffers(context, new Pair<>(form, bone),
            (pickedForm, pickedBone, insert) ->
            {
                this.host.panel().focusReplayTimelineTab();
                UIReplaysEditorUtils.pickForm(this.host.panel().replayEditor.keyframeEditor, this.host.panel(), pickedForm, pickedBone, insert);
            });
    }

    public void pickEntity(IEntity entity)
    {
        UIFilmPanel panel = this.host.panel();
        int index = CollectionUtils.getKey(this.host.entities(), entity);

        panel.replayEditor.setReplay(panel.getData().replays.getList().get(index));
        panel.focusReplayTimelineTab();
        panel.focusReplaysListTab();

        if (panel.getPanelIndex() != 1)
        {
            panel.showPanel(panel.replayEditor);
        }
    }

    public void renderChromeHud(UIContext context, Area area)
    {
        if (!BBSSettings.editorFilmOverlayVisible.get() || !BBSSettings.editorViewportHudVisible.get())
        {
            return;
        }

        FontRenderer font = context.batcher.getFont();
        UIFilmPanel panel = this.host.panel();
        int x = area.ex() - 4;
        int y = area.y + 5;

        if (panel.isFlying())
        {
            String label = UIKeys.FILM_CONTROLLER_SPEED.format(panel.dashboard.orbit.speed.getValue()).get();
            int w = font.getWidth(label);

            context.batcher.textCard(label, x - w, y, Colors.WHITE, Colors.A50);

            y += font.getHeight() + 7;
        }

        Replay replay = panel.replayEditor.getReplay();

        if (replay != null)
        {
            String label = replay.getName();
            int w = font.getWidth(label);

            context.batcher.textCard(label, x - w, y, Colors.WHITE, Colors.A50);

            Form form = replay.form.get();

            if (form != null)
            {
                x -= w + 35;
                y -= 5;

                context.batcher.clip(x, y - 10, 40, 40, context);

                y -= 10;

                FormUtilsClient.renderUI(form, context, x, y, x + 40, y + 40);

                context.batcher.unclip(context);
            }
        }
    }

    public void renderPickingPreview(UIContext context, Area area)
    {
        if (!(this instanceof ViewPickingController) && SecondarySceneRenderer.get().isEditingSecondary())
        {
            return;
        }

        if (this.hands().active() && !(this instanceof ViewPickingController))
        {
            DetachedWindow input = BBSModClient.getWindows().getInputWindow();
            if (input != null && input.getMenu() != context.menu)
            {
                Gizmo.INSTANCE.forgetPlacement();
                this.stencil.clearPicking();
                return;
            }
        }

        this.renderPickingPreviewBody(context, area);

        if (!(this instanceof ViewPickingController))
        {
            UIContext primary = SecondarySceneRenderer.get().getPrimaryEditingContext();

            if (primary != null && Gizmo.INSTANCE.getTrackedGesture() != null)
            {
                Gizmo.INSTANCE.getTrackedGesture().pump(primary);
            }
        }
    }

    private boolean updatePickingStencil(UIContext context, Area area)
    {
        /* Only a placement captured by this picking pass may be drawn in this view. */
        Gizmo.INSTANCE.forgetPlacement();
        this.handTargets.clear();

        if (this.hands().active())
        {
            this.hoveredEntity = null;
            this.stencil.clearPicking();
            PovHandEditScene scene = this.handScene();

            if (!this.hands().valid(scene) || !area.isInside(context))
            {
                return false;
            }

            this.ensureStencilFramebuffer();
            this.hands().drawPicking(scene, this.handCamera(), context, area, this.stencil, this.stencilMap, this.handTargets);
            return true;
        }

        if (this.host.panel().isFlying() || this.worldRenderContext == null)
        {
            this.stencil.clearPicking();
            this.hoveredEntity = null;
            this.gizmo.stop();
            return false;
        }

        if (this.pickRequest != null && Window.isKeyPressed(InputCodes.KEY_ESCAPE))
        {
            this.pickRequest = null;
        }

        boolean altPressed = Window.isAltPressed() || this.pickRequest != null;

        if (!altPressed)
        {
            this.altPickingColors.clear();
        }

        GlState._depthFunc(DepthConvention.CLOSER);

        this.renderPickingPass(context, area, altPressed);
        GlState._depthFunc(CompareOp.ALWAYS_PASS);

        return true;
    }

    /** Refresh click targets without drawing overlays into the currently bound viewport. */
    public void updatePicking(UIContext context, Area area)
    {
        if (this.updatePickingStencil(context, area) && this.canUseGizmo())
        {
            Gizmo.INSTANCE.updateSpherePlacement();
            this.gizmo.updateSphereHover(context);
        }
    }

    private void renderPickingPreviewBody(UIContext context, Area area)
    {
        /* Also with the gizmo hidden, as the keys move things too */
        this.gizmo.placeMessage(context);

        if (!this.updatePickingStencil(context, area))
        {
            return;
        }

        /* A widget that waits for a replay picks as Alt does: the stencil holds replays, not bones */
        boolean altPressed = Window.isAltPressed() || this.pickRequest != null;

        if (!this.host.panel().isFlying() && UIBaseMenu.shouldRenderAxes())
        {
            this.gizmo.renderGizmo(context);
            if (this.canUseGizmo())
            {
                this.gizmo.update(context);
                this.gizmo.renderSphereHighlight(context);
            }
            else
            {
                this.gizmo.stop();
                this.clearReplayTransform();
                Gizmo.INSTANCE.setSphereHovered(false);
            }

            this.gizmo.renderReadout(context);
        }

        this.hoveredEntity = null;

        if (!this.stencil.hasPicked())
        {
            return;
        }

        int index = this.stencil.getIndex();
        Pair<Form, String> pair = this.stencil.getPicked();
        int highlightColor = BBSSettings.modelPickingColor.get();

        if (this.hands().active())
        {
            this.stencil.renderPreview(context, area, index, highlightColor);
            PovHandEditScene.Target picked = this.handTargets.get(index);
            if (picked != null && !Gizmo.INSTANCE.isMoving())
            {
                context.batcher.textCard(picked.label(), context.mouseX + 12, context.mouseY + 8);
            }
            return;
        }

        if (altPressed)
        {
            IEntity entity = this.host.entities().get(index - StencilMap.OBJECT_OFFSET);

            highlightColor = BBSSettings.modelAltPickingColor.get();

            if (entity != null && BBSSettings.modelAltPickingMultipleColors.get())
            {
                int rgb = this.altPickingColor(entity, index - StencilMap.OBJECT_OFFSET);

                highlightColor = (highlightColor & 0xff000000) | (rgb & Colors.RGB);
            }
        }

        if (!altPressed && pair != null && !MarkedBonePicking.allows(pair.a, pair.b))
        {
            return;
        }

        this.stencil.renderPreview(context, area, index, highlightColor);

        if (altPressed)
        {
            int stencilIndex = this.stencil.getIndex() - StencilMap.OBJECT_OFFSET;

            this.hoveredEntity = this.host.entities().get(stencilIndex);

            if (this.hoveredEntity != null)
            {
                String label = this.host.panel().getData().replays.getList().get(stencilIndex).getName();

                context.batcher.textCard(label, context.mouseX + 12, context.mouseY + 8);
            }
        }
        else if (pair != null && pair.a != null && !Gizmo.INSTANCE.isMoving())
        {
            String label = pair.a.getFormIdOrName();

            if (!pair.b.isEmpty())
            {
                label += " - " + PoseBoneHierarchy.shortName(pair.a, pair.b);
            }

            context.batcher.textCard(label, context.mouseX + 12, context.mouseY + 8);
        }
    }

    /** The colour of an actor under Alt: the one of the favourite colours its replay falls on, or a random one kept until Alt is released. */
    private int altPickingColor(IEntity entity, int replayIndex)
    {
        List<Color> palette = BBSSettings.favoriteColors.getCurrentColors();

        if (palette != null && !palette.isEmpty())
        {
            return palette.get(Math.floorMod(replayIndex, palette.size())).getRGBColor();
        }

        return this.altPickingColors.computeIfAbsent(entity, key ->
            Colors.HSVtoRGB(ThreadLocalRandom.current().nextFloat(), 0.75F, 1F).getARGBColor());
    }

    public void updateActorPicking(UIContext context)
    {
        this.renderPickingPass(context, this.getGizmoArea(), true);
    }

    private void renderPickingPass(UIContext context, Area area, boolean actors)
    {
        PoseStack worldStack = LevelRenderContexts.poseStack(this.worldRenderContext);
        MatrixStackUtils.cacheMatrices();
        worldStack.pushPose();

        try
        {
            BBSRendering.setProjectionMatrix(this.getGizmoProjection(), ProjectionType.PERSPECTIVE);
            Matrix4f view = this.host.panel().lastView;
            InverseView.set(new Matrix3f(view).invert());
            Gizmo.INSTANCE.setViewportHeight(area.h);
            worldStack.setIdentity();
            MatrixStackUtils.multiply(worldStack, view);
            this.renderStencil(this.worldRenderContext, context, actors);
        }
        finally
        {
            worldStack.popPose();
            MatrixStackUtils.restoreMatrices();
        }
    }

    private void renderStencil(AbstractLevelRenderContext renderContext, UIContext context, boolean altPressed)
    {
        Area viewport = this.getGizmoArea();

        if (!viewport.isInside(context) || this.host.actorControl().isControlling())
        {
            this.stencil.clearPicking();

            return;
        }

        IEntity entity = this.host.currentEntity();

        boolean actor = entity != null && this.host.getPovMode() != UIFilmController.CAMERA_MODE_FIRST_PERSON;
        boolean camera = !altPressed && UIBaseMenu.shouldRenderAxes() && this.rig().hasGizmo(this.isMainView());

        if (!actor && !altPressed && !camera)
        {
            this.stencil.clearPicking();
            return;
        }

        try (RenderPassState state = new RenderPassState())
        {
            /* UI clipping uses window coordinates, not the picking texture's coordinates. */
            RenderTypeDrawScissor.disable();
            this.ensureStencilFramebuffer();

            boolean isPlaying = this.host.isPlaying();
            Texture mainTexture = this.stencil.getFramebuffer().getMainTexture();
            IntObjectMap<IEntity> entities = this.host.entities();

            this.stencilMap.setup();
            this.stencilMap.setIncrement(!altPressed);
            this.stencil.apply();

            if (altPressed)
            {
                for (Map.Entry<Integer, IEntity> entry : entities.entrySet())
                {
                    this.stencilMap.objectIndex = entry.getKey() + StencilMap.OBJECT_OFFSET;

                    Replay replay = CollectionUtils.getSafe(this.host.panel().getData().replays.getList(), entry.getKey());

                    BaseFilmController.renderEntity(FilmControllerContext.instance
                        .setup(entities, entry.getValue(), replay, renderContext)
                        .animationTick(replay.getTick(this.host.panel().getCursor()))
                        .transition(isPlaying ? Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false) : 0)
                        .stencil(this.stencilMap)
                        .relative(replay.isCameraRelative()));
                }
            }
            else if (actor)
            {
                Replay replay = this.host.panel().replayEditor.getReplay();
                Pair<String, TransformSpace> bone = this.host.getBone();

                BaseFilmController.renderEntity(FilmControllerContext.instance
                    .setup(entities, entity, replay, renderContext)
                    .animationTick(replay.getTick(this.host.panel().getCursor()))
                    .transition(isPlaying ? Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false) : 0)
                    .stencil(this.stencilMap)
                    .relative(replay.isCameraRelative())
                    .replayGizmo(this.host.panel().getController().isReplayGizmoActive())
                    .bone(bone == null || !UIBaseMenu.shouldRenderAxes() ? null : bone.a, bone != null && bone.b.placesOnOwnFrame())
                    .space(bone == null ? TransformSpace.LOCAL : bone.b)
                    .view(this.host.panel().lastView));
            }

            if (camera)
            {
                this.rig().renderGizmo(renderContext, this.stencilMap);
            }

            int x = (int) ((context.mouseX - viewport.x) / (float) viewport.w * mainTexture.width);
            int y = mainTexture.height - 1 - (int) ((context.mouseY - viewport.y) / (float) viewport.h * mainTexture.height);

            int radius = altPressed ? 0 : Math.round(BBSSettings.gizmoHoverTolerance.get() * mainTexture.width / (float) viewport.w);

            this.stencil.pick(x, y, radius, Gizmo.STENCIL_MAX);
            this.stencil.unbind(this.stencilMap);
        }
    }

    protected void ensureStencilFramebuffer()
    {
        this.stencil.setup(Link.bbs("stencil_film"));

        Texture mainTexture = this.stencil.getFramebuffer().getMainTexture();
        int w = BBSRendering.getVideoWidth();
        int h = BBSRendering.getVideoHeight();

        if (mainTexture.width != w || mainTexture.height != h)
        {
            this.stencil.resize(w, h);
        }
    }
}
