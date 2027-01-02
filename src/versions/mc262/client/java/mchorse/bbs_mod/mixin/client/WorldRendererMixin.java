package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.camera.clips.misc.SkyCurves;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.lighting.BBSDynamicLights;
import mchorse.bbs_mod.client.render.DeferredWorldDraws;
import mchorse.bbs_mod.client.renderer.ChromaSkyRenderer;
import mchorse.bbs_mod.client.renderer.SkyPictureRenderer;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.CloudStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.framegraph.FramePass;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.resource.ResourceHandle;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuSampler;

@Mixin(LevelRenderer.class)
public class WorldRendererMixin
{
    /** How many blocks the clouds move in a tick, and after how many they are at the same place. */
    @Unique
    private static final double BBS$CLOUDS_SPEED = 0.03D;
    @Unique
    private static final double BBS$CLOUDS_PERIOD = 3072D;

    @Inject(method = "render", at = @At("HEAD"))
    private void bbs$beginDynamicLights(GraphicsResourceAllocator allocator, DeltaTracker deltaTracker, boolean renderBlockOutline, CameraRenderState cameraState, Matrix4fc modelViewMatrix, GpuBufferSlice terrainFog, Vector4f fogColor, boolean shouldRenderSky, CallbackInfo ci)
    {
        if (!SecondarySceneRenderer.get().isRendering() && !BBSRendering.isIrisShadowPass())
        {
            BBSDynamicLights.beginFrame();
        }
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void bbs$endDynamicLights(GraphicsResourceAllocator allocator, DeltaTracker deltaTracker, boolean renderBlockOutline, CameraRenderState cameraState, Matrix4fc modelViewMatrix, GpuBufferSlice terrainFog, Vector4f fogColor, boolean shouldRenderSky, CallbackInfo ci)
    {
        if (!SecondarySceneRenderer.get().isRendering() && !BBSRendering.isIrisShadowPass())
        {
            BBSDynamicLights.endFrame(Minecraft.getInstance(), deltaTracker.getGameTimeDeltaPartialTick(false));
        }
    }

    @Shadow
    @Final
    private RenderTarget entityOutlineTarget;

    @Shadow
    @Final
    private LevelTargetBundle targets;

    @Inject(method = "render", at = @At("HEAD"))
    private void bbs$resizePersistentOutlineTarget(CallbackInfo info)
    {
        /* Frame graph handles are unavailable before render; resize the persistent target only when needed. */
        BBSRendering.resizeFramebuffer(this.entityOutlineTarget);
    }

    @ModifyVariable(method = "submitFeatures", at = @At("HEAD"), argsOnly = true)
    private boolean bbs$skipPrimaryOutlines(boolean renderOutline)
    {
        return renderOutline && !SecondarySceneRenderer.get().isRendering();
    }

    @Inject(method = "submitFeatures", at = @At("HEAD"))
    private void bbs$beginDeferredDraws(LevelRenderState levelRenderState, SubmitNodeCollector collector, boolean renderOutline, CallbackInfo info)
    {
        DeferredWorldDraws.beginCollecting();
    }

    /** Custom geometry callbacks run while the frame prepares, still before the main pass. */
    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher;prepareFrame(Lnet/minecraft/client/renderer/SubmitNodeStorage;)Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;"))
    private FeatureRenderDispatcher.PreparedFrame bbs$endDeferredDraws(FeatureRenderDispatcher dispatcher, SubmitNodeStorage storage, Operation<FeatureRenderDispatcher.PreparedFrame> original)
    {
        try
        {
            return original.call(dispatcher, storage);
        }
        finally
        {
            DeferredWorldDraws.endCollecting();
        }
    }

    @Inject(method = "addSkyPass", at = @At("HEAD"), cancellable = true)
    public void onRenderSky(FrameGraphBuilder frameGraphBuilder, CameraRenderState cameraState, GpuBufferSlice fogBuffer, CallbackInfo info)
    {
        /* Shader packs draw their own sky, and here nobody else covers the upper part of it */
        if (BBSRendering.isChromaSkyEnabled() && !BBSRendering.isIrisShadersEnabled())
        {
            Color color = ChromaSkyRenderer.getActiveColor();
            FramePass pass = frameGraphBuilder.addPass("bbs_chroma_sky");
            ResourceHandle<RenderTarget> main = pass.readsAndWrites(this.targets.main);

            this.targets.main = main;
            pass.executes(() -> RenderSystem.getDevice().createCommandEncoder().clearColorTexture(
                main.get().getColorTexture(),
                new Vector4f(color.r, color.g, color.b, 1F)
            ));

            info.cancel();
        }
        else if (this.bbs$isFlatView())
        {
            /* The sky is a small dome around the camera, a parallel view would show a piece of it as a wall */
            info.cancel();
        }
        else if (!BBSRendering.isIrisShadersEnabled() && SkyPictureRenderer.isShown())
        {
            /* Shader packs draw their own sky */
            FramePass pass = frameGraphBuilder.addPass("bbs_sky_picture");
            ResourceHandle<RenderTarget> main = pass.readsAndWrites(this.targets.main);

            this.targets.main = main;
            pass.executes(() -> SkyPictureRenderer.render(main.get(), new Matrix4f(BBSRendering.getProjectionMatrix())));

            info.cancel();
        }
    }

    @Inject(method = "addCloudsPass(Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;Lnet/minecraft/client/CloudStatus;Lnet/minecraft/world/phys/Vec3;JFIFI)V", at = @At("HEAD"), cancellable = true)
    private void bbs$chromaClouds(FrameGraphBuilder frameGraphBuilder, CloudStatus cloudStatus, Vec3 cameraPosition, long gameTime, float partialTick, int cloudColor, float cloudHeight, int cloudRange, CallbackInfo info)
    {
        if (BBSRendering.isChromaSkyEnabled() && !BBSRendering.isChromaSkyClouds() || this.bbs$isFlatView() || this.bbs$areCloudsHidden())
        {
            if (this.targets.clouds != null)
            {
                FramePass pass = frameGraphBuilder.addPass("bbs_chroma_clouds");
                ResourceHandle<RenderTarget> clouds = pass.readsAndWrites(this.targets.clouds);

                this.targets.clouds = clouds;
                pass.executes(() -> RenderSystem.getDevice().createCommandEncoder().clearColorTexture(
                    clouds.get().getColorTexture(),
                    new Vector4f(0F, 0F, 0F, 0F)
                ));
            }

            info.cancel();
        }
    }

    @Unique
    private boolean bbs$areCloudsHidden()
    {
        Double shown = BBSRendering.getSkyNumber(SkyCurves.CLOUDS);

        return shown != null && shown == 0D;
    }

    /** Sodium and Iris draw clouds of their own, from the same time. */
    @ModifyArg(method = "render", index = 3, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/LevelRenderer;addCloudsPass(Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;Lnet/minecraft/client/CloudStatus;Lnet/minecraft/world/phys/Vec3;JFIFI)V"))
    private long bbs$moveClouds(long time)
    {
        double ticks = bbs$getCloudsTicks();

        return Double.isNaN(ticks) ? time : (long) ticks;
    }

    @ModifyArg(method = "render", index = 4, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/LevelRenderer;addCloudsPass(Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;Lnet/minecraft/client/CloudStatus;Lnet/minecraft/world/phys/Vec3;JFIFI)V"))
    private float bbs$moveCloudsBetweenTicks(float delta)
    {
        double ticks = bbs$getCloudsTicks();

        return Double.isNaN(ticks) ? delta : (float) (ticks - (long) ticks);
    }

    /** @return when the game has the clouds where the film wants them, or NaN when it wants nothing */
    @Unique
    private static double bbs$getCloudsTicks()
    {
        Double offset = BBSRendering.getSkyNumber(SkyCurves.CLOUDS_OFFSET);

        return offset == null ? Double.NaN : (offset - Math.floor(offset / BBS$CLOUDS_PERIOD) * BBS$CLOUDS_PERIOD) / BBS$CLOUDS_SPEED;
    }

    /** Shader packs draw their own sky. */
    @Unique
    private boolean bbs$isFlatView()
    {
        return SecondarySceneRenderer.get().isFlat() && !BBSRendering.isIrisShadersEnabled();
    }

    @WrapOperation(method = "lambda$addMainPass$0", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderGroup(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayerGroup;Lcom/mojang/blaze3d/textures/GpuSampler;)V"))
    private void bbs$renderChromaTerrain(ChunkSectionsToRender sections, ChunkSectionLayerGroup group, GpuSampler sampler, Operation<Void> original)
    {
        if (!BBSRendering.isChromaSkyEnabled() || BBSRendering.isChromaSkyTerrain())
        {
            original.call(sections, group, sampler);
        }
    }

    @Inject(at = @At("RETURN"), method = "resize")
    private void onResized(int width, int height, CallbackInfo info)
    {
        if (this.entityOutlineTarget == null)
        {
            return;
        }

        BBSRendering.resizeExtraFramebuffers();
    }
}
