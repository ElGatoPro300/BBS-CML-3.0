package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.lighting.BBSDynamicLights;
import mchorse.bbs_mod.client.renderer.ChromaSkyRenderer;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.client.render.BlockRenderLayer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.DefaultFramebufferSet;
import net.minecraft.client.render.FrameGraphBuilder;
import net.minecraft.client.render.FramePass;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.SectionRenderState;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.Handle;
import net.minecraft.client.util.memory.ObjectAllocator;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ColorHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockRenderView;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;

import java.util.EnumMap;
import java.util.List;

@Mixin(WorldRenderer.class)
public class WorldRendererMixin
{
    @Inject(method = "render", at = @At("HEAD"))
    private void bbs$beginDynamicLights(ObjectAllocator allocator, RenderTickCounter tickCounter, boolean renderBlockOutline, Camera camera, Matrix4f positionMatrix, Matrix4f projectionMatrix, Matrix4f frustumMatrix, GpuBufferSlice fogBuffer, Vector4f fogColor, boolean renderSky, CallbackInfo ci)
    {
        if (!SecondarySceneRenderer.get().isRendering() && !BBSRendering.isIrisShadowPass())
        {
            BBSDynamicLights.beginFrame();
        }
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void bbs$endDynamicLights(ObjectAllocator allocator, RenderTickCounter tickCounter, boolean renderBlockOutline, Camera camera, Matrix4f positionMatrix, Matrix4f projectionMatrix, Matrix4f frustumMatrix, GpuBufferSlice fogBuffer, Vector4f fogColor, boolean renderSky, CallbackInfo ci)
    {
        if (!SecondarySceneRenderer.get().isRendering() && !BBSRendering.isIrisShadowPass())
        {
            BBSDynamicLights.endFrame(MinecraftClient.getInstance(), tickCounter.getTickProgress(false));
        }
    }

    @Inject(method = "getLightmapCoordinates(Lnet/minecraft/client/render/WorldRenderer$BrightnessGetter;Lnet/minecraft/world/BlockRenderView;Lnet/minecraft/block/BlockState;Lnet/minecraft/util/math/BlockPos;)I", at = @At("RETURN"), cancellable = true)
    private static void bbs$applyDynamicBlockLight(WorldRenderer.BrightnessGetter brightnessGetter, BlockRenderView world, BlockState state, BlockPos pos, CallbackInfoReturnable<Integer> cir)
    {
        int original = cir.getReturnValue();
        int updated = BBSDynamicLights.applyToPackedLightmap(original, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);

        if (updated != original)
        {
            cir.setReturnValue(updated);
        }
    }
    @Inject(method = "canDrawEntityOutlines", at = @At("HEAD"), cancellable = true)
    private void bbs$skipPrimaryOutlines(CallbackInfoReturnable<Boolean> cir)
    {
        if (SecondarySceneRenderer.get().isRendering())
        {
            cir.setReturnValue(false);
        }
    }
    @Shadow
    public Framebuffer entityOutlineFramebuffer;

    @Shadow
    @Final
    private DefaultFramebufferSet framebufferSet;

    @Unique
    private static SectionRenderState bbs$emptyTerrainState()
    {
        EnumMap<BlockRenderLayer, List<RenderPass.RenderObject<GpuBufferSlice[]>>> layers = new EnumMap<>(BlockRenderLayer.class);

        for (BlockRenderLayer layer : BlockRenderLayer.values())
        {
            layers.put(layer, List.of());
        }

        /* The frame graph and Iris still consume this state when terrain is hidden. */
        return new SectionRenderState(MinecraftClient.getInstance().getTextureManager()
            .getTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE).getGlTextureView(), layers, 0, new GpuBufferSlice[0]);
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void bbs$resizePersistentOutlineTarget(CallbackInfo info)
    {
        /* Frame graph handles are unavailable before render; resize the persistent target only when needed. */
        BBSRendering.resizeFramebuffer(this.entityOutlineFramebuffer);
    }

    @Inject(method = "renderSky", at = @At("HEAD"), cancellable = true)
    public void onRenderSky(FrameGraphBuilder frameGraphBuilder, Camera camera, GpuBufferSlice fogBuffer, CallbackInfo info)
    {
        if (BBSRendering.isChromaSkyEnabled())
        {
            Color color = ChromaSkyRenderer.getActiveColor();
            FramePass pass = frameGraphBuilder.createPass("bbs_chroma_sky");
            Handle<Framebuffer> main = pass.transfer(this.framebufferSet.mainFramebuffer);

            this.framebufferSet.mainFramebuffer = main;
            pass.setRenderer(() -> RenderSystem.getDevice().createCommandEncoder().clearColorTexture(
                main.get().getColorAttachment(),
                ColorHelper.fromFloats(1F, color.r, color.g, color.b)
            ));

            info.cancel();
        }
        else if (this.bbs$isFlatView())
        {
            /* The sky is a small dome around the camera, a parallel view would show a piece of it as a wall */
            info.cancel();
        }
    }

    @Inject(method = "renderClouds(Lnet/minecraft/client/render/FrameGraphBuilder;Lnet/minecraft/client/option/CloudRenderMode;Lnet/minecraft/util/math/Vec3d;JFIF)V", at = @At("HEAD"), cancellable = true)
    private void bbs$chromaClouds(FrameGraphBuilder frameGraphBuilder, CloudRenderMode renderMode, Vec3d cameraPos, long time, float tickProgress, int color, float cloudHeight, CallbackInfo info)
    {
        if (BBSRendering.isChromaSkyEnabled() && !BBSRendering.isChromaSkyClouds() || this.bbs$isFlatView())
        {
            if (this.framebufferSet.cloudsFramebuffer != null)
            {
                FramePass pass = frameGraphBuilder.createPass("bbs_chroma_clouds");
                Handle<Framebuffer> clouds = pass.transfer(this.framebufferSet.cloudsFramebuffer);

                this.framebufferSet.cloudsFramebuffer = clouds;
                pass.setRenderer(() -> RenderSystem.getDevice().createCommandEncoder().clearColorTexture(
                    clouds.get().getColorAttachment(),
                    0
                ));
            }

            info.cancel();
        }
    }

    /** Shader packs draw their own sky. */
    @Unique
    private boolean bbs$isFlatView()
    {
        return SecondarySceneRenderer.get().isFlat() && !BBSRendering.isIrisShadersEnabled();
    }

    @Inject(method = "renderBlockLayers", at = @At("HEAD"), cancellable = true)
    public void onRenderBlockLayers(Matrix4fc positionMatrix, double cameraX, double cameraY, double cameraZ, CallbackInfoReturnable<SectionRenderState> info)
    {
        if (BBSRendering.isChromaSkyEnabled() && !BBSRendering.isChromaSkyTerrain())
        {
            Matrix4f pos = new Matrix4f(positionMatrix);
            BBSRendering.onRenderChunkLayer(pos);

            info.setReturnValue(bbs$emptyTerrainState());
        }
    }

    @Inject(method = "setupFrustum", at = @At("HEAD"))
    private void onSetupFrustum(Matrix4f positionMatrix, Matrix4f projectionMatrix, Vec3d pos, CallbackInfoReturnable<Frustum> info)
    {
        BBSRendering.camera.set(positionMatrix);
    }

    @Inject(at = @At("RETURN"), method = "loadEntityOutlinePostProcessor")
    private void onLoadEntityOutlineShader(CallbackInfo info)
    {
        BBSRendering.resizeExtraFramebuffers();
    }

    @Inject(at = @At("RETURN"), method = "onResized")
    private void onResized(int width, int height, CallbackInfo info)
    {
        if (this.entityOutlineFramebuffer == null)
        {
            return;
        }

        BBSRendering.resizeExtraFramebuffers();
    }
}
