package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.camera.clips.misc.SkyCurves;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.lighting.BBSDynamicLights;
import mchorse.bbs_mod.client.renderer.ChromaSkyRenderer;
import mchorse.bbs_mod.client.renderer.SkyPictureRenderer;
import mchorse.bbs_mod.platform.WorldContexts;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.Camera;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogParameters;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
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
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import org.joml.Matrix4f;

import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.framegraph.FramePass;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.resource.ResourceHandle;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import org.lwjgl.opengl.GL11;

@Mixin(LevelRenderer.class)
public class WorldRendererMixin
{
    /** How many blocks the clouds move in a tick, and after how many they are at the same place. */
    @Unique
    private static final double BBS$CLOUDS_SPEED = 0.03D;
    @Unique
    private static final double BBS$CLOUDS_PERIOD = 3072D;

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void bbs$beginDynamicLights(GraphicsResourceAllocator allocator, DeltaTracker tickCounter, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer, Matrix4f positionMatrix, Matrix4f projectionMatrix, CallbackInfo ci)
    {
        if (!SecondarySceneRenderer.get().isRendering() && !BBSRendering.isIrisShadowPass())
        {
            BBSDynamicLights.beginFrame();
        }
    }

    @Inject(method = "renderLevel", at = @At("TAIL"))
    private void bbs$endDynamicLights(GraphicsResourceAllocator allocator, DeltaTracker tickCounter, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer, Matrix4f positionMatrix, Matrix4f projectionMatrix, CallbackInfo ci)
    {
        if (!SecondarySceneRenderer.get().isRendering() && !BBSRendering.isIrisShadowPass())
        {
            BBSDynamicLights.endFrame(Minecraft.getInstance(), tickCounter.getGameTimeDeltaPartialTick(false));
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
        target = "Lcom/mojang/blaze3d/systems/RenderSystem;getModelViewStack()Lorg/joml/Matrix4fStack;"))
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

    @ModifyVariable(method = "method_62215", at = @At("STORE"), ordinal = 0)
    private PoseStack bbs$rotateSkyView(PoseStack matrices)
    {
        float degrees = BBSRendering.getSunPathRotationDegrees();

        if (degrees != 0F)
        {
            matrices.mulPose(Axis.YP.rotationDegrees(degrees));
        }

        return matrices;
    }

    @Shadow
    public RenderTarget entityOutlineTarget;

    @Shadow
    @Final
    private LevelTargetBundle targets;

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void bbs$resizePersistentOutlineTarget(CallbackInfo info)
    {
        /* Frame graph getters are empty between frames. Clearing this persistent target also sets the entity viewport. */
        BBSRendering.resizeFramebuffer(this.entityOutlineTarget);
    }

    @Inject(method = "addSkyPass(Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/FogParameters;)V", at = @At("HEAD"), cancellable = true)
    public void onRenderSky(FrameGraphBuilder frameGraphBuilder, Camera camera, float tickDelta, FogParameters fog, CallbackInfo info)
    {
        if (BBSRendering.isChromaSkyEnabled())
        {
            Color color = ChromaSkyRenderer.getActiveColor();
            FramePass pass = frameGraphBuilder.addPass("bbs_chroma_sky");

            this.targets.main = pass.readsAndWrites(this.targets.main);
            pass.executes(() ->
            {
                RenderSystem.clearColor(color.r, color.g, color.b, 1F);
                RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT);
            });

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

            this.targets.main = pass.readsAndWrites(this.targets.main);
            pass.executes(() -> SkyPictureRenderer.render(new Matrix4f(RenderSystem.getProjectionMatrix())));

            info.cancel();
        }
    }

    @Inject(method = "addCloudsPass(Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lnet/minecraft/client/CloudStatus;Lnet/minecraft/world/phys/Vec3;FIF)V", at = @At("HEAD"), cancellable = true)
    private void bbs$chromaClouds(FrameGraphBuilder frameGraphBuilder, Matrix4f positionMatrix, Matrix4f projectionMatrix, CloudStatus renderMode, Vec3 cameraPos, float ticks, int color, float cloudHeight, CallbackInfo info)
    {
        if (BBSRendering.isChromaSkyEnabled() && !BBSRendering.isChromaSkyClouds() || this.bbs$isFlatView() || this.bbs$areCloudsHidden())
        {
            if (this.targets.clouds != null)
            {
                FramePass pass = frameGraphBuilder.addPass("bbs_chroma_clouds");
                ResourceHandle<RenderTarget> clouds = pass.readsAndWrites(this.targets.clouds);

                this.targets.clouds = clouds;
                pass.executes(() ->
                {
                    clouds.get().setClearColor(0F, 0F, 0F, 0F);
                    clouds.get().clear();
                });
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
    @ModifyArg(method = "renderLevel", index = 5, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/LevelRenderer;addCloudsPass(Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lnet/minecraft/client/CloudStatus;Lnet/minecraft/world/phys/Vec3;FIF)V"))
    private float bbs$moveClouds(float ticks)
    {
        Double offset = BBSRendering.getSkyNumber(SkyCurves.CLOUDS_OFFSET);

        return offset == null ? ticks : (float) ((offset - Math.floor(offset / BBS$CLOUDS_PERIOD) * BBS$CLOUDS_PERIOD) / BBS$CLOUDS_SPEED);
    }

    /** Shader packs draw their own sky. */
    @Unique
    private boolean bbs$isFlatView()
    {
        return SecondarySceneRenderer.get().isFlat() && !BBSRendering.isIrisShadersEnabled();
    }

    @Inject(method = "renderSectionLayer", at = @At("HEAD"), cancellable = true)
    public void onRenderLayer(RenderType renderLayer, double cameraX, double cameraY, double cameraZ, Matrix4f positionMatrix, Matrix4f projectionMatrix, CallbackInfo info)
    {
        if (BBSRendering.isChromaSkyEnabled() && !BBSRendering.isChromaSkyTerrain())
        {
            if (renderLayer == RenderType.solid())
            {
                BBSRendering.onRenderChunkLayer(WorldContexts.ofLayer(positionMatrix));
            }

            info.cancel();
        }
    }

    @Inject(method = "renderSectionLayer", at = @At("TAIL"))
    public void onRenderChunkLayer(RenderType layer, double x, double y, double z, Matrix4f positionMatrix, Matrix4f projectionMatrix, CallbackInfo info)
    {
        if (layer == RenderType.solid())
        {
            BBSRendering.onRenderChunkLayer(WorldContexts.ofLayer(positionMatrix));
        }
    }

    @Inject(method = "prepareCullFrustum", at = @At("HEAD"))
    private void onSetupFrustum(Vec3 pos, Matrix4f positionMatrix, Matrix4f projectionMatrix, CallbackInfo info)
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
