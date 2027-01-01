package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.controller.CameraController;
import mchorse.bbs_mod.camera.controller.ICameraController;
import mchorse.bbs_mod.camera.controller.PlayCameraController;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.render.FormRenderCommands;
import mchorse.bbs_mod.effects.color.render.ModelGlowRenderer;
import mchorse.bbs_mod.film.Films;
import mchorse.bbs_mod.film.FirstPersonHandBobbing;
import mchorse.bbs_mod.film.pov.PovCameraShake;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.pov.depth.PovHandDepth;
import mchorse.bbs_mod.film.replays.pov.PovHurtSample;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.graphics.FormLighting;
import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.graphics.texture.tween.TextureTweenManager;
import mchorse.bbs_mod.graphics.window.SceneRenderBackend;
import mchorse.bbs_mod.items.GunZoom;
import mchorse.bbs_mod.modifiers.runtime.ModifierFrameClock;
import mchorse.bbs_mod.ui.film.views.MatteCapture;
import mchorse.bbs_mod.ui.film.views.PanoramaCapture;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlobalSettings;
import net.minecraft.client.option.TextureFilteringMode;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.memory.ObjectAllocator;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.world.GameMode;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.joml.Matrix4f;
import org.joml.Quaternionfc;
import org.joml.Vector4f;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.textures.GpuTexture;

import org.objectweb.asm.Opcodes;

@Mixin(GameRenderer.class)
public class GameRendererMixin implements ModelGlowRenderer.Host, ModelOutlineRenderer.Host, FormLighting.Host, FormRenderCommands.Host, PovHandDepth.Host, SecondarySceneRenderer.Host, SceneRenderBackend.WorldHost
{
    @Unique
    private final FormRenderCommands bbs$formCommands = new FormRenderCommands();

    @Unique
    private final ModelGlowRenderer bbs$modelGlow = new ModelGlowRenderer();

    @Unique
    private final PovHandDepth bbs$povHandDepth = new PovHandDepth();

    @Unique
    private final SecondarySceneRenderer bbs$secondaryViews = new SecondarySceneRenderer();

    @Shadow @Final @Mutable private Camera camera;

    @Shadow @Final private GlobalSettings globalSettings;

    @Unique private Matrix4f bbs$secondaryProjection;

    @Override
    public void bbs$renderSecondaryWorld(Camera secondary, Matrix4f projection)
    {
        Camera primary = this.camera;
        this.camera = secondary;
        this.bbs$secondaryProjection = projection;
        try
        {
            GameRenderer renderer = (GameRenderer) (Object) this;

            this.bbs$placeGlobals(secondary);
            renderer.renderWorld(MinecraftClient.getInstance().getRenderTickCounter());
        }
        finally
        {
            this.camera = primary;
            this.bbs$secondaryProjection = null;
            this.bbs$placeGlobals(primary);
        }
    }

    /** The terrain of the game is placed from the camera in here, and the game only writes the main one, once a frame. */
    @Unique
    private void bbs$placeGlobals(Camera camera)
    {
        MinecraftClient client = MinecraftClient.getInstance();

        this.globalSettings.set(
            client.getWindow().getFramebufferWidth(),
            client.getWindow().getFramebufferHeight(),
            client.options.getGlintStrength().getValue(),
            client.world == null ? 0L : client.world.getTime(),
            client.getRenderTickCounter(),
            client.options.getMenuBackgroundBlurrinessValue(),
            camera,
            client.options.getTextureFiltering().getValue() == TextureFilteringMode.RGSS
        );
    }

    @Inject(method = "renderWorld", at = @At("HEAD"), order = 900)
    private void bbs$renderSecondaryBeforePrimary(CallbackInfo info)
    {
        if (!this.bbs$secondaryViews.isRendering() && !BBSModClient.getVideoRecorder().getPanorama().isOpen() && !BBSModClient.getVideoRecorder().getMatte().isOpen())
        {
            this.bbs$secondaryViews.renderRequested();
        }
    }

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

    @Inject(method = "getBasicProjectionMatrix", at = @At("HEAD"), cancellable = true)
    private void bbs$secondaryProjection(float fov, CallbackInfoReturnable<Matrix4f> cir)
    {
        if (this.bbs$secondaryProjection != null)
        {
            cir.setReturnValue(new Matrix4f(this.bbs$secondaryProjection));
        }
    }

    @Inject(method = "getBasicProjectionMatrix", at = @At("RETURN"))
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

    /** The roll, the bobbing and the nausea of the player are of the camera of the game, and a view that matches it has them in its matrix. */
    @ModifyArg(method = "renderWorld", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/RawProjectionMatrix;set(Lorg/joml/Matrix4f;)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"))
    private Matrix4f bbs$secondaryLens(Matrix4f projection)
    {
        return this.bbs$secondaryProjection == null ? projection : projection.set(this.bbs$secondaryProjection);
    }

    /** Six views are drawn in place of the world. The camera has been moved already, so they are around where it is now. */
    @WrapOperation(method = "renderWorld", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/WorldRenderer;render(Lnet/minecraft/client/util/memory/ObjectAllocator;Lnet/minecraft/client/render/RenderTickCounter;ZLnet/minecraft/client/render/Camera;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Vector4f;Z)V"))
    private void bbs$renderPanorama(WorldRenderer world, ObjectAllocator allocator, RenderTickCounter ticks, boolean outline, Camera camera,
        Matrix4f view, Matrix4f projection, Matrix4f culling, GpuBufferSlice fog, Vector4f fogColor, boolean sky, Operation<Void> original)
    {
        PanoramaCapture panorama = BBSModClient.getVideoRecorder().getPanorama();

        if (panorama.isOpen() && !this.bbs$secondaryViews.isRendering())
        {
            try (RenderBackend.ProjectionState state = new RenderBackend.ProjectionState())
            {
                panorama.render(camera);
            }

            return;
        }

        MatteCapture matte = BBSModClient.getVideoRecorder().getMatte();

        if (matte.isOpen() && !this.bbs$secondaryViews.isRendering())
        {
            try (RenderBackend.ProjectionState state = new RenderBackend.ProjectionState())
            {
                matte.render(camera, view, projection);
            }

            return;
        }

        original.call(world, allocator, ticks, outline, camera, view, projection, culling, fog, fogColor, sky);
    }

    @Inject(method = "renderWorld", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/CommandEncoder;clearDepthTexture(Lcom/mojang/blaze3d/textures/GpuTexture;D)V"))
    private void bbs$composeOutlinesBeforeHand(CallbackInfo info)
    {
        if (this.bbs$secondaryViews.isRendering())
        {
            return;
        }

        BBSRendering.onWorldGeometryComplete();
        this.bbs$secondaryViews.renderPrimaryOverlay();
    }
    /**
     * This injection cancels bobbing when camera controller takes over
     */
    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    public void onBob(MatrixStack matrices, float tickDelta, CallbackInfo ci)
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

    @WrapOperation(method = "renderWorld", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4f;rotation(Lorg/joml/Quaternionfc;)Lorg/joml/Matrix4f;"))
    private Matrix4f bbs$bobReplayView(Matrix4f matrix, Quaternionfc rotation, Operation<Matrix4f> original)
    {
        Matrix4f view = original.call(matrix, rotation);

        if (this.bbs$secondaryViews.isRendering())
        {
            Matrix4f lens = this.bbs$secondaryViews.getActiveLens();

            return lens == null ? view : view.set(lens);
        }

        float transition = MinecraftClient.getInstance().gameRenderer.getCamera().getLastTickProgress();
        FirstPersonHandBobbing.Sample sample = FirstPersonHandBobbing.findCamera(transition);

        if (sample != null && (sample.pov() || BBSRendering.isIrisShadersEnabled()))
        {
            /* Keep bobbing in the view for consistent world-position reconstruction. */
            MatrixStack bobbing = new MatrixStack();
            FirstPersonHandBobbing.apply(sample, bobbing);
            view.mulLocal(bobbing.peek().getPositionMatrix());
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
    public void onRenderHand(float tickDelta, boolean isHandHidden, Matrix4f matrix4f, CallbackInfo info)
    {
        ICameraController current = BBSModClient.getCameraController().getCurrent();

        if (this.bbs$secondaryViews.isRendering() || current instanceof PlayCameraController && PovPlaybackFrame.current(0F) == null)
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
    private void bbs$selectHandDepth(float tickDelta, boolean handHidden, Matrix4f view, Operation<Void> original)
    {
        try (PovHandDepth.Scope scope = BBSRendering.isIrisShadersEnabled() ? null
            : this.bbs$povHandDepth.beginHands(PovPlaybackFrame.current(tickDelta), false))
        {
            original.call(tickDelta, handHidden, view);
        }
    }

    @WrapOperation(method = "renderWorld", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/CommandEncoder;clearDepthTexture(Lcom/mojang/blaze3d/textures/GpuTexture;D)V"))
    private void bbs$saveSceneBeforeHandClear(CommandEncoder encoder, GpuTexture texture, double depth, Operation<Void> original)
    {
        this.bbs$povHandDepth.captureScene();
        original.call(encoder, texture, depth);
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
        if (this.bbs$secondaryViews.isRendering())
        {
            return;
        }

        this.bbs$modelOutlines.beginWorld();
        this.bbs$modelGlow.beginWorld();
        this.bbs$povHandDepth.beginWorld(PovPlaybackFrame.current(MinecraftClient.getInstance().getRenderTickCounter().getTickProgress(false)));
        BBSRendering.onWorldRenderBegin();
    }

    @Inject(at = @At("RETURN"), method = "renderWorld")
    private void onWorldRenderEnd(RenderTickCounter tickCounter, CallbackInfo callbackInfo)
    {
        if (this.bbs$secondaryViews.isRendering())
        {
            return;
        }

        BBSRendering.onWorldRenderEnd();
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/hud/InGameHud;render(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/client/render/RenderTickCounter;)V"))
    private void onBeforeHudRendering(RenderTickCounter tickCounter, boolean tick, CallbackInfo info)
    {
        BBSRendering.onRenderBeforeScreen();
    }
}
