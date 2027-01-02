package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.camera.clips.misc.SkyCurves;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.lighting.BBSDynamicLights;
import mchorse.bbs_mod.client.render.DeferredWorldDraws;
import mchorse.bbs_mod.client.render.SolidFeaturesStage;
import mchorse.bbs_mod.client.renderer.SkyPictureRenderer;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;
import mchorse.bbs_mod.utils.iris.IrisUtils;

import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.OptionsRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.state.level.SkyRenderState;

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
import com.llamalad7.mixinextras.sugar.Local;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.joml.Vector4fc;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.framegraph.FramePass;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;

import java.util.Optional;
import java.util.OptionalDouble;

@Mixin(LevelRenderer.class)
public class WorldRendererMixin
{
    /** How many blocks the clouds move in a tick, and after how many they are at the same place. */
    @Unique
    private static final double BBS$CLOUDS_SPEED = 0.03D;
    @Unique
    private static final double BBS$CLOUDS_PERIOD = 3072D;

    @Inject(method = "render", at = @At("HEAD"))
    private void bbs$beginDynamicLights(CallbackInfo ci)
    {
        if (!SecondarySceneRenderer.get().isRendering() && !BBSRendering.isIrisShadowPass())
        {
            BBSDynamicLights.beginFrame();
        }
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void bbs$endDynamicLights(CallbackInfo ci)
    {
        if (!SecondarySceneRenderer.get().isRendering() && !BBSRendering.isIrisShadowPass())
        {
            Minecraft client = Minecraft.getInstance();

            BBSDynamicLights.endFrame(client, client.getDeltaTracker().getGameTimeDeltaPartialTick(false));
        }
    }

    @Shadow
    @Final
    private RenderTarget entityOutlineTarget;

    @Shadow
    @Final
    private LevelTargetBundle targets;

    @Shadow
    @Final
    private LevelRenderState levelRenderState;

    @Shadow
    @Final
    private OptionsRenderState optionsRenderState;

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
        SolidFeaturesStage.reset();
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

    /**
     * Splits the main pass so BBS draws between solid and classic translucent geometry.
     * Applied after Iris's default-order wrapper so BBS runs outside it, before Iris
     * copies opaque depth and executes the shader pack's deferred passes.
     */
    @WrapOperation(method = "lambda$addMainPass$0", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;executeClassicTransparency(Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender$ImprovedFogTextures;Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;Lcom/mojang/renderpearl/api/commands/RenderPass;Z)V"), order = 1100)
    private void bbs$runSolidFeaturesStage(LevelRenderer renderer, ChunkSectionsToRender sections, ChunkSectionsToRender.ImprovedFogTextures fogTextures, FeatureRenderDispatcher.PreparedFrame frame, RenderPass pass, boolean flag,
        Operation<Void> original, @Local RenderTarget target, @Local RenderPass mainPass)
    {
        if (!SolidFeaturesStage.hasPending())
        {
            original.call(renderer, sections, fogTextures, frame, pass, flag);

            return;
        }

        /* Vanilla closes its pass again afterwards; closing a render pass is idempotent. */
        pass.close();

        Framebuffer.bindMinecraft(target);

        try
        {
            SolidFeaturesStage.run();
        }
        finally
        {
            Framebuffer.unbindCurrent();
        }

        /* Iris splits the same pass: when its wrapper runs inside this one it reopens the pass itself, but only with a shader pack active. */
        if (BBSRendering.isIrisLoaded() && pass == mainPass && IrisUtils.reopensTranslucentPass())
        {
            original.call(renderer, sections, fogTextures, frame, pass, flag);

            return;
        }

        try (RenderPass translucent = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
            () -> "BBS translucent terrain", RenderPassLayouts.COLOR_DEPTH, target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty()))
        {
            RenderSystem.bindDefaultUniforms(translucent);

            if (this.targets.waterMask != null)
            {
                RenderTarget waterMask = this.targets.waterMask.get();

                if (waterMask != null && waterMask.getColorTextureView() != null)
                {
                    translucent.setUniform("WaterMaskSampler", waterMask.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
                }
            }

            original.call(renderer, sections, fogTextures, frame, translucent, flag);
        }
    }

    /** With order independent transparency the main pass is closed before translucency. */
    @Inject(method = "lambda$addMainPass$0", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;executeOit(Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;Z)V"))
    private void bbs$runSolidFeaturesStageOit(CallbackInfo info, @Local RenderTarget target)
    {
        if (!SolidFeaturesStage.hasPending())
        {
            return;
        }

        Framebuffer.bindMinecraft(target);

        try
        {
            SolidFeaturesStage.run();
        }
        finally
        {
            Framebuffer.unbindCurrent();
        }
    }

    /** Only with the improved fog, which needs a picture of the sky alone. */
    @Inject(method = "addSkyPass", at = @At("HEAD"), cancellable = true)
    public void onRenderSky(FrameGraphBuilder frameGraphBuilder, GpuBufferSlice fogBuffer, CallbackInfo info)
    {
        if (this.bbs$hasSky())
        {
            return;
        }

        FramePass pass = frameGraphBuilder.addPass("bbs_sky");

        this.targets.sky = pass.readsAndWrites(this.targets.sky);
        pass.executes(() -> this.bbs$fillSky(this.targets.sky.get()));
        info.cancel();
    }

    /** Without it the sky goes in the same pass as what covers it. */
    @WrapOperation(method = "lambda$addMainPass$0", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SkyRenderer;render(Lnet/minecraft/client/renderer/state/level/SkyRenderState;Lcom/mojang/renderpearl/api/commands/RenderPass;Lorg/joml/Vector4f;)V"))
    private void bbs$renderSky(SkyRenderer sky, SkyRenderState state, RenderPass pass, Vector4f fog, Operation<Void> original)
    {
        if (this.bbs$hasSky())
        {
            original.call(sky, state, pass, fog);
        }
    }

    /** A picture can not be drawn in a pass that is open: it is there when the pass begins, which does not clear it then. */
    @ModifyArg(method = "lambda$addMainPass$0", index = 3, at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;createRenderPass(Ljava/util/function/Supplier;Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/Optional;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/OptionalDouble;)Lcom/mojang/renderpearl/api/commands/RenderPass;"))
    private Optional<Vector4fc> bbs$drawSkyPicture(Optional<Vector4fc> clear)
    {
        if (this.optionsRenderState.improvedFog || !this.bbs$hasSkyPicture())
        {
            return clear;
        }

        this.bbs$fillSky(this.targets.main.get());

        return Optional.empty();
    }

    /** What there is in place of the sky of the game: one color, with a picture over it when there is one. */
    @Unique
    private void bbs$fillSky(RenderTarget target)
    {
        /* The fog has the color of the chroma sky */
        RenderSystem.getDevice().createCommandEncoder().clearColorTexture(target.getColorTexture(), this.levelRenderState.cameraRenderState.fogData.color);

        if (this.bbs$hasSkyPicture())
        {
            SkyPictureRenderer.render(target, new Matrix4f(BBSRendering.getProjectionMatrix()));
        }
    }

    /** The sky is a small dome around the camera: a parallel view would show a piece of it as a wall. Shader packs draw their own sky, and nobody else covers the upper part of it. */
    @Unique
    private boolean bbs$hasSky()
    {
        return (!BBSRendering.isChromaSkyEnabled() || BBSRendering.isIrisShadersEnabled()) && !this.bbs$isFlatView() && !this.bbs$hasSkyPicture();
    }

    /** Shader packs draw their own sky. */
    @Unique
    private boolean bbs$hasSkyPicture()
    {
        return !BBSRendering.isChromaSkyEnabled() && !this.bbs$isFlatView() && !BBSRendering.isIrisShadersEnabled() && SkyPictureRenderer.isShown();
    }

    @WrapOperation(method = "executeClassicTransparency", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/CloudRenderer;render(Lnet/minecraft/client/CloudStatus;Lcom/mojang/renderpearl/api/commands/RenderPass;)V"))
    private void bbs$chromaClouds(CloudRenderer clouds, CloudStatus status, RenderPass pass, Operation<Void> original)
    {
        if ((!BBSRendering.isChromaSkyEnabled() || BBSRendering.isChromaSkyClouds()) && !this.bbs$isFlatView() && !this.bbs$areCloudsHidden())
        {
            original.call(clouds, status, pass);
        }
    }

    @Unique
    private boolean bbs$areCloudsHidden()
    {
        Double shown = BBSRendering.getSkyNumber(SkyCurves.CLOUDS);

        return shown != null && shown == 0D;
    }

    /** Sodium and Iris draw clouds of their own, from the same time. */
    @ModifyArg(method = "prepareTranslucents", index = 5, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/CloudRenderer;prepare(ILnet/minecraft/client/CloudStatus;FILnet/minecraft/world/phys/Vec3;JF)V"))
    private long bbs$moveClouds(long time)
    {
        double ticks = bbs$getCloudsTicks();

        return Double.isNaN(ticks) ? time : (long) ticks;
    }

    @ModifyArg(method = "prepareTranslucents", index = 6, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/CloudRenderer;prepare(ILnet/minecraft/client/CloudStatus;FILnet/minecraft/world/phys/Vec3;JF)V"))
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

    @WrapOperation(method = {"executeSolid", "executeClassicTransparency"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderGroup(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayerGroup;Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/renderpearl/api/textures/GpuSampler;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender$ImprovedFogTextures;ZZ)V"))
    private void bbs$renderChromaTerrain(ChunkSectionsToRender sections, ChunkSectionLayerGroup group, RenderPass pass, GpuSampler sampler, GpuTextureView view, ChunkSectionsToRender.ImprovedFogTextures fogTextures, boolean flag1, boolean flag2, Operation<Void> original)
    {
        if (!BBSRendering.isChromaSkyEnabled() || BBSRendering.isChromaSkyTerrain())
        {
            original.call(sections, group, pass, sampler, view, fogTextures, flag1, flag2);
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
