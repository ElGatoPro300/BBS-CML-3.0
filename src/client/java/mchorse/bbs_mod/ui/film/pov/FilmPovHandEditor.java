package mchorse.bbs_mod.ui.film.pov;

import static mchorse.bbs_mod.ui.film.pov.PovHandEditScene.Target;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.clips.misc.PovCameraClip;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.Films;
import mchorse.bbs_mod.film.pov.PovArmRenderer;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.pov.PovVanillaArmMesh;
import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.controller.FilmEditorController;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor.ReplayCategory;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditorUtils;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.Map;
import java.util.function.Function;

/** Connects the rendered first-person arms to Film's existing keyframe inspector and gizmo. */
public final class FilmPovHandEditor
{
    private final UIFilmPanel panel;
    private final Form vanillaToken = new ModelForm();
    private PovHandEditScene primary;
    private PovHandEditScene previous;
    private int previousMode = -1;
    private Target selected;

    public FilmPovHandEditor(UIFilmPanel panel)
    {
        this.panel = panel;
    }

    public static FilmPovHandEditor capturing(PovPlaybackFrame frame)
    {
        if (SecondarySceneRenderer.get().isRendering() || BBSRendering.isRenderingOffscreen()
            || !(Films.getActiveEditor() instanceof FilmEditorController active))
        {
            return null;
        }
        FilmPovHandEditor editor = active.controller.handEditor;
        return editor.canEdit() && frame.replay() == editor.panel.replayEditor.getReplay() ? editor : null;
    }

    public boolean active()
    {
        return this.panel.replayEditor != null && this.panel.replayEditor.getCategory().isPov();
    }

    public boolean canEdit()
    {
        return this.active() && !this.panel.isFlying() && !this.panel.recorder.isRecording()
            && !this.panel.getController().isControlling() && !this.panel.isRunning()
            && !BBSModClient.getVideoRecorder().isRecording();
    }

    public void changeScope(boolean pov)
    {
        if (Gizmo.INSTANCE.getTrackedGesture() != null)
        {
            Gizmo.INSTANCE.getTrackedGesture().reject();
        }
        Gizmo.INSTANCE.forgetPlacement();
        this.primary = null;
        this.previous = null;
        this.selected = null;
        if (pov)
        {
            this.updateCamera();
        }
        else
        {
            this.restoreCamera();
        }
    }

    private void restoreCamera()
    {
        if (this.previousMode >= 0 && this.panel.getController().getPovMode() == UIFilmController.CAMERA_MODE_FIRST_PERSON)
        {
            this.panel.getController().setPov(this.previousMode);
        }
        this.previousMode = -1;
    }

    public void playbackChanged(boolean playing)
    {
        if (playing)
        {
            this.restoreCamera();
        }
        else
        {
            this.updateCamera();
        }
    }

    public void updateCamera()
    {
        Film film = this.panel.getData();
        Replay replay = this.panel.replayEditor.getReplay();
        if (!this.active() || film == null || replay == null || this.panel.isRunning()
            || this.panel.recorder.isRecording() || this.panel.getController().isControlling())
        {
            return;
        }
        int mode = this.panel.getController().getPovMode();
        int original = mode == UIFilmController.CAMERA_MODE_FIRST_PERSON ? this.previousMode : mode;
        PovCameraClip clip = original == UIFilmController.CAMERA_MODE_CAMERA ? PovCameraClip.active(film.camera, this.panel.getCursor()) : null;
        boolean matches = clip != null && clip.perspective.get() == 0 && clip.hands.get()
            && clip.selector.get() == film.replays.getList().indexOf(replay);
        if (matches)
        {
            this.restoreCamera();
        }
        else if (mode != UIFilmController.CAMERA_MODE_FIRST_PERSON)
        {
            this.previousMode = mode;
            this.panel.getController().setPov(UIFilmController.CAMERA_MODE_FIRST_PERSON);
        }
    }

    public void beginFrame()
    {
        this.previous = this.primary;
        this.primary = null;
    }

    public Matrix4f captureBase(MatrixStack matrices)
    {
        return new Matrix4f(RenderSystem.getModelViewMatrix()).mul(matrices.peek().getPositionMatrix());
    }

    public void captureArm(PovPlaybackFrame frame, boolean right, Matrix4f base, int light, PovVanillaArmMesh vanilla, Form morph)
    {
        if (this.primary == null)
        {
            Camera camera = new Camera();
            this.panel.copyViewportCamera(camera);
            Vec3d position = MinecraftClient.getInstance().gameRenderer.getCamera().getCameraPos();
            camera.position.set(position.x, position.y, position.z);
            camera.projection.set(BBSRendering.getProjectionMatrix());
            this.primary = new PovHandEditScene(frame, this.panel.getCursor(), camera);
        }
        this.primary.capture(right, base, light, vanilla, morph);
    }

    public PovHandEditScene primaryScene()
    {
        return this.valid(this.primary) ? this.primary : null;
    }

    public PovHandEditScene secondaryScene()
    {
        return this.valid(this.previous) ? this.previous : null;
    }

    public boolean valid(PovHandEditScene scene)
    {
        return scene != null && this.canEdit() && scene.frame().film() == this.panel.getData()
            && scene.frame().replay() == this.panel.replayEditor.getReplay() && scene.cursor() == this.panel.getCursor();
    }

    public Matrix4f projection(PovHandEditScene scene, Camera camera)
    {
        return camera == null ? scene.projection() : camera.projection;
    }

    public void drawSecondary(PovHandEditScene scene, Camera camera)
    {
        if (this.valid(scene))
        {
            try (RenderPassState state = new RenderPassState())
            {
                BBSRendering.renderOffscreen(() -> scene.draw(camera, null, null, this.vanillaToken));
            }
        }
    }

    public void drawPicking(PovHandEditScene scene, Camera camera, UIContext context, Area area,
        StencilFormFramebuffer stencil, StencilMap map, Map<Integer, Target> targets)
    {
        context.batcher.flush();
        MatrixStackUtils.cacheMatrices();
        try (RenderPassState state = new RenderPassState())
        {
            BBSRendering.setProjectionMatrix(this.projection(scene, camera), ProjectionType.PERSPECTIVE);
            GlStateManager._disableScissorTest();
            GlStateManager._enableDepthTest();
            GlStateManager._depthFunc(GL11.GL_LEQUAL);
            GlStateManager._depthMask(true);
            map.setup();
            map.setIncrement(true);
            stencil.apply();
            BBSRendering.renderOffscreen(() -> scene.draw(camera, map, targets, this.vanillaToken));
            this.drawGizmo(scene, camera, area);

            int width = stencil.getFramebuffer().getMainTexture().width;
            int height = stencil.getFramebuffer().getMainTexture().height;
            int x = (int) ((context.mouseX - area.x) / (float) area.w * width);
            int y = height - 1 - (int) ((context.mouseY - area.y) / (float) area.h * height);
            int radius = Math.round(BBSSettings.gizmoHoverTolerance.get() * width / (float) area.w);
            stencil.pick(x, y, radius, Gizmo.STENCIL_MAX);
            stencil.unbind(map);
        }
        finally
        {
            MatrixStackUtils.restoreMatrices();
        }
    }

    private void drawGizmo(PovHandEditScene scene, Camera camera, Area area)
    {
        Target target = this.currentTarget(scene, camera);
        if (target == null || !UIBaseMenu.shouldRenderAxes())
        {
            return;
        }
        TransformSpace space = this.panel.replayEditor.keyframeEditor.getBoneSpace();
        Matrix4f placement = scene.placement(camera, target, space.placesOnOwnFrame());
        if (placement != null)
        {
            MatrixStack matrices = new MatrixStack();
            MatrixStackUtils.multiply(matrices, MatrixStackUtils.stripScale(placement));
            Camera view = this.editCamera(scene, camera);
            Gizmo.INSTANCE.reorientForSpace(matrices, space, view.view, new Matrix3f());
            Gizmo.INSTANCE.setViewportHeight(area.h);
            Gizmo.INSTANCE.renderStencil(matrices);
        }
    }

    public boolean select(PovHandEditScene scene, Target target)
    {
        if (!this.valid(scene) || target == null)
        {
            return false;
        }
        KeyframeChannel<?> channel = target.channel(scene.frame(), true);
        if (channel == null)
        {
            return false;
        }
        UIKeyframeSheet sheet = this.sheet(channel);
        if (sheet == null)
        {
            ReplayCategory category = this.panel.replayEditor.getCategory();
            if (category == ReplayCategory.POV || category == ReplayCategory.POV_HAND || category == ReplayCategory.POV_BODY_PARTS)
            {
                this.panel.replayEditor.updateChannelsList();
            }
            else
            {
                this.panel.replayEditor.setCategory(ReplayCategory.POV);
            }
            sheet = this.sheet(channel);
            if (sheet == null && category != ReplayCategory.POV)
            {
                this.panel.replayEditor.setCategory(ReplayCategory.POV);
                sheet = this.sheet(channel);
            }
        }
        if (sheet == null)
        {
            return false;
        }

        this.selected = target;
        UIKeyframeEditor editor = this.panel.replayEditor.keyframeEditor;
        int cursor = this.panel.getCursor();
        int tick = scene.frame().replay().getTick(cursor);
        Keyframe<?> key = channel.getKeyframes().stream().filter(frame -> frame.getTick() == tick).findFirst().orElse(null);
        editor.view.getGraph().clearSelection();
        if (key == null)
        {
            key = editor.view.posePending.prepare(sheet, cursor, tick, this.panel::getCursor, false);
        }
        else
        {
            sheet.selection.add(key);
        }
        editor.view.pickKeyframe(key);
        return true;
    }

    public void clearSelection()
    {
        this.selected = null;
        UIKeyframeEditor editor = this.panel.replayEditor.keyframeEditor;
        if (editor != null)
        {
            editor.view.getGraph().clearSelection();
            editor.view.pickKeyframe(null);
        }
    }

    private UIKeyframeSheet sheet(KeyframeChannel<?> channel)
    {
        UIKeyframeEditor editor = this.panel.replayEditor.keyframeEditor;
        return editor == null ? null : editor.view.getGraph().getSheets().stream()
            .filter(sheet -> sheet.channel == channel).findFirst().orElse(null);
    }

    public Target currentTarget(PovHandEditScene scene, Camera camera)
    {
        UIKeyframeEditor editor = this.panel.replayEditor.keyframeEditor;
        if (!this.valid(scene) || editor == null || editor.editor == null)
        {
            return null;
        }
        UIKeyframeSheet sheet = editor.getSheet(editor.editor.getKeyframe());
        if (sheet == null)
        {
            return null;
        }
        KeyframeChannel<?> channel = sheet.channel;
        if (this.selected != null && this.selected.channel(scene.frame(), false) == channel)
        {
            return this.selected;
        }
        Replay replay = scene.frame().replay();
        if (channel == replay.pov.hand.rightPose || channel == replay.pov.hand.leftPose)
        {
            return Target.arm(channel == replay.pov.hand.rightPose);
        }
        PerLimbService.PoseBonePath bone = channel.getParent() == replay.pov.hand.poseTracks
            ? PerLimbService.parsePoseBonePath(channel.getId()) : null;
        if (bone != null)
        {
            return this.visibleTarget(scene, camera, bone.formPath(), bone.bone());
        }
        if (channel.getParent() == replay.pov.hand.bodyPartTracks && channel.getId().endsWith("/transform"))
        {
            return this.visibleTarget(scene, camera, channel.getId().substring(0, channel.getId().lastIndexOf('/')), "");
        }
        return null;
    }

    private Target visibleTarget(PovHandEditScene scene, Camera camera, String path, String bone)
    {
        Target right = new Target(true, path, bone);
        return scene.placement(camera, right, true) != null ? right : new Target(false, path, bone);
    }

    private Camera editCamera(PovHandEditScene scene, Camera camera)
    {
        if (camera != null)
        {
            return camera;
        }
        Camera view = new Camera();
        scene.copySourceCamera(view);
        /* Iris compresses hand clip depth, which can unproject the far sample behind the eye.
         * Keep the hand's field of view, but use scene depth for the interaction ray. */
        Matrix4f depth = this.panel.lastProjection;
        view.projection.m02(depth.m02()).m12(depth.m12()).m22(depth.m22()).m32(depth.m32());
        return view;
    }

    public boolean startGizmo(PovHandEditScene scene, Camera camera, Area area, UIContext context, int handle)
    {
        Target target = this.currentTarget(scene, camera);
        UIPropTransform control = UIReplaysEditorUtils.getEditableTransform(this.panel.replayEditor.keyframeEditor);
        if (target == null || control == null || control.getTransform() == null)
        {
            return false;
        }
        Camera view = this.editCamera(scene, camera);
        GizmoDrag drag = GizmoDrag.fromRenderedGizmo(view, area);
        Matrix4f inverseView = new Matrix4f(view.view).invert();
        Function<Boolean, Matrix4f> sample = local -> new Matrix4f(inverseView)
            .mul(scene.placement(camera, target, local, control.getTransform()));
        if (drag == null || scene.placement(camera, target, false) == null)
        {
            return false;
        }
        drag.setFrameAxes(sample.apply(true), sample.apply(false));
        drag.setJacobian(GizmoDrag.computeTranslateJacobian(control.getTransform(),
            () -> sample.apply(control.getSpace().placesOnOwnFrame()).getTranslation(new Vector3f())));
        drag.setRotateAxes(GizmoDrag.computeRotateAxes(control.getTransform(),
            () -> MatrixStackUtils.stripScale(sample.apply(true))));
        drag.setAdditiveRotationBase(PovArmRenderer.additiveRotation(scene.frame(), target.channel(scene.frame(), false), control.getTransform()));
        return Gizmo.INSTANCE.start(handle, context.mouseX, context.mouseY, control, drag);
    }
}
