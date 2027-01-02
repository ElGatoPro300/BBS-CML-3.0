package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.controller.CameraController;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.items.GunZoom;
import mchorse.bbs_mod.utils.iris.ShaderCurves;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3d;

import com.mojang.blaze3d.platform.Window;

@Mixin(Camera.class)
public abstract class CameraMixin
{
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Shadow protected abstract void setPosition(double x, double y, double z);

    /* Camera extraction precedes renderLevel, where the virtual window becomes active.
     * Both the draw projection and culling frustum must use the preview aspect already. */
    @WrapOperation(method = {"update", "createProjectionMatrixForCulling"}, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;getWidth()I"))
    private int bbs$projectionWidth(Window window, Operation<Integer> original)
    {
        return BBSRendering.isCustomSize() ? BBSRendering.getVideoWidth() : original.call(window);
    }

    @WrapOperation(method = {"update", "createProjectionMatrixForCulling"}, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;getHeight()I"))
    private int bbs$projectionHeight(Window window, Operation<Integer> original)
    {
        return BBSRendering.isCustomSize() ? BBSRendering.getVideoHeight() : original.call(window);
    }

    @Inject(method = "alignWithEntity", at = @At("RETURN"))
    public void onUpdate(float tickDelta, CallbackInfo ci)
    {
        ShaderCurves.endFrame();

        CameraController controller = BBSModClient.getCameraController();

        controller.setup(controller.camera, tickDelta);

        if (controller.getCurrent() != null)
        {
            Vector3d position = controller.getPosition();
            float yaw = controller.getYaw();
            float pitch = controller.getPitch();

            this.setPosition(position.x, position.y, position.z);
            this.setRotation(yaw, pitch);
        }
    }

    @Inject(method = {"calculateFov", "calculateHudFov"}, at = @At("RETURN"), cancellable = true)
    private void bbs$overrideFov(float tickDelta, CallbackInfoReturnable<Float> info)
    {
        GunZoom gunZoom = BBSModClient.getGunZoom();

        if (gunZoom != null)
        {
            info.setReturnValue(gunZoom.getFOV(info.getReturnValue()));

            return;
        }

        CameraController controller = BBSModClient.getCameraController();

        if (controller.getCurrent() != null && !BBSRendering.isIrisShadowPass())
        {
            info.setReturnValue((float) controller.getFOV());
        }
    }

    @Inject(method = "prepareCullFrustum", at = @At("HEAD"))
    private void bbs$captureViewMatrix(Matrix4fc positionMatrix, Matrix4f projectionMatrix, Vec3 pos, CallbackInfo info)
    {
        BBSRendering.camera.set(positionMatrix);
    }
}
