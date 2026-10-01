package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.renderers.MobFormRenderer;
import mchorse.bbs_mod.forms.renderers.mob.MobPoseRenderContext;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin
{
    @Inject(method = "render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/entity/model/EntityModel;setAngles(Ljava/lang/Object;)V", ordinal = 0, shift = At.Shift.AFTER))
    public void onSetAngles(LivingEntityRenderState livingState, MatrixStack matrixStack, OrderedRenderCommandQueue renderCommandQueue, CameraRenderState cameraRenderState, CallbackInfo info)
    {
        Pose pose = MobPoseRenderContext.getPose();
        Pose poseOverlay = MobPoseRenderContext.getPoseOverlay();

        if (pose != null && poseOverlay != null)
        {
            pose = pose.copy();

            for (Map.Entry<String, PoseTransform> transformEntry : poseOverlay.transforms.entrySet())
            {
                PoseTransform poseTransform = pose.get(transformEntry.getKey());
                PoseTransform value = transformEntry.getValue();

                if (value.fix != 0)
                {
                    poseTransform.translate.lerp(value.translate, value.fix);
                    poseTransform.scale.lerp(value.scale, value.fix);
                    poseTransform.lerpRotation(value, value.fix);
                }
                else
                {
                    poseTransform.translate.add(value.translate);
                    poseTransform.scale.add(value.scale).sub(1, 1, 1);
                    poseTransform.addRotation(value);
                }
            }

            for (Map<String, ModelPart> parts : MobFormRenderer.getParts().values())
            {
                for (Map.Entry<String, ModelPart> entry : parts.entrySet())
                {
                    String key = entry.getKey();
                    ModelPart value = entry.getValue();
                    PoseTransform poseTransform = pose.transforms.get(key);

                    if (poseTransform != null)
                    {
                        Transform transform = new Transform();

                        transform.translate.x = value.originX;
                        transform.translate.y = value.originY;
                        transform.translate.z = value.originZ;
                        transform.rotate.x = value.pitch;
                        transform.rotate.y = value.yaw;
                        transform.rotate.z = value.roll;
                        transform.scale.x = value.xScale;
                        transform.scale.y = value.yScale;
                        transform.scale.z = value.zScale;

                        value.originX += poseTransform.translate.x;
                        value.originY += poseTransform.translate.y;
                        value.originZ += poseTransform.translate.z;
                        value.pitch += poseTransform.rotate.x;
                        value.yaw += poseTransform.rotate.y;
                        value.roll += poseTransform.rotate.z;
                        value.xScale += poseTransform.scale.x - 1F;
                        value.yScale += poseTransform.scale.y - 1F;
                        value.zScale += poseTransform.scale.z - 1F;

                        MobPoseRenderContext.getCache().put(value, transform);
                    }
                }
            }
        }
    }

    @Inject(method = "render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V", at = @At("TAIL"))
    public void onRenderEnd(LivingEntityRenderState livingState, MatrixStack matrixStack, OrderedRenderCommandQueue renderCommandQueue, CameraRenderState cameraRenderState, CallbackInfo info)
    {
        for (Map.Entry<ModelPart, Transform> entry : MobPoseRenderContext.getCache().entrySet())
        {
            Transform transform = entry.getValue();
            ModelPart value = entry.getKey();

            value.originX = transform.translate.x;
            value.originY = transform.translate.y;
            value.originZ = transform.translate.z;
            value.pitch = transform.rotate.x;
            value.yaw = transform.rotate.y;
            value.roll = transform.rotate.z;
            value.xScale = transform.scale.x;
            value.yScale = transform.scale.y;
            value.zScale = transform.scale.z;
        }

        MobPoseRenderContext.getCache().clear();
    }
}
