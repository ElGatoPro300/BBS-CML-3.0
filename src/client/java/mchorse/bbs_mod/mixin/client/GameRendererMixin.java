package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.controller.CameraController;
import mchorse.bbs_mod.camera.controller.ICameraController;
import mchorse.bbs_mod.camera.controller.PlayCameraController;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.effects.color.render.ModelGlowRenderer;
import mchorse.bbs_mod.film.Films;
import mchorse.bbs_mod.film.FirstPersonHandBobbing;
import mchorse.bbs_mod.film.pov.PovCameraShake;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.pov.depth.PovHandDepth;
import mchorse.bbs_mod.film.replays.pov.PovHurtSample;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.graphics.texture.tween.TextureTweenManager;
import mchorse.bbs_mod.items.GunZoom;
import mchorse.bbs_mod.modifiers.runtime.ModifierFrameClock;
import mchorse.bbs_mod.ui.film.views.MatteCapture;
import mchorse.bbs_mod.ui.film.views.PanoramaCapture;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.world.GameMode;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.joml.Matrix4f;
import org.joml.Quaternionf;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;

import org.objectweb.asm.Opcodes;

@Mixin(GameRenderer.class)
public class GameRendererMixin implements ModelOutlineRenderer.Host, ModelGlowRenderer.Host, PovHandDepth.Host, SecondarySceneRenderer.Host
{
    @Unique
    private final ModelOutlineRenderer bbs$modelOutlines = new ModelOutlineRenderer();

    @Unique
    private final ModelGlowRenderer bbs$modelGlow = new ModelGlowRenderer();

    @Unique
    private final PovHandDepth bbs$povHandDepth = new PovHandDepth();

    @Unique
    private final SecondarySceneRenderer bbs$secondaryViews = new SecondarySceneRenderer();

    @Override
    public SecondarySceneRenderer bbs$getSecondaryViews()
    {
        return this.bbs$secondaryViews;
    }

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
        this.bbs$secondaryViews.close();
    }

    @Inject(method = "getCamera", at = @At("HEAD"), cancellable = true)
    private void bbs$secondaryCamera(CallbackInfoReturnable<Camera> cir)
    {
        if (this.bbs$secondaryViews.isRendering())
        {
            cir.setReturnValue(this.bbs$secondaryViews.getActiveCamera());
        }
    }

    @Inject(method = "getBasicProjectionMatrix", at = @At("RETURN"))
    private void bbs$filmAspect(double fov, CallbackInfoReturnable<Matrix4f> cir)
    {
        if (BBSRendering.isCustomSize() && !this.bbs$secondaryViews.isRendering())
        {
            /* Target allocation may use the physical window for Iris, but framing belongs to the film. */
            Matrix4f projection = cir.getReturnValue();

            projection.m00(projection.m11() * BBSRendering.getVideoHeight() / BBSRendering.getVideoWidth());
        }
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void bbs$beginModelPreviewFrame(CallbackInfo info)
    {
        ModifierFrameClock.advance();
        TextureTweenManager.get().beginFrame();
        if (BBSModClient.getTextures() != null) BBSModClient.getTextures().getModelPreviews().beginFrame();
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void bbs$renderWindows(CallbackInfo info)
    {
        BBSModClient.getWindows().renderAll();
    }

    @WrapOperation(method = "renderWorld", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/WorldRenderer;render(Lnet/minecraft/client/util/math/MatrixStack;FJZLnet/minecraft/client/render/Camera;Lnet/minecraft/client/render/GameRenderer;Lnet/minecraft/client/render/LightmapTextureManager;Lorg/joml/Matrix4f;)V"))
    private void bbs$renderSecondaryBeforePrimary(WorldRenderer world, MatrixStack matrices, float tickDelta, long limitTime,
        boolean outline, Camera camera, GameRenderer game, LightmapTextureManager lightmap, Matrix4f projection,
        Operation<Void> original)
    {
        PanoramaCapture panorama = BBSModClient.getVideoRecorder().getPanorama();

        if (panorama.isOpen())
        {
            /* Six views are drawn in place of this one */
            panorama.render(camera);
            InverseView.setView(matrices.peek().getPositionMatrix());
            RenderSystem.setProjectionMatrix(projection, VertexSorter.BY_DISTANCE);

            return;
        }

        MatteCapture matte = BBSModClient.getVideoRecorder().getMatte();

        if (matte.isOpen())
        {
            Matrix4f view = matrices.peek().getPositionMatrix();

            matte.render(camera, view, projection);
            InverseView.setView(view);
            RenderSystem.setProjectionMatrix(projection, VertexSorter.BY_DISTANCE);

            return;
        }

        this.bbs$secondaryViews.renderRequested();
        InverseView.setView(matrices.peek().getPositionMatrix());
        /* The secondary pass replaces WorldRenderer's frustum after GameRenderer prepared the primary one. */
        world.setupFrustum(matrices, camera.getPos(), projection);
        RenderSystem.setProjectionMatrix(projection, VertexSorter.BY_DISTANCE);
        original.call(world, matrices, tickDelta, limitTime, outline, camera, game, lightmap, projection);
    }

    @Inject(method = "renderWorld", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/WorldRenderer;render(Lnet/minecraft/client/util/math/MatrixStack;FJZLnet/minecraft/client/render/Camera;Lnet/minecraft/client/render/GameRenderer;Lnet/minecraft/client/render/LightmapTextureManager;Lorg/joml/Matrix4f;)V", shift = At.Shift.AFTER))
    private void bbs$composeOutlinesBeforeHand(CallbackInfo info)
    {
        BBSRendering.onWorldGeometryComplete();
        this.bbs$secondaryViews.renderPrimaryOverlay();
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

        if (sample != null && !sample.pov())
        {
            FirstPersonHandBobbing.apply(sample, matrices);
        }
        else
        {
            original.call(renderer, matrices, tickDelta);
        }
    }

    @WrapOperation(method = "renderWorld", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/util/math/MatrixStack;multiply(Lorg/joml/Quaternionf;)V", ordinal = 1),
        slice = @Slice(from = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/GameRenderer;loadProjectionMatrix(Lorg/joml/Matrix4f;)V")))
    private void bbs$bobReplayView(MatrixStack view, Quaternionf rotation, Operation<Void> original,
        float tickDelta, long limitTime, MatrixStack matrices)
    {
        original.call(view, rotation);

        FirstPersonHandBobbing.Sample sample = FirstPersonHandBobbing.findCamera(tickDelta);

        if (sample != null && (sample.pov() || BBSRendering.isIrisShadersEnabled()))
        {
            MatrixStack bobbing = new MatrixStack();
            FirstPersonHandBobbing.apply(sample, bobbing);
            view.peek().getPositionMatrix().mulLocal(bobbing.peek().getPositionMatrix());
            view.peek().getNormalMatrix().mulLocal(bobbing.peek().getNormalMatrix());
        }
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

    @ModifyExpressionValue(method = "renderHand", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
        target = "Lnet/minecraft/client/option/GameOptions;hudHidden:Z"))
    private boolean bbs$showFilmPovHandsWithHiddenHud(boolean hidden)
    {
        return hidden && !this.bbs$isFilmPovHandPass();
    }

    @ModifyExpressionValue(method = "renderHand", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/network/ClientPlayerInteractionManager;getCurrentGameMode()Lnet/minecraft/world/GameMode;"))
    private GameMode bbs$showFilmPovHandsInSpectator(GameMode mode)
    {
        return mode == GameMode.SPECTATOR && this.bbs$isFilmPovHandPass() ? GameMode.SURVIVAL : mode;
    }

    @Unique
    private boolean bbs$isFilmPovHandPass()
    {
        /* The editor's spectator and HUD state belong to the live player, not the replay. */
        return Films.getActiveEditor() != null && PovPlaybackFrame.current(0F) != null;
    }

    @WrapMethod(method = "renderHand")
    private void bbs$selectHandDepth(MatrixStack matrices, Camera camera, float tickDelta, Operation<Void> original)
    {
        try (PovHandDepth.Scope scope = BBSRendering.isIrisShadersEnabled() ? null
            : this.bbs$povHandDepth.beginHands(PovPlaybackFrame.current(tickDelta), false))
        {
            original.call(matrices, camera, tickDelta);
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
    private void onWorldRenderBegin(float tickDelta, long limitTime, MatrixStack matrices, CallbackInfo callbackInfo)
    {
        CameraController controller = BBSModClient.getCameraController();

        controller.setup(controller.camera, tickDelta);
        this.bbs$modelOutlines.beginWorld();
        this.bbs$modelGlow.beginWorld();
        this.bbs$povHandDepth.beginWorld(PovPlaybackFrame.current(MinecraftClient.getInstance().getTickDelta()));
        BBSRendering.onWorldRenderBegin();
    }

    @Inject(at = @At("RETURN"), method = "renderWorld")
    private void onWorldRenderEnd(CallbackInfo callbackInfo)
    {
        BBSRendering.onWorldRenderEnd();
    }

    @Inject(method = "render", at = @At(value = "FIELD", target = "Lnet/minecraft/client/option/GameOptions;hudHidden:Z", opcode = Opcodes.GETFIELD, ordinal = 0))
    private void onBeforeHudRendering(float tickDelta, long startTime, boolean tick, CallbackInfo info)
    {
        BBSRendering.onRenderBeforeScreen();
    }
}
