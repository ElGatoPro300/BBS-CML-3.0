package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.render.BlockRenderLayer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.FrameGraphBuilder;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.SectionRenderState;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.util.math.Vec3d;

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

import org.lwjgl.opengl.GL11;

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
            Integer fromCurve = BBSRendering.getChromaSkyColorArgb();
            int argb = fromCurve != null ? fromCurve : BBSSettings.chromaSkyColor.get();
            Color color = Color.rgba(argb);

            GL11.glClearColor(color.r, color.g, color.b, 1F);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);

            info.cancel();
        }
    }

    @Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true)
    private void bbs$chromaClouds(CallbackInfo info)
    {
        if (BBSRendering.isChromaSkyEnabled() && !BBSRendering.isChromaSkyClouds())
        {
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
