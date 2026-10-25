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
import mchorse.bbs_mod.items.GunZoom;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.joml.Matrix4f;
import org.joml.Quaternionfc;

@Mixin(GameRenderer.class)
public class GameRendererMixin implements ModelGlowRenderer.Host, ModelOutlineRenderer.Host, FormLighting.Host, FormRenderCommands.Host
{
    @Unique
    private final FormRenderCommands bbs$formCommands = new FormRenderCommands();

    @Unique
    private final ModelGlowRenderer bbs$modelGlow = new ModelGlowRenderer();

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
    @Unique
    private final ModelOutlineRenderer bbs$modelOutlines = new ModelOutlineRenderer();

    @Unique
    private final FormLighting bbs$formLighting = new FormLighting();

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

    @Inject(method = "renderWorld", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/CommandEncoder;clearDepthTexture(Lcom/mojang/blaze3d/textures/GpuTexture;D)V"))
    private void bbs$composeOutlinesBeforeHand(CallbackInfo info)
    {
        BBSRendering.onWorldGeometryComplete();
    }
    /**
     * This injection cancels bobbing when camera controller takes over
     */
    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    public void onBob(MatrixStack matrices, float tickDelta, CallbackInfo ci)
    {
        if (BBSModClient.getCameraController().getCurrent() != null
            || FirstPersonHandBobbing.find(MinecraftClient.getInstance().player, 0F) != null)
        {
            ci.cancel();
        }
    }

    @WrapOperation(method = "renderWorld", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/GameRenderer;bobView(Lnet/minecraft/client/util/math/MatrixStack;F)V"))
    private void bbs$bobReplayCamera(GameRenderer renderer, MatrixStack matrices, float tickDelta, Operation<Void> original)
    {
        FirstPersonHandBobbing.Sample sample = BBSRendering.isIrisShadersEnabled()
            ? null : FirstPersonHandBobbing.findCamera(tickDelta);

        if (sample != null)
        {
            FirstPersonHandBobbing.apply(sample, matrices);
        }
        else
        {
            original.call(renderer, matrices, tickDelta);
        }
    }

    @WrapOperation(method = "renderWorld", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4f;rotation(Lorg/joml/Quaternionfc;)Lorg/joml/Matrix4f;"))
    private Matrix4f bbs$bobReplayShaderView(Matrix4f matrix, Quaternionfc rotation, Operation<Matrix4f> original)
    {
        Matrix4f view = original.call(matrix, rotation);

        if (BBSRendering.isIrisShadersEnabled())
        {
            float transition = MinecraftClient.getInstance().gameRenderer.getCamera().getLastTickProgress();
            FirstPersonHandBobbing.Sample sample = FirstPersonHandBobbing.findCamera(transition);

            if (sample != null)
            {
                /* Iris keeps view bobbing out of projection for world-position reconstruction. */
                MatrixStack bobbing = new MatrixStack();
                FirstPersonHandBobbing.apply(sample, bobbing);
                view.mulLocal(bobbing.peek().getPositionMatrix());
            }
        }

        return view;
    }

    /**
     * This injection replaces the camera FOV when camera controller takes over
     */
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    public void onGetFov(Camera camera, float tickDelta, boolean changingFov, CallbackInfoReturnable<Float> info)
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

    /**
     * This injection replaces the camera roll when camera controller takes over. The vanilla
     * hurt and death tilt of the camera entity stays on top of it, so the damage shake is not
     * lost in first person playback.
     */
    @Inject(method = "tiltViewWhenHurt", at = @At("HEAD"), cancellable = true)
    public void onTiltViewWhenHurt(MatrixStack matrices, float tickDelta, CallbackInfo info)
    {
        CameraController controller = BBSModClient.getCameraController();

        if (controller.getCurrent() == null || BBSRendering.isIrisShadowPass())
        {
            return;
        }

        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(controller.getRoll()));

        MinecraftClient client = MinecraftClient.getInstance();

        if (client.getCameraEntity() instanceof LivingEntity living)
        {
            float hurt = living.hurtTime - tickDelta;

            if (living.isDead())
            {
                float deathTilt = Math.min(living.deathTime + tickDelta, 20F);

                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(40F - 8000F / (deathTilt + 200F)));
            }

            if (hurt >= 0F && living.maxHurtTime > 0)
            {
                hurt /= living.maxHurtTime;
                hurt = MathHelper.sin(hurt * hurt * hurt * hurt * (float) Math.PI);

                float yaw = living.getDamageTiltYaw();
                float strength = (float) (-hurt * 14D * client.options.getDamageTiltStrength().getValue());

                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-yaw));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(strength));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw));
            }
        }

        info.cancel();
    }

    @Inject(method = "renderHand", at = @At("HEAD"), cancellable = true)
    public void onRenderHand(float tickDelta, boolean isHandHidden, Matrix4f matrix4f, CallbackInfo info)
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
        method = "renderHand",
        at = @At("HEAD"),
        order = 900
    )
    private void bbs$flushPostCompositeBeforeHand(CallbackInfo callbackInfo)
    {
        BBSModClient.getSoftTransparency().getScheduler().onBeforeHand();
    }

    @Inject(at = @At("HEAD"), method = "renderWorld")
    private void onWorldRenderBegin(RenderTickCounter tickCounter, CallbackInfo callbackInfo)
    {
        this.bbs$modelOutlines.beginWorld();
        this.bbs$modelGlow.beginWorld();
        BBSRendering.onWorldRenderBegin();
    }

    @Inject(at = @At("RETURN"), method = "renderWorld")
    private void onWorldRenderEnd(RenderTickCounter tickCounter, CallbackInfo callbackInfo)
    {
        BBSRendering.onWorldRenderEnd();
    }

     @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/hud/InGameHud;render(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/client/render/RenderTickCounter;)V"), require = 0)
    private void onBeforeHudRendering(RenderTickCounter tickCounter, boolean tick, CallbackInfo info)
    {
        ICameraController current = BBSModClient.getCameraController().getCurrent();

        if (MinecraftClient.getInstance().options.hudHidden && current == null)
        {
            BBSRendering.onRenderBeforeScreen();
        }
    }
}
