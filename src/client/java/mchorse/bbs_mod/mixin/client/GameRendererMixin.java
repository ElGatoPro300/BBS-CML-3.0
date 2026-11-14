package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.controller.CameraController;
import mchorse.bbs_mod.camera.controller.ICameraController;
import mchorse.bbs_mod.camera.controller.PlayCameraController;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.effects.color.render.ModelGlowRenderer;
import mchorse.bbs_mod.film.FirstPersonHandBobbing;
import mchorse.bbs_mod.film.pov.PovCameraShake;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.pov.depth.PovHandDepth;
import mchorse.bbs_mod.film.replays.pov.PovHurtSample;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.items.GunZoom;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.RotationAxis;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.joml.Matrix4f;
import org.joml.Quaternionfc;

import org.objectweb.asm.Opcodes;

@Mixin(GameRenderer.class)
public class GameRendererMixin implements ModelOutlineRenderer.Host, ModelGlowRenderer.Host, PovHandDepth.Host
{
    @Unique
    private final ModelOutlineRenderer bbs$modelOutlines = new ModelOutlineRenderer();

    @Unique
    private final ModelGlowRenderer bbs$modelGlow = new ModelGlowRenderer();

    @Unique
    private final PovHandDepth bbs$povHandDepth = new PovHandDepth();

    @Override
    public PovHandDepth bbs$getPovHandDepth()
    {
        return this.bbs$povHandDepth;
    }

    @Override
    public ModelGlowRenderer bbs$getModelGlow()
    {
        return this.bbs$modelGlow;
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
        this.bbs$povHandDepth.close();
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void bbs$beginModelPreviewFrame(CallbackInfo info)
    {
        if (BBSModClient.getTextures() != null) BBSModClient.getTextures().getModelPreviews().beginFrame();
    }

    @Inject(method = "renderWorld", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/WorldRenderer;render(Lnet/minecraft/client/render/RenderTickCounter;ZLnet/minecraft/client/render/Camera;Lnet/minecraft/client/render/GameRenderer;Lnet/minecraft/client/render/LightmapTextureManager;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V", shift = At.Shift.AFTER))
    private void bbs$composeOutlinesBeforeHand(CallbackInfo info)
    {
        BBSRendering.onWorldGeometryComplete();
    }
    /**
     * This injection cancels bobbing when camera controller takes over
     */
    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    public void onBob(CallbackInfo ci)
    {
        if (BBSModClient.getCameraController().getCurrent() != null
            || PovPlaybackFrame.current(0F) != null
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
            float transition = MinecraftClient.getInstance().gameRenderer.getCamera().getLastTickDelta();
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
    public void onGetFov(CallbackInfoReturnable<Double> info)
    {
        GunZoom gunZoom = BBSModClient.getGunZoom();

        if (gunZoom != null)
        {
            info.setReturnValue((double) gunZoom.getFOV(info.getReturnValue().floatValue()));

            return;
        }

        CameraController controller = BBSModClient.getCameraController();

        if (controller.getCurrent() != null && !BBSRendering.isIrisShadowPass())
        {
            info.setReturnValue(controller.getFOV());
        }
    }

    /**
     * Camera roll and recorded hurt tilt share the normal vanilla/Iris view hook.
     */
    @Inject(method = "tiltViewWhenHurt", at = @At("HEAD"), cancellable = true)
    public void onTiltViewWhenHurt(MatrixStack matrices, float tickDelta, CallbackInfo info)
    {
        CameraController controller = BBSModClient.getCameraController();
        PovPlaybackFrame frame = PovPlaybackFrame.current(tickDelta);

        if (BBSRendering.isIrisShadowPass() || controller.getCurrent() == null && frame == null)
        {
            return;
        }

        if (controller.getCurrent() != null)
        {
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(controller.getRoll()));
        }

        MinecraftClient client = MinecraftClient.getInstance();
        float strength = client.options.getDamageTiltStrength().getValue().floatValue();

        if (frame != null)
        {
            PovCameraShake.apply(matrices, frame, strength);
        }
        else if (client.getCameraEntity() instanceof LivingEntity living)
        {
            PovCameraShake.apply(matrices, new PovHurtSample(living.hurtTime - tickDelta,
                living.maxHurtTime, living.getDamageTiltYaw(), living.isDead() ? living.deathTime + tickDelta : 0F), strength);
        }

        info.cancel();
    }

    @Inject(method = "renderHand", at = @At("HEAD"), cancellable = true)
    public void onRenderHand(CallbackInfo info)
    {
        ICameraController current = BBSModClient.getCameraController().getCurrent();

        if (current instanceof PlayCameraController && PovPlaybackFrame.current(0F) == null)
        {
            info.cancel();
        }
    }

    @WrapMethod(method = "renderHand")
    private void bbs$selectHandDepth(Camera camera, float tickDelta, Matrix4f view, Operation<Void> original)
    {
        try (PovHandDepth.Scope scope = BBSRendering.isIrisShadersEnabled() ? null
            : this.bbs$povHandDepth.beginHands(PovPlaybackFrame.current(tickDelta), false))
        {
            original.call(camera, tickDelta, view);
        }
    }

    @WrapOperation(method = "renderWorld", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;clear(IZ)V"))
    private void bbs$saveSceneBeforeHandClear(int mask, boolean errorCheck, Operation<Void> original)
    {
        this.bbs$povHandDepth.captureScene();
        original.call(mask, errorCheck);
    }

    /**
     * With Iris the pack has composed the frame by this point (the field read happens right before the hand
     * is rendered), so the no shading draws are made here.
     */
    @Inject(
        method = "renderWorld",
        at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, target = "Lnet/minecraft/client/render/GameRenderer;renderHand:Z"),
        order = 900
    )
    private void bbs$flushPostCompositeBeforeHand(CallbackInfo callbackInfo)
    {
        BBSModClient.getSoftTransparency().getScheduler().onBeforeHand();
    }

    @Inject(at = @At("HEAD"), method = "renderWorld")
    private void onWorldRenderBegin(CallbackInfo callbackInfo)
    {
        this.bbs$modelOutlines.beginWorld();
        this.bbs$modelGlow.beginWorld();
        this.bbs$povHandDepth.beginWorld(PovPlaybackFrame.current(MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(false)));
        BBSRendering.onWorldRenderBegin();
    }

    @Inject(at = @At("RETURN"), method = "renderWorld")
    private void onWorldRenderEnd(CallbackInfo callbackInfo)
    {
        BBSRendering.onWorldRenderEnd();
    }

    @Inject(method = "render", at = @At(value = "FIELD", target = "Lnet/minecraft/client/option/GameOptions;hudHidden:Z", opcode = Opcodes.GETFIELD, ordinal = 0))
    private void onBeforeHudRendering(RenderTickCounter tickCounter, boolean tick, CallbackInfo info)
    {
        BBSRendering.onRenderBeforeScreen();
    }
}
