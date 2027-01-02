package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.BBSRendering;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SkyRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import org.objectweb.asm.Opcodes;

/**
 * The sunrise and celestial bodies share the film's world-space yaw.
 *
 * <p>Since 26.2 the sky renderer also keeps the main render target it was created with. Film
 * previews swap the main target for a custom-size framebuffer, so the sky must follow the
 * current one or it is drawn to the window while the preview only shows the clear color.</p>
 */
@Mixin(SkyRenderer.class)
public class SkyRenderingMixin
{
    /** With the chroma sky a shader pack draws its sky alone. */
    @Inject(method = {"renderSunriseAndSunset", "renderSunMoonAndStars"}, at = @At("HEAD"), cancellable = true)
    private void bbs$hideBodies(CallbackInfo info)
    {
        if (BBSRendering.isChromaSkyEnabled())
        {
            info.cancel();
        }
    }

    @WrapOperation(method = {"renderSunriseAndSunset", "renderSunMoonAndStars"},
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0))
    private void bbs$rotateSky(PoseStack matrices, Operation<Void> original)
    {
        original.call(matrices);
        matrices.mulPose(Axis.YP.rotationDegrees(BBSRendering.getSunPathRotationDegrees()));
    }

    @ModifyExpressionValue(method = "*", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/SkyRenderer;renderTarget:Lcom/mojang/blaze3d/pipeline/RenderTarget;", opcode = Opcodes.GETFIELD))
    private RenderTarget bbs$currentMainTarget(RenderTarget original)
    {
        RenderTarget current = Minecraft.getInstance().getMainRenderTarget();

        return current == null ? original : current;
    }
}
