package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.controller.CameraController;
import mchorse.bbs_mod.camera.controller.ICameraController;
import mchorse.bbs_mod.camera.controller.PlayCameraController;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.ChromaSkyRenderer;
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

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.joml.Matrix4f;
import org.joml.Quaternionfc;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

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

    @Inject(method = "getMainCamera", at = @At("HEAD"), cancellable = true)
    private void bbs$secondaryCamera(CallbackInfoReturnable<Camera> cir)
    {
        if (this.bbs$secondaryViews.isRendering())
        {
            cir.setReturnValue(this.bbs$secondaryViews.getActiveCamera());
        }
    }

    @Inject(method = "getProjectionMatrix", at = @At("RETURN"))
    private void bbs$filmAspect(float fov, CallbackInfoReturnable<Matrix4f> cir)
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

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V"))
    private void bbs$renderSecondaryBeforePrimary(LevelRenderer world, GraphicsResourceAllocator allocator,
        DeltaTracker ticks, boolean outline, Camera camera, GameRenderer game, Matrix4f view, Matrix4f projection,
        Operation<Void> original)
    {
        PanoramaCapture panorama = BBSModClient.getVideoRecorder().getPanorama();

        if (panorama.isOpen())
        {
            /* Six views are drawn in place of this one */
            panorama.render(camera);
            InverseView.setView(view);
            RenderSystem.setProjectionMatrix(projection, ProjectionType.PERSPECTIVE);

            return;
        }

        MatteCapture matte = BBSModClient.getVideoRecorder().getMatte();

        if (matte.isOpen())
        {
            matte.render(camera, view, projection);
            InverseView.setView(view);
            RenderSystem.setProjectionMatrix(projection, ProjectionType.PERSPECTIVE);

            return;
        }

        this.bbs$secondaryViews.renderRequested();
        InverseView.setView(view);
        /* The secondary pass replaces LevelRenderer's frustum after GameRenderer prepared the primary one. */
        world.prepareCullFrustum(camera.getPosition(), view, projection);
        RenderSystem.setProjectionMatrix(projection, ProjectionType.PERSPECTIVE);
        original.call(world, allocator, ticks, outline, camera, game, view, projection);
        ChromaSkyRenderer.fillBehindPack();
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V", shift = At.Shift.AFTER))
    private void bbs$composeOutlinesBeforeHand(CallbackInfo info)
    {
        BBSRendering.onWorldGeometryComplete();
        this.bbs$secondaryViews.renderPrimaryOverlay();
    }
    /**
     * This injection cancels bobbing when camera controller takes over
     */
    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    public void onBob(PoseStack matrices, float tickDelta, CallbackInfo ci)
    {
        if (BBSModClient.getCameraController().getCurrent() != null
            || PovPlaybackFrame.current(0F) != null
            || FirstPersonHandBobbing.find(Minecraft.getInstance().player, 0F) != null)
        {
            ci.cancel();
        }
    }

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;bobView(Lcom/mojang/blaze3d/vertex/PoseStack;F)V"))
    private void bbs$bobReplayCamera(GameRenderer renderer, PoseStack matrices, float tickDelta, Operation<Void> original)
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

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4f;rotation(Lorg/joml/Quaternionfc;)Lorg/joml/Matrix4f;"))
    private Matrix4f bbs$bobReplayView(Matrix4f matrix, Quaternionfc rotation, Operation<Matrix4f> original)
    {
        Matrix4f view = original.call(matrix, rotation);
        float transition = Minecraft.getInstance().gameRenderer.getMainCamera().getPartialTickTime();
        FirstPersonHandBobbing.Sample sample = FirstPersonHandBobbing.findCamera(transition);

        if (sample != null && (sample.pov() || BBSRendering.isIrisShadersEnabled()))
        {
            /* Keep bobbing in the view for consistent world-position reconstruction. */
            PoseStack bobbing = new PoseStack();
            FirstPersonHandBobbing.apply(sample, bobbing);
            view.mulLocal(bobbing.last().pose());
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
     * Camera roll and recorded hurt tilt share the normal vanilla/Iris view hook.
     */
    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
    public void onTiltViewWhenHurt(PoseStack matrices, float tickDelta, CallbackInfo info)
    {
        CameraController controller = BBSModClient.getCameraController();
        PovPlaybackFrame frame = PovPlaybackFrame.current(tickDelta);

        if (BBSRendering.isIrisShadowPass() || controller.getCurrent() == null && frame == null)
        {
            return;
        }

        if (controller.getCurrent() != null)
        {
            matrices.mulPose(Axis.ZP.rotationDegrees(controller.getRoll()));
        }

        Minecraft client = Minecraft.getInstance();
        float strength = client.options.damageTiltStrength().get().floatValue();

        if (frame != null)
        {
            PovCameraShake.apply(matrices, frame, strength);
        }
        else if (client.getCameraEntity() instanceof LivingEntity living)
        {
            PovCameraShake.apply(matrices, new PovHurtSample(living.hurtTime - tickDelta,
                living.hurtDuration, living.getHurtDir(), living.isDeadOrDying() ? living.deathTime + tickDelta : 0F), strength);
        }

        info.cancel();
    }

    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    public void onRenderHand(Camera camera, float tickDelta, Matrix4f matrix4f, CallbackInfo info)
    {
        ICameraController current = BBSModClient.getCameraController().getCurrent();

        if (current instanceof PlayCameraController && PovPlaybackFrame.current(0F) == null)
        {
            info.cancel();
        }
    }

    @ModifyExpressionValue(method = "renderItemInHand", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
        target = "Lnet/minecraft/client/Options;hideGui:Z"))
    private boolean bbs$showFilmPovHandsWithHiddenHud(boolean hidden)
    {
        return hidden && !this.bbs$isFilmPovHandPass();
    }

    @ModifyExpressionValue(method = "renderItemInHand", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;getPlayerMode()Lnet/minecraft/world/level/GameType;"))
    private GameType bbs$showFilmPovHandsInSpectator(GameType mode)
    {
        return mode == GameType.SPECTATOR && this.bbs$isFilmPovHandPass() ? GameType.SURVIVAL : mode;
    }

    @Unique
    private boolean bbs$isFilmPovHandPass()
    {
        /* The editor's spectator and HUD state belong to the live player, not the replay. */
        return Films.getActiveEditor() != null && PovPlaybackFrame.current(0F) != null;
    }

    @WrapMethod(method = "renderItemInHand")
    private void bbs$selectHandDepth(Camera camera, float tickDelta, Matrix4f view, Operation<Void> original)
    {
        try (PovHandDepth.Scope scope = BBSRendering.isIrisShadersEnabled() ? null
            : this.bbs$povHandDepth.beginHands(PovPlaybackFrame.current(tickDelta), false))
        {
            original.call(camera, tickDelta, view);
        }
    }

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;clear(I)V"))
    private void bbs$saveSceneBeforeHandClear(int mask, Operation<Void> original)
    {
        this.bbs$povHandDepth.captureScene();
        original.call(mask);
    }

    /**
     * With Iris the pack has composed the frame by this point (the field read happens right before the hand
     * is rendered), so the no shading draws are made here.
     */
    @Inject(
        method = "renderLevel",
        at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, target = "Lnet/minecraft/client/renderer/GameRenderer;renderHand:Z"),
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
        this.bbs$povHandDepth.beginWorld(PovPlaybackFrame.current(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false)));
        BBSRendering.onWorldRenderBegin();
    }

    @Inject(at = @At("RETURN"), method = "renderLevel")
    private void onWorldRenderEnd(DeltaTracker tickCounter, CallbackInfo callbackInfo)
    {
        BBSRendering.onWorldRenderEnd();
    }

    @Inject(method = "render", at = @At(value = "FIELD", target = "Lnet/minecraft/client/Options;hideGui:Z", opcode = Opcodes.GETFIELD, ordinal = 0))
    private void onBeforeHudRendering(DeltaTracker tickCounter, boolean tick, CallbackInfo info)
    {
        BBSRendering.onRenderBeforeScreen();
    }
}
