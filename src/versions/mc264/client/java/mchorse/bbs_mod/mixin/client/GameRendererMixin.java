package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.controller.CameraController;
import mchorse.bbs_mod.camera.controller.ICameraController;
import mchorse.bbs_mod.camera.controller.PlayCameraController;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.ReplayHudQueue;
import mchorse.bbs_mod.client.render.FormRenderCommands;
import mchorse.bbs_mod.client.renderer.ChromaSkyRenderer;
import mchorse.bbs_mod.effects.color.render.ModelGlowRenderer;
import mchorse.bbs_mod.film.Films;
import mchorse.bbs_mod.film.FirstPersonHandBobbing;
import mchorse.bbs_mod.film.pov.PovCameraShake;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.pov.depth.PovHandDepth;
import mchorse.bbs_mod.film.replays.pov.PovHurtSample;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.graphics.FormLighting;
import mchorse.bbs_mod.graphics.GlOverrides;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.graphics.RenderPearlDraw;
import mchorse.bbs_mod.graphics.TransientBufferRing;
import mchorse.bbs_mod.graphics.texture.tween.TextureTweenManager;
import mchorse.bbs_mod.graphics.window.SceneRenderBackend;
import mchorse.bbs_mod.modifiers.runtime.ModifierFrameClock;
import mchorse.bbs_mod.ui.film.views.MatteCapture;
import mchorse.bbs_mod.ui.film.views.PanoramaCapture;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.windows.DetachedWindow;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.TextureFilteringMethod;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.GlobalSettingsUniform;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.level.GameType;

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

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.textures.GpuTexture;

import org.objectweb.asm.Opcodes;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin implements ModelGlowRenderer.Host, ModelOutlineRenderer.Host, FormLighting.Host, FormRenderCommands.Host, PovHandDepth.Host, SecondarySceneRenderer.Host, SceneRenderBackend.WorldHost
{
    @Unique
    private final FormRenderCommands bbs$formCommands = new FormRenderCommands();

    @Unique
    private final ModelGlowRenderer bbs$modelGlow = new ModelGlowRenderer();

    @Unique
    private final ModelOutlineRenderer bbs$modelOutlines = new ModelOutlineRenderer();

    @Unique
    private final FormLighting bbs$formLighting = new FormLighting();

    @Unique
    private final PovHandDepth bbs$povHandDepth = new PovHandDepth();

    @Unique
    private final SecondarySceneRenderer bbs$secondaryViews = new SecondarySceneRenderer();

    /** The bobbing and the roll of the camera of the game in this frame. */
    @Unique
    private final Matrix4f bbs$worldBob = new Matrix4f();

    /** The projection of the camera of the game in this frame. Iris keeps the bobbing out of it. */
    @Unique
    private final Matrix4f bbs$worldProjection = new Matrix4f();

    @Shadow @Final @Mutable private Camera mainCamera;

    @Shadow @Final private GameRenderState gameRenderState;

    @Shadow @Final private GlobalSettingsUniform globalSettingsUniform;

    @Shadow protected abstract void extractCamera(DeltaTracker ticks, float worldDelta);

    @Override
    public void bbs$renderSecondaryWorld(Camera secondary)
    {
        Minecraft client = Minecraft.getInstance();
        DeltaTracker ticks = client.getDeltaTracker();
        float delta = ticks.getGameTimeDeltaPartialTick(false);
        Camera primary = this.mainCamera;
        /* Terrain is culled once per frame for the primary camera; shader packs re-cull per pass through Iris. */
        boolean recull = !BBSRendering.isIrisShadersEnabled();
        this.mainCamera = secondary;

        try
        {
            if (recull)
            {
                this.bbs$cullTerrain(client, secondary);
            }

            this.extractCamera(ticks, delta);
            this.bbs$placeGlobals(client, delta);
            client.levelExtractor.extract(ticks, secondary, delta);
            ((GameRenderer) (Object) this).renderLevel();
        }
        finally
        {
            this.mainCamera = primary;

            if (recull)
            {
                /* The primary pass must not draw the section lists culled for the secondary view. */
                this.bbs$cullTerrain(client, primary);
            }
        }
    }

    /** The terrain of the game is placed from the camera in here, and the main view writes its own later. */
    @Unique
    private void bbs$placeGlobals(Minecraft client, float delta)
    {
        this.globalSettingsUniform.update(
            this.gameRenderState.windowRenderState.width,
            this.gameRenderState.windowRenderState.height,
            this.gameRenderState.optionsRenderState.glintStrength,
            client.level.getGameTime(),
            delta,
            this.gameRenderState.optionsRenderState.menuBackgroundBlurriness,
            this.gameRenderState.levelRenderState.cameraRenderState.pos,
            this.gameRenderState.optionsRenderState.textureFiltering == TextureFilteringMethod.RGSS
        );
    }

    @Unique
    private void bbs$cullTerrain(Minecraft client, Camera camera)
    {
        if (client.levelRenderer.sectionOcclusionGraph().expectedChunks().isEmpty())
        {
            return;
        }

        client.levelRenderer.clearVisibleSections();
        client.levelRenderer.sectionOcclusionGraph().addSectionsInFrustum(
            camera.getCullFrustum(),
            client.levelRenderer.visibleSections(),
            client.levelRenderer.nearbyVisibleSections()
        );
    }

    @Inject(method = "extract", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
        target = "Lnet/minecraft/client/renderer/LightmapRenderStateExtractor;extract(Lnet/minecraft/client/renderer/state/LightmapRenderState;F)V"))
    private void bbs$renderSecondaryBeforePrimary(CallbackInfo info)
    {
        PanoramaCapture panorama = BBSModClient.getVideoRecorder().getPanorama();

        if (panorama.isOpen())
        {
            /* The state of the world is taken from its camera, so it cannot be taken for other views once the main one is being drawn */
            panorama.render(this.mainCamera);
        }
        else if (!BBSModClient.getVideoRecorder().getMatte().isOpen())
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

    @Inject(method = "mainRenderTarget", at = @At("HEAD"), cancellable = true)
    private void bbs$windowFramebuffer(CallbackInfoReturnable<RenderTarget> cir)
    {
        DetachedWindow window = BBSModClient.getWindows().getActive();
        if (window != null && BBSModClient.getWindows().isRendering() && window.getRenderer().getFramebuffer() != null)
        {
            cir.setReturnValue(window.getRenderer().getFramebuffer());
            return;
        }
        if (Minecraft.getInstance().gameRenderer instanceof SecondarySceneRenderer.Host)
        {
            RenderTarget target = SecondarySceneRenderer.get().getActiveTarget();
            if (target != null) cir.setReturnValue(target);
        }
    }

    @Inject(method = "mainCamera", at = @At("HEAD"), cancellable = true)
    private void bbs$secondaryCamera(CallbackInfoReturnable<Camera> cir)
    {
        if (this.bbs$secondaryViews.isRendering())
        {
            cir.setReturnValue(this.bbs$secondaryViews.getActiveCamera());
        }
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void bbs$beginModelPreviewFrame(CallbackInfo info)
    {
        TransientBufferRing.beginFrame();
        /* What a pass left in the overrides of GlState by mistake does not reach the next frame */
        GlOverrides.reset();
        ModifierFrameClock.advance();
        TextureTweenManager.get().beginFrame();
        if (BBSModClient.getTextures() != null) BBSModClient.getTextures().getModelPreviews().beginFrame();
        /* Upload the white fallback before any render pass opens: Iris shaders pull it while
         * a pass is already open, where RenderPearl rejects texture writes */
        RenderPearlDraw.getWhitePixel();
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void bbs$renderWindows(CallbackInfo info)
    {
        BBSModClient.getWindows().renderAll();
    }

    @ModifyArg(method = "renderLevel", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4f;mul(Lorg/joml/Matrix4fc;)Lorg/joml/Matrix4f;"))
    private Matrix4fc bbs$keepWorldBob(Matrix4fc bob)
    {
        if (!this.bbs$secondaryViews.isRendering())
        {
            this.bbs$worldBob.set(bob);
        }

        return bob;
    }

    /** The nausea of the player is of the camera of the game, and a view that matches it has it in its matrix. */
    @ModifyArg(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ProjectionMatrixBuffer;getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"))
    private Matrix4f bbs$secondaryLens(Matrix4f projection)
    {
        if (this.bbs$secondaryViews.isRendering())
        {
            return projection.set(this.gameRenderState.levelRenderState.cameraRenderState.projectionMatrix);
        }

        this.bbs$worldProjection.set(projection);

        return projection;
    }

    /** Draws the pictures of a transparent video in place of the world. Each one takes its own state of the world, and the one of the camera of the game is put back at the end. */
    @Unique
    private void bbs$renderMatte(MatteCapture matte)
    {
        Minecraft client = Minecraft.getInstance();
        DeltaTracker ticks = client.getDeltaTracker();
        float delta = ticks.getGameTimeDeltaPartialTick(false);
        Matrix4f view = this.mainCamera.getViewRotationMatrix(new Matrix4f());

        if (BBSRendering.isIrisShadersEnabled())
        {
            view.mulLocal(this.bbs$worldBob);
        }

        this.gameRenderState.levelRenderState.reset();

        try (RenderBackend.ProjectionState state = new RenderBackend.ProjectionState())
        {
            matte.render(this.mainCamera, view, this.bbs$worldProjection);
        }
        finally
        {
            this.extractCamera(ticks, delta);
            this.bbs$placeGlobals(client, delta);
        }
    }

    /** The front of the six views, which are drawn already, takes the place of the world. */
    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;render(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;ZLnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;Z)V"))
    private void bbs$showPanorama(LevelRenderer world, GraphicsResourceAllocator allocator, boolean outline, CameraRenderState camera,
        GpuBufferSlice fog, boolean sky, Operation<Void> original)
    {
        PanoramaCapture panorama = BBSModClient.getVideoRecorder().getPanorama();

        if (panorama.isOpen() && !this.bbs$secondaryViews.isRendering())
        {
            panorama.show();
            /* What was taken from the world is dropped once it has been drawn */
            this.gameRenderState.levelRenderState.reset();

            return;
        }

        MatteCapture matte = BBSModClient.getVideoRecorder().getMatte();

        if (matte.isOpen() && !this.bbs$secondaryViews.isRendering())
        {
            this.bbs$renderMatte(matte);

            return;
        }

        original.call(world, allocator, outline, camera, fog, sky);
        ChromaSkyRenderer.fillBehindPack();
    }

    @Inject(method = "render3dHud", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;clearDepthTexture(Lcom/mojang/renderpearl/api/textures/GpuTexture;D)V"))
    private void bbs$composeOutlinesBeforeHand(CallbackInfo info)
    {
        this.bbs$povHandDepth.captureScene();
        if (this.bbs$secondaryViews.isRendering())
        {
            return;
        }

        BBSRendering.onWorldGeometryComplete();
        this.bbs$secondaryViews.renderPrimaryOverlay();
    }

    /** A secondary view has no hand, and what is put over its world still reads the depth. */
    @WrapOperation(method = "render3dHud", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;clearDepthTexture(Lcom/mojang/renderpearl/api/textures/GpuTexture;D)V"))
    private void bbs$keepSecondaryDepth(CommandEncoder encoder, GpuTexture texture, double depth, Operation<Void> original)
    {
        if (!this.bbs$secondaryViews.isRendering())
        {
            original.call(encoder, texture, depth);
        }
    }

    /**
     * This injection cancels bobbing when camera controller takes over
     */
    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    public void onBob(CameraRenderState cameraState, PoseStack matrices, CallbackInfo ci)
    {
        if (BBSModClient.getCameraController().getCurrent() != null
            || PovPlaybackFrame.current(0F) != null
            || FirstPersonHandBobbing.find(Minecraft.getInstance().player, 0F) != null)
        {
            ci.cancel();
        }
    }

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;bobView(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;)V"))
    private void bbs$bobReplayCamera(GameRenderer renderer, CameraRenderState cameraState, PoseStack matrices, Operation<Void> original)
    {
        if (this.bbs$secondaryViews.isRendering())
        {
            return;
        }

        FirstPersonHandBobbing.Sample sample = FirstPersonHandBobbing.findCamera(cameraState.cameraEntityPartialTicks);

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
     * Camera roll and recorded hurt tilt share the normal vanilla/Iris view hook.
     */
    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
    public void onTiltViewWhenHurt(CameraRenderState cameraState, PoseStack matrices, CallbackInfo info)
    {
        /* The roll and the blows are of the camera of the game */
        if (this.bbs$secondaryViews.isRendering())
        {
            info.cancel();

            return;
        }

        Minecraft client = Minecraft.getInstance();
        float tickDelta = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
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

        float strength = client.options.damageTiltStrength().get().floatValue();

        if (frame != null)
        {
            PovCameraShake.apply(matrices, frame, strength);
        }
        else if (cameraState.entityRenderState.isLiving)
        {
            PovCameraShake.apply(matrices, new PovHurtSample(cameraState.entityRenderState.hurtTime,
                cameraState.entityRenderState.hurtDuration, cameraState.entityRenderState.hurtDir,
                cameraState.entityRenderState.isDeadOrDying ? cameraState.entityRenderState.deathTime : 0F), strength);
        }

        info.cancel();
    }

    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    public void onRenderHand(CallbackInfo info)
    {
        ICameraController current = BBSModClient.getCameraController().getCurrent();

        if (this.bbs$secondaryViews.isRendering() || current instanceof PlayCameraController && PovPlaybackFrame.current(0F) == null)
        {
            info.cancel();
        }
    }

    @ModifyExpressionValue(method = "renderItemInHand", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
        target = "Lnet/minecraft/client/renderer/state/gui/GuiRenderState;isHudHidden:Z"))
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
    private void bbs$selectHandDepth(CameraRenderState cameraState, PlayerRenderState playerState, GpuTextureView target, Operation<Void> original)
    {
        float tickDelta = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        try (PovHandDepth.Scope scope = BBSRendering.isIrisShadersEnabled() ? null
            : this.bbs$povHandDepth.beginHands(PovPlaybackFrame.current(tickDelta), false))
        {
            original.call(cameraState, playerState, target);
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
    private void onWorldRenderBegin(CallbackInfo callbackInfo)
    {
        InverseView.set(new Matrix3f().rotation(this.mainCamera.rotation()));

        if (this.bbs$secondaryViews.isRendering())
        {
            return;
        }

        this.bbs$modelOutlines.beginWorld();
        this.bbs$modelGlow.beginWorld();
        this.bbs$povHandDepth.beginWorld(PovPlaybackFrame.current(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false)));
        BBSRendering.onWorldRenderBegin();
    }

    @Inject(at = @At("RETURN"), method = "renderLevel")
    private void onWorldRenderEnd(CallbackInfo callbackInfo)
    {
        if (this.bbs$secondaryViews.isRendering())
        {
            return;
        }

        BBSRendering.onWorldRenderEnd();
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/fog/FogRenderer;endFrame()V"))
    private void onBeforeHudRendering(CallbackInfo info)
    {
        Minecraft client = Minecraft.getInstance();
        boolean shouldRenderLevel = ((GameRenderer) (Object) this).gameRenderState().shouldRenderLevel;

        if (client.isGameLoadFinished() && shouldRenderLevel && client.level != null)
        {
            BBSRendering.onRenderBeforeScreen();
        }
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;render()V", shift = At.Shift.AFTER))
    private void bbs$renderFrameworkScreen(CallbackInfo info)
    {
        if (Minecraft.getInstance().screen instanceof UIScreen screen)
        {
            ReplayHudQueue.clear();
            screen.renderPendingMenu();
        }
        else
        {
            ReplayHudQueue.draw();
        }
    }
}
