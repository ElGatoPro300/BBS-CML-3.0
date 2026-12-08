package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.ChromaSkyRenderer;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.client.render.BlockRenderLayer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.DefaultFramebufferSet;
import net.minecraft.client.render.FrameGraphBuilder;
import net.minecraft.client.render.FramePass;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.SectionRenderState;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.Handle;
import net.minecraft.util.math.ColorHelper;
import net.minecraft.util.math.Vec3d;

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

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;

import java.util.EnumMap;
import java.util.List;

@Mixin(WorldRenderer.class)
public class WorldRendererMixin
{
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
    }

    @Inject(method = "renderClouds(Lnet/minecraft/client/render/FrameGraphBuilder;Lnet/minecraft/client/option/CloudRenderMode;Lnet/minecraft/util/math/Vec3d;JFIF)V", at = @At("HEAD"), cancellable = true)
    private void bbs$chromaClouds(FrameGraphBuilder frameGraphBuilder, CloudRenderMode renderMode, Vec3d cameraPos, long time, float tickProgress, int color, float cloudHeight, CallbackInfo info)
    {
        if (BBSRendering.isChromaSkyEnabled() && !BBSRendering.isChromaSkyClouds())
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
