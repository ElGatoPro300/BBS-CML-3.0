package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.controller.CameraController;
import mchorse.bbs_mod.camera.controller.ICameraController;
import mchorse.bbs_mod.camera.controller.PlayCameraController;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.render.FormRenderCommands;
import mchorse.bbs_mod.effects.color.render.ModelGlowRenderer;
import mchorse.bbs_mod.film.FirstPersonHandBobbing;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.graphics.FormLighting;
import mchorse.bbs_mod.ui.framework.UIScreen;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.joml.Matrix4fc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

@Mixin(GameRenderer.class)
public class GameRendererMixin implements ModelGlowRenderer.Host, ModelOutlineRenderer.Host, FormLighting.Host, FormRenderCommands.Host
{
    @Unique
    private final FormRenderCommands bbs$formCommands = new FormRenderCommands();

    @Unique
    private final ModelGlowRenderer bbs$modelGlow = new ModelGlowRenderer();

    @Unique
    private final ModelOutlineRenderer bbs$modelOutlines = new ModelOutlineRenderer();

    @Unique
    private final FormLighting bbs$formLighting = new FormLighting();

    @Override
    public ModelGlowRenderer bbs$getModelGlow()
    {
        return this.bbs$modelGlow;
    }

    @Override
    public FormRenderCommands bbs$getFormCommands()
    {
        return this.bbs$formCommands;
    }
    @Override
    public FormLighting bbs$getFormLighting()
    {
        return this.bbs$formLighting;
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void bbs$endLightingFrame(CallbackInfo info)
    {
        this.bbs$formLighting.endFrame();
    }

    @Override
    public ModelOutlineRenderer bbs$getModelOutlines()
    {
        return this.bbs$modelOutlines;
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void bbs$closeOutlines(CallbackInfo info)
    {
        this.bbs$modelOutlines.close();
        this.bbs$modelGlow.close();
        this.bbs$formLighting.close();
        this.bbs$formCommands.close();
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/CommandEncoder;clearDepthTexture(Lcom/mojang/blaze3d/textures/GpuTexture;D)V"))
    private void bbs$composeOutlinesBeforeHand(CallbackInfo info)
    {
        BBSRendering.onWorldGeometryComplete();
    }
    /**
     * This injection cancels bobbing when camera controller takes over
     */
    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    public void onBob(CameraRenderState cameraState, PoseStack matrices, CallbackInfo ci)
    {
        if (BBSModClient.getCameraController().getCurrent() != null
            || FirstPersonHandBobbing.find(Minecraft.getInstance().player, 0F) != null)
        {
            ci.cancel();
        }
    }

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;bobView(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;)V"))
    private void bbs$bobReplayCamera(GameRenderer renderer, CameraRenderState cameraState, PoseStack matrices, Operation<Void> original, DeltaTracker tickCounter)
    {
        float tickDelta = renderer.getMainCamera().getCameraEntityPartialTicks(tickCounter);
        FirstPersonHandBobbing.Sample sample = FirstPersonHandBobbing.findCamera(tickDelta);

        if (sample != null)
        {
            /* Iris moves this same bob matrix into the model view when shaders are active. */
            FirstPersonHandBobbing.apply(sample, matrices);
        }
        else
        {
            original.call(renderer, cameraState, matrices);
        }
    }

    /**
     * This injection replaces the camera roll when camera controller takes over. The vanilla
     * hurt and death tilt of the camera entity stays on top of it, so the damage shake is not
     * lost in first person playback.
     */
    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
    public void onTiltViewWhenHurt(CameraRenderState cameraState, PoseStack matrices, CallbackInfo info)
    {
        CameraController controller = BBSModClient.getCameraController();

        if (controller.getCurrent() == null || BBSRendering.isIrisShadowPass())
        {
            return;
        }

        matrices.mulPose(Axis.ZP.rotationDegrees(controller.getRoll()));

        Minecraft client = Minecraft.getInstance();

        if (cameraState.entityRenderState.isLiving)
        {
            float hurt = cameraState.entityRenderState.hurtTime;

            if (cameraState.entityRenderState.isDeadOrDying)
            {
                float deathTilt = Math.min(cameraState.entityRenderState.deathTime, 20F);

                matrices.mulPose(Axis.ZP.rotationDegrees(40F - 8000F / (deathTilt + 200F)));
            }

            if (hurt >= 0F && cameraState.entityRenderState.hurtDuration > 0)
            {
                hurt /= cameraState.entityRenderState.hurtDuration;
                hurt = Mth.sin(hurt * hurt * hurt * hurt * (float) Math.PI);

                float yaw = cameraState.entityRenderState.hurtDir;
                float strength = (float) (-hurt * 14D * client.options.damageTiltStrength().get());

                matrices.mulPose(Axis.YP.rotationDegrees(-yaw));
                matrices.mulPose(Axis.ZP.rotationDegrees(strength));
                matrices.mulPose(Axis.YP.rotationDegrees(yaw));
            }
        }

        info.cancel();
    }

    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    public void onRenderHand(CameraRenderState cameraState, float tickDelta, Matrix4fc matrix4f, CallbackInfo info)
    {
        ICameraController current = BBSModClient.getCameraController().getCurrent();

        if (current instanceof PlayCameraController)
        {
            info.cancel();
        }
    }

    /**
     * With Iris the pack has composed the frame by this point (the field read happens right before the hand
     * is rendered), so the no shading draws are made here.
     */
    @Inject(
        method = "renderItemInHand",
        at = @At("HEAD"),
        order = 900
    )
    private void bbs$flushPostCompositeBeforeHand(CallbackInfo callbackInfo)
    {
        BBSModClient.getSoftTransparency().getScheduler().onBeforeHand();
    }

    @Inject(at = @At("HEAD"), method = "renderLevel")
    private void onWorldRenderBegin(DeltaTracker tickCounter, CallbackInfo callbackInfo)
    {
        this.bbs$modelOutlines.beginWorld();
        this.bbs$modelGlow.beginWorld();
        BBSRendering.onWorldRenderBegin();
    }

    @Inject(at = @At("RETURN"), method = "renderLevel")
    private void onWorldRenderEnd(DeltaTracker tickCounter, CallbackInfo callbackInfo)
    {
        BBSRendering.onWorldRenderEnd();
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/fog/FogRenderer;endFrame()V"))
    private void onBeforeHudRendering(DeltaTracker tickCounter, boolean tick, CallbackInfo info)
    {
        Minecraft client = Minecraft.getInstance();

        if (client.isGameLoadFinished() && tick && client.level != null)
        {
            BBSRendering.onRenderBeforeScreen();
        }
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V", shift = At.Shift.AFTER))
    private void bbs$renderFrameworkScreen(CallbackInfo info)
    {
        if (Minecraft.getInstance().screen instanceof UIScreen screen)
        {
            screen.renderPendingMenu();
        }
    }
}
