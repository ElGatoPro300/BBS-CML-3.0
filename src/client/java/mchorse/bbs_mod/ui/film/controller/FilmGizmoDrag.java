package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.CameraOrientation;
import mchorse.bbs_mod.camera.data.Angle;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.FilmControllerContext;
import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.IPosedForm;
import mchorse.bbs_mod.forms.renderers.mob.MobBoneFrame;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.settings.values.core.ValuePose;
import mchorse.bbs_mod.ui.film.views.SceneInteractionScope;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;

import net.minecraft.client.MinecraftClient;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Samples film keyframes through the same entity and form matrices used for rendering. */
final class FilmGizmoDrag
{
    private final FilmPickingController.Host host;
    private final net.minecraft.client.render.Camera sceneCamera;
    private final Replay replay;
    private final IEntity entity;
    private final Form form;
    private final Pair<String, TransformSpace> bone;
    private final float transition;
    private final float tick;
    /** Whether the pose alone is being measured, without the IK. */
    private boolean posed;

    public FilmGizmoDrag(FilmPickingController.Host host, WorldRenderContext renderContext)
    {
        this.host = host;
        this.sceneCamera = FilmControllerContext.cameraFor(renderContext);
        this.replay = host.panel().replayEditor.getReplay();
        this.entity = host.currentEntity();
        this.form = this.entity == null ? null : this.entity.getForm();
        this.bone = host.getBone();
        this.transition = host.isPlaying() ? MinecraftClient.getInstance().getRenderTickCounter().getTickProgress(false) : 0F;
        this.tick = this.replay == null ? 0F : this.replay.getTick(host.panel().getCursor()) + this.transition;
    }

    public GizmoDrag build(UIPropTransform transform)
    {
        if (transform == null || transform.getTransform() == null || this.replay == null || this.form == null || this.bone == null)
        {
            return null;
        }

        GizmoDrag drag = this.createViewportDrag();

        if (drag == null)
        {
            return null;
        }

        try
        {
            MatrixCacheEntry entry = this.sampleEntry();

            if (entry.matrix() == null || entry.origin() == null)
            {
                return null;
            }

            this.posed = true;
            drag.setJacobian(GizmoDrag.computeTranslateJacobian(transform.getTransform(),
                () -> this.sampleMatrix(this.bone.b.placesOnOwnFrame()).getTranslation(new Vector3f())));
            drag.setRotateAxes(GizmoDrag.computeRotateAxes(transform.getTransform(),
                () -> MatrixStackUtils.stripScale(this.sampleMatrix(true))));

            Matrix4f posed = this.sampleMatrix(false);

            this.posed = false;
            drag.turnToDrawn(this.sampleMatrix(false), posed);
            drag.setFrameAxes(this.sampleMatrix(true), this.sampleMatrix(false));
            drag.setAdditiveRotationBase(this.poseRotationBase(transform.getTransform()));


            return drag;
        }
        finally
        {
            this.posed = false;

            /* Sampling temporarily changes the edited keyframe, so restore the rendered runtime pose too. */
            this.replay.properties.applyProperties(this.form, this.tick);
            FormUtilsClient.collectMatrices(this.form, this.entity, this.transition);
        }
    }

    public GizmoDrag buildReplay(ReplayGizmoTransform transform)
    {
        if (this.entity == null || this.replay == null || this.form == null)
        {
            return null;
        }

        GizmoDrag drag = this.createViewportDrag();

        if (drag == null)
        {
            return null;
        }

        double x = this.entity.getX();
        double y = this.entity.getY();
        double z = this.entity.getZ();
        double px = this.entity.getPrevX();
        double py = this.entity.getPrevY();
        double pz = this.entity.getPrevZ();
        Transform value = transform.getTransform();

        try
        {
            drag.setJacobian(GizmoDrag.computeTranslateJacobian(value, () ->
            {
                double nx = x + value.translate.x;
                double ny = y + value.translate.y;
                double nz = z + value.translate.z;

                this.entity.setPosition(nx, ny, nz);
                this.entity.setPrevX(nx);
                this.entity.setPrevY(ny);
                this.entity.setPrevZ(nz);

                return this.entityMatrix().getTranslation(new Vector3f());
            }));
            Matrix3f axes = new Matrix3f();

            if (this.replay.isCameraRelative())
            {
                axes.rotate(this.sceneCamera.getRotation());
            }

            drag.setRotateAxes(axes);
            drag.setFrameAxes(new Matrix4f(axes), new Matrix4f(axes));

            return drag;
        }
        finally
        {
            this.entity.setPosition(x, y, z);
            this.entity.setPrevX(px);
            this.entity.setPrevY(py);
            this.entity.setPrevZ(pz);
        }
    }

    /** The transform of the camera is in the axes of the world, only the handles follow the camera. */
    public GizmoDrag buildCamera(Angle angle)
    {
        GizmoDrag drag = this.createViewportDrag();

        if (drag != null)
        {
            drag.setJacobian(new Matrix3f());
            drag.setRotateAxes(new Matrix3f());
            drag.setFrameAxes(new Matrix4f().rotation(CameraOrientation.rotation(angle)), new Matrix4f());
        }

        return drag;
    }

    private GizmoDrag createViewportDrag()
    {
        SceneInteractionScope scope = SecondarySceneRenderer.get().getInteraction();

        if (scope != null && scope.camera != null && scope.area != null)
        {
            return GizmoDrag.fromRenderedGizmo(scope.camera, scope.area);
        }

        Camera camera = new Camera();

        this.host.panel().copyViewportCamera(camera);

        return GizmoDrag.fromRenderedGizmo(camera, this.host.panel().preview.getViewport());
    }

    private MatrixCacheEntry sampleEntry()
    {
        this.replay.properties.applyProperties(this.form, this.tick);
        this.host.panel().replayEditor.keyframeEditor.view.posePending.applyPreview(this.replay.properties, this.form);

        MatrixCache matrices = this.posed
            ? FormUtilsClient.collectPosedMatrices(this.form, this.entity, this.transition)
            : FormUtilsClient.collectMatrices(this.form, this.entity, this.transition);

        return matrices.get(this.bone.a);
    }

    private Matrix4f sampleMatrix(boolean local)
    {
        MatrixCacheEntry entry = this.sampleEntry();

        return this.entityMatrix().mul(MobBoneFrame.gizmo(this.form, this.bone.a, local ? entry.matrix() : entry.origin()));
    }

    private Vector3f poseRotationBase(Transform transform)
    {
        if (!(transform instanceof PoseTransform) || transform.rotationMode != Transform.RotationMode.EULER)
        {
            return null;
        }

        int separator = this.bone.a.lastIndexOf('/');
        String path = separator < 0 ? "" : this.bone.a.substring(0, separator);
        String name = this.bone.a.substring(separator + 1);
        Form target = FormUtils.getForm(this.form, path);

        if (!(target instanceof IPosedForm posed))
        {
            return null;
        }

        ValuePose editedPose = posed.getPose();
        UIKeyframeEditor editor = this.host.panel().replayEditor.keyframeEditor;
        UIKeyframeSheet sheet = editor.editor == null ? editor.view.getGraph().getLastSheet() : editor.getSheet(editor.editor.getKeyframe());
        if (sheet != null)
        {
            PerLimbService.PoseBonePath channel = PerLimbService.parsePoseBonePath(sheet.id);
            String layer = channel == null ? StringUtils.fileName(sheet.id) : channel.pose();
            if (target.get(layer) instanceof ValuePose selectedPose)
            {
                editedPose = selectedPose;
            }
        }
        Vector3f base = FormUtils.additivePoseRotationBase(editedPose, name);
        PoseTransform pose = editedPose.get().transforms.get(name);

        return base == null || pose == null ? null : base.add(pose.rotate).sub(transform.rotate);
    }

    private Matrix4f entityMatrix()
    {
        net.minecraft.client.render.Camera camera = this.sceneCamera;
        double x = camera.getCameraPos().x;
        double y = camera.getCameraPos().y;
        double z = camera.getCameraPos().z;

        if (this.replay.isCameraRelative())
        {
            x =this.replay.keyframes.x.interpolate(0F) + this.replay.relativeOffset.get().x;
            y = this.replay.keyframes.y.interpolate(0F) + this.replay.relativeOffset.get().y;
            z = this.replay.keyframes.z.interpolate(0F) + this.replay.relativeOffset.get().z;
        }

        Matrix4f matrix = BaseFilmController.getMatrixForRenderWithRotation(this.entity, x, y, z, this.transition);

        if (this.replay.isCameraRelative())
        {
            return new Matrix4f().rotate(camera.getRotation()).mul(matrix);
        }

        Matrix4f anchored = BaseFilmController.getTotalMatrix(this.host.entities(), this.form.getHold(), matrix, x, y, z, this.transition, 0).a;

        return anchored == null ? matrix : anchored;
    }
}
