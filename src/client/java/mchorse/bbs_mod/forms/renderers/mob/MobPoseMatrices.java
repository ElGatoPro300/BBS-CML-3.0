package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.model.ModelPart;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Applies a driver's deformation to accessories rendered outside its baked subtree. */
public final class MobPoseMatrices
{
    public static Matrix4f difference(ModelPart part, Transform original, PoseTransform pose)
    {
        Vector3f pivot = pose.pivot;
        Matrix4f posed = new Matrix4f()
            .translation((part.originX + pivot.x) / 16F, (part.originY + pivot.y) / 16F, (part.originZ + pivot.z) / 16F)
            .rotateZYX(part.roll, part.yaw, part.pitch)
            .scale(part.xScale, part.yScale, part.zScale)
            .translate(-pivot.x / 16F, -pivot.y / 16F, -pivot.z / 16F);
        Matrix4f nativePose = new Matrix4f()
            .translation(original.translate.x / 16F, original.translate.y / 16F, original.translate.z / 16F)
            .rotateZYX(original.rotate.z, original.rotate.y, original.rotate.x)
            .scale(original.scale.x, original.scale.y, original.scale.z);

        return posed.mul(nativePose.invert());
    }
}
