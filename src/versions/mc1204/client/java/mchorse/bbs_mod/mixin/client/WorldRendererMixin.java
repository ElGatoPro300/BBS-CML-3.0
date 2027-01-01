package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.lighting.BBSDynamicLights;
import mchorse.bbs_mod.platform.WorldContexts;
import mchorse.bbs_mod.ui.film.views.MatteWorld;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import org.lwjgl.opengl.GL11;

@Mixin(LevelRenderer.class)
public class WorldRendererMixin
{
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void bbs$captureDiffuseView(PoseStack matrices, float tickDelta, long limitTime, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer, LightTexture lightmapTextureManager, Matrix4f projectionMatrix, CallbackInfo ci)
    {
        if (!BBSRendering.isIrisShadowPass())
        {
            BBSRendering.camera.set(matrices.last().pose());

            if (!SecondarySceneRenderer.get().isRendering())
            {
                BBSDynamicLights.beginFrame();
            }
        }
    }

    @Inject(method = "renderLevel", at = @At("TAIL"))
    private void bbs$endDynamicLights(PoseStack matrices, float tickDelta, long limitTime, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer, LightTexture lightmapTextureManager, Matrix4f projectionMatrix, CallbackInfo ci)
    {
        if (!SecondarySceneRenderer.get().isRendering() && !BBSRendering.isIrisShadowPass())
        {
            BBSDynamicLights.endFrame(Minecraft.getInstance(), tickDelta);
        }
    }

    @Inject(method = "getLightCoords(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)I", at = @At("RETURN"), cancellable = true)
    private static void bbs$applyDynamicBlockLight(BlockAndTintGetter world, BlockState state, BlockPos pos, CallbackInfoReturnable<Integer> cir)
    {
        int original = cir.getReturnValue();
        int updated = BBSDynamicLights.applyToPackedLightmap(original, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);

        if (updated != original)
        {
            cir.setReturnValue(updated);
        }
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE",
        target = "Lcom/mojang/blaze3d/systems/RenderSystem;getModelViewStack()Lcom/mojang/blaze3d/vertex/PoseStack;"))
    private void bbs$restoreEntityViewport(CallbackInfo ci)
    {
        SecondarySceneRenderer renderer = SecondarySceneRenderer.get();

        if (renderer.isRendering() && !BBSRendering.isIrisShadersEnabled())
        {
            /* Outline and fabulous buffers use the primary window dimensions. */
            renderer.getActiveTarget().bindWrite(true);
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

    @ModifyVariable(method = "renderSky(Lcom/mojang/blaze3d/vertex/PoseStack;Lorg/joml/Matrix4f;FLnet/minecraft/client/Camera;ZLjava/lang/Runnable;)V",
        at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private PoseStack bbs$rotateSkyView(PoseStack view)
    {
        float degrees = BBSRendering.getSunPathRotationDegrees();

        if (degrees == 0F)
        {
            return view;
        }

        PoseStack rotated = new PoseStack();
        rotated.last().pose().set(view.last().pose());
        rotated.last().normal().set(view.last().normal());
        rotated.mulPose(Axis.YP.rotationDegrees(degrees));

        return rotated;
    }

    @Shadow
    public RenderTarget entityTarget;

    @Inject(method = "renderSky(Lcom/mojang/blaze3d/vertex/PoseStack;Lorg/joml/Matrix4f;FLnet/minecraft/client/Camera;ZLjava/lang/Runnable;)V", at = @At("HEAD"), cancellable = true)
    public void onRenderSky(CallbackInfo info)
    {
        if (BBSRendering.isChromaSkyEnabled())
        {
            Integer fromCurve = BBSRendering.getChromaSkyColorArgb();
            int argb = fromCurve != null ? fromCurve : BBSSettings.chromaSkyColor.get();
            Color color = Color.rgba(argb);

            GL11.glClearColor(color.r, color.g, color.b, 1F);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
            RenderSystem.setShaderFogColor(color.r, color.g, color.b, 1F);

            info.cancel();
        }
        else if (this.bbs$isFlatView())
        {
            /* The sky is a small dome around the camera, a parallel view would show a piece of it as a wall */
            info.cancel();
        }
    }

    @Inject(method = "renderSnowAndRain", at = @At("HEAD"), cancellable = true)
    private void bbs$matteWeather(CallbackInfo info)
    {
        MatteWorld world = MatteWorld.current();

        if (world != null && world.hidesWeather())
        {
            info.cancel();
        }
    }

    @Inject(method = "renderClouds(Lcom/mojang/blaze3d/vertex/PoseStack;Lorg/joml/Matrix4f;FDDD)V", at = @At("HEAD"), cancellable = true)
    private void bbs$chromaClouds(CallbackInfo info)
    {
        if (BBSRendering.isChromaSkyEnabled() && !BBSRendering.isChromaSkyClouds() || this.bbs$isFlatView()) info.cancel();
    }

    /** Shader packs draw their own sky. */
    @Unique
    private boolean bbs$isFlatView()
    {
        return SecondarySceneRenderer.get().isFlat() && !BBSRendering.isIrisShadersEnabled();
    }

    @Inject(method = "renderSectionLayer", at = @At("HEAD"), cancellable = true)
    public void onRenderLayer(RenderType renderLayer, PoseStack matrices, double cameraX, double cameraY, double cameraZ, Matrix4f positionMatrix, CallbackInfo info)
    {
        if (BBSRendering.isChromaSkyEnabled() && !BBSRendering.isChromaSkyTerrain())
        {
            if (renderLayer == RenderType.solid())
            {
                BBSRendering.onRenderChunkLayer(WorldContexts.ofLayer(matrices));
            }

            info.cancel();
        }
    }

    @Inject(method = "renderSectionLayer", at = @At("TAIL"))
    public void onRenderChunkLayer(RenderType layer, PoseStack stack, double x, double y, double z, Matrix4f positionMatrix, CallbackInfo info)
    {
        if (layer == RenderType.solid())
        {
            BBSRendering.onRenderChunkLayer(WorldContexts.ofLayer(stack));
        }
    }

    @Inject(at = @At("RETURN"), method = "initOutline")
    private void onLoadEntityOutlineShader(CallbackInfo info)
    {
        BBSRendering.resizeExtraFramebuffers();
    }

    @Inject(at = @At("RETURN"), method = "resize")
    private void onResized(CallbackInfo info)
    {
        if (this.entityTarget == null)
        {
            return;
        }

        BBSRendering.resizeExtraFramebuffers();
    }
}
