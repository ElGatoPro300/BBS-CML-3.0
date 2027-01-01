package mchorse.bbs_mod.ui.model_blocks;

import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.platform.Cameras;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Constructs the GizmoDrag context for transforming ModelBlockEntities in world space.
 */
public class ModelBlockGizmoDrag
{
    private final UIModelBlockPanel panel;

    public ModelBlockGizmoDrag(UIModelBlockPanel panel)
    {
        this.panel = panel;
    }

    public GizmoDrag build(UIPropTransform uiTransform)
    {
        ModelBlockEntity modelBlock = this.panel.getModelBlock();

        if (uiTransform == null || uiTransform.getTransform() == null || modelBlock == null)
        {
            return null;
        }

        Transform transform = uiTransform.getTransform();
        Minecraft mc = Minecraft.getInstance();
        net.minecraft.client.Camera mcCamera = mc.gameRenderer.getMainCamera();
        Vec3 camPos = Cameras.position(mcCamera);

        Camera camera = new Camera();

        camera.position.set(camPos.x, camPos.y, camPos.z);
        camera.view.set(this.panel.getLastView());
        camera.projection.set(this.panel.getLastProjection());

        Area viewport = this.panel.getGizmoArea();
        GizmoDrag drag = GizmoDrag.fromRenderedGizmo(camera, viewport);

        if (drag == null)
        {
            return null;
        }

        BlockPos pos = modelBlock.getBlockPos();
        Matrix4f parentMatrix = new Matrix4f().translate(pos.getX() + 0.5F, pos.getY(), pos.getZ() + 0.5F);

        drag.setJacobian(GizmoDrag.computeTranslateJacobian(transform, () ->
        {
            Matrix4f m = new Matrix4f(parentMatrix).mul(transform.createMatrix());

            return m.getTranslation(new Vector3f());
        }));

        drag.setRotateAxes(GizmoDrag.computeRotateAxes(transform, () ->
        {
            Matrix4f m = new Matrix4f(parentMatrix).mul(transform.createMatrix());

            return MatrixStackUtils.stripScale(m);
        }));

        drag.setFrameAxes(
            new Matrix4f(parentMatrix).mul(transform.createMatrix()),
            parentMatrix
        );

        return drag;
    }
}
