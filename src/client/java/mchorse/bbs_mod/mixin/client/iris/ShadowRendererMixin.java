package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.ModelBlockEntityRenderer;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;

import net.irisshaders.iris.mixin.LevelRendererAccessor;
import net.irisshaders.iris.shadows.ShadowRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.blaze3d.vertex.PoseStack;

import java.util.ArrayList;

/**
 * Draws the model blocks into the shadow map. Iris with Sodium does not draw block entities into it on NeoForge, so the forms of a model block cast no shadow on the terrain
 * there; where it does draw them (Fabric) the blocks are skipped (see {@link ModelBlockEntityRenderer#renderIntoShadowMap}).
 */
@Mixin(value = ShadowRenderer.class, remap = false)
public class ShadowRendererMixin
{
    @Inject(method = "renderEntities", at = @At("TAIL"), require = 0)
    private void bbs$renderModelBlocksShadows(LevelRendererAccessor levelRenderer, EntityRenderDispatcher dispatcher, MultiBufferSource.BufferSource consumers, PoseStack shadowStack, float tickDelta, Frustum frustum, double camX, double camY, double camZ, CallbackInfoReturnable<Integer> info)
    {
        if (!ShadowRenderer.ACTIVE)
        {
            return;
        }

        ModelBlockEntityRenderer.beginShadowPass();

        for (ModelBlockEntity modelBlock : new ArrayList<>(BBSRendering.capturedModelBlocks))
        {
            ModelBlockEntityRenderer.renderIntoShadowMap(modelBlock, shadowStack, tickDelta, camX, camY, camZ);
        }

        consumers.endBatch();
    }
}
