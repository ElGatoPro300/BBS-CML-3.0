package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.lighting.BBSDynamicLights;
import mchorse.bbs_mod.client.render.DeferredWorldDraws;
import mchorse.bbs_mod.client.render.SolidFeaturesStage;
import mchorse.bbs_mod.client.renderer.ChromaSkyRenderer;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.iris.IrisUtils;

import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.LevelRenderState;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import org.joml.Vector4f;

import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.framegraph.FramePass;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.ResourceHandle;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import java.util.Optional;
import java.util.OptionalDouble;

@Mixin(LevelRenderer.class)
public class WorldRendererMixin
{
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

    @Inject(method = "addSkyPass", at = @At("HEAD"), cancellable = true)
    public void onRenderSky(FrameGraphBuilder frameGraphBuilder, GpuBufferSlice fogBuffer, CallbackInfo info)
    {
        if (BBSRendering.isChromaSkyEnabled())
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
    }

    @WrapOperation(method = "executeClassicTransparency", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/CloudRenderer;render(Lnet/minecraft/client/CloudStatus;Lcom/mojang/renderpearl/api/commands/RenderPass;)V"))
    private void bbs$chromaClouds(CloudRenderer clouds, CloudStatus status, RenderPass pass, Operation<Void> original)
    {
        if ((!BBSRendering.isChromaSkyEnabled() || BBSRendering.isChromaSkyClouds()) && !this.bbs$isFlatView())
        {
            original.call(clouds, status, pass);
        }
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
