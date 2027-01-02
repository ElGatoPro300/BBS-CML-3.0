package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.camera.clips.misc.SkyCurves;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.lighting.BBSDynamicLights;
import mchorse.bbs_mod.client.renderer.ChromaSkyRenderer;
import mchorse.bbs_mod.client.renderer.SkyPictureRenderer;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.Camera;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.framegraph.FramePass;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.resource.ResourceHandle;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;

import java.util.EnumMap;
import java.util.List;

@Mixin(LevelRenderer.class)
public class WorldRendererMixin
{
    /** How many blocks the clouds move in a tick, and after how many they are at the same place. */
    @Unique
    private static final double BBS$CLOUDS_SPEED = 0.03D;
    @Unique
    private static final double BBS$CLOUDS_PERIOD = 3072D;

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void bbs$beginDynamicLights(GraphicsResourceAllocator allocator, DeltaTracker tickCounter, boolean renderBlockOutline, Camera camera, Matrix4f positionMatrix, Matrix4f projectionMatrix, Matrix4f frustumMatrix, GpuBufferSlice fogBuffer, Vector4f fogColor, boolean renderSky, CallbackInfo ci)
    {
        if (!SecondarySceneRenderer.get().isRendering() && !BBSRendering.isIrisShadowPass())
        {
            BBSDynamicLights.beginFrame();
        }
    }

    @Inject(method = "renderLevel", at = @At("TAIL"))
    private void bbs$endDynamicLights(GraphicsResourceAllocator allocator, DeltaTracker tickCounter, boolean renderBlockOutline, Camera camera, Matrix4f positionMatrix, Matrix4f projectionMatrix, Matrix4f frustumMatrix, GpuBufferSlice fogBuffer, Vector4f fogColor, boolean renderSky, CallbackInfo ci)
    {
        if (!SecondarySceneRenderer.get().isRendering() && !BBSRendering.isIrisShadowPass())
        {
            BBSDynamicLights.endFrame(Minecraft.getInstance(), tickCounter.getGameTimeDeltaPartialTick(false));
        }
    }

    @Inject(method = "getLightCoords(Lnet/minecraft/client/renderer/LevelRenderer$BrightnessGetter;Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)I", at = @At("RETURN"), cancellable = true)
    private static void bbs$applyDynamicBlockLight(LevelRenderer.BrightnessGetter brightnessGetter, BlockAndTintGetter world, BlockState state, BlockPos pos, CallbackInfoReturnable<Integer> cir)
    {
        int original = cir.getReturnValue();
        int updated = BBSDynamicLights.applyToPackedLightmap(original, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);

        if (updated != original)
        {
            cir.setReturnValue(updated);
        }
    }
    @Inject(method = "shouldShowEntityOutlines", at = @At("HEAD"), cancellable = true)
    private void bbs$skipPrimaryOutlines(CallbackInfoReturnable<Boolean> cir)
    {
        if (SecondarySceneRenderer.get().isRendering())
        {
            cir.setReturnValue(false);
        }
    }
    @Shadow
    public RenderTarget entityOutlineTarget;

    @Shadow
    @Final
    private LevelTargetBundle targets;

    @Unique
    private static ChunkSectionsToRender bbs$emptyTerrainState()
    {
        EnumMap<ChunkSectionLayer, List<RenderPass.Draw<GpuBufferSlice[]>>> layers = new EnumMap<>(ChunkSectionLayer.class);

        for (ChunkSectionLayer layer : ChunkSectionLayer.values())
        {
            layers.put(layer, List.of());
        }

        /* The frame graph and Iris still consume this state when terrain is hidden. */
        return new ChunkSectionsToRender(Minecraft.getInstance().getTextureManager()
            .getTexture(TextureAtlas.LOCATION_BLOCKS).getTextureView(), layers, 0, new GpuBufferSlice[0]);
    }

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void bbs$resizePersistentOutlineTarget(CallbackInfo info)
    {
        /* Frame graph handles are unavailable before render; resize the persistent target only when needed. */
        BBSRendering.resizeFramebuffer(this.entityOutlineTarget);
    }

    @Inject(method = "addSkyPass", at = @At("HEAD"), cancellable = true)
    public void onRenderSky(FrameGraphBuilder frameGraphBuilder, Camera camera, GpuBufferSlice fogBuffer, CallbackInfo info)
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
                ARGB.colorFromFloat(1F, color.r, color.g, color.b)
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

    @Inject(method = "addCloudsPass(Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;Lnet/minecraft/client/CloudStatus;Lnet/minecraft/world/phys/Vec3;JFIF)V", at = @At("HEAD"), cancellable = true)
    private void bbs$chromaClouds(FrameGraphBuilder frameGraphBuilder, CloudStatus renderMode, Vec3 cameraPos, long time, float tickProgress, int color, float cloudHeight, CallbackInfo info)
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
                    0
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
    @ModifyArg(method = "renderLevel", index = 3, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/LevelRenderer;addCloudsPass(Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;Lnet/minecraft/client/CloudStatus;Lnet/minecraft/world/phys/Vec3;JFIF)V"))
    private long bbs$moveClouds(long time)
    {
        double ticks = bbs$getCloudsTicks();

        return Double.isNaN(ticks) ? time : (long) ticks;
    }

    @ModifyArg(method = "renderLevel", index = 4, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/LevelRenderer;addCloudsPass(Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;Lnet/minecraft/client/CloudStatus;Lnet/minecraft/world/phys/Vec3;JFIF)V"))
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

    @Inject(method = "prepareChunkRenders", at = @At("HEAD"), cancellable = true)
    public void onRenderBlockLayers(Matrix4fc positionMatrix, double cameraX, double cameraY, double cameraZ, CallbackInfoReturnable<ChunkSectionsToRender> info)
    {
        if (BBSRendering.isChromaSkyEnabled() && !BBSRendering.isChromaSkyTerrain())
        {
            info.setReturnValue(bbs$emptyTerrainState());
        }
    }

    @Inject(method = "prepareCullFrustum", at = @At("HEAD"))
    private void onSetupFrustum(Matrix4f positionMatrix, Matrix4f projectionMatrix, Vec3 pos, CallbackInfoReturnable<Frustum> info)
    {
        BBSRendering.camera.set(positionMatrix);
    }

    @Inject(at = @At("RETURN"), method = "initOutline")
    private void onLoadEntityOutlineShader(CallbackInfo info)
    {
        BBSRendering.resizeExtraFramebuffers();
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
