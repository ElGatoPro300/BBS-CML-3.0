package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.graphics.ShaderDrawScope;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

/**
 * The replay of a soft (translucent) structure, run by the soft draw queue.
 * <ol>
 *     <li>Every block back to front with depth writes off, so a solid block
 *     never hides another block of the same structure.</li>
 *     <li>The block entities (chests, signs, ...).</li>
 *     <li>The solid blocks again with colour writes off, so the world and the
 *     forms drawn after the structure are still hidden behind it.</li>
 * </ol>
 * The render layers set their own state when they start, so the hijack hook
 * puts blend, tint and depth mask back for every layer; nothing is left set
 * for the entry that follows.
 */
public final class StructureSoftDraw
{
    /**
     * @param noshading whether the structure is drawn after the shader pack composed the frame, with the BBS
     *                  model shader (it is sorted and stamped like a soft one, whatever its opacity)
     */
    public void draw(BakedStructure baked, PoseStack stack, int light, int tint, boolean noshading, Runnable blockEntities)
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        Matrix4f view = new Matrix4f(RenderSystem.getModelViewMatrixCopy());

        try (CustomVertexConsumerProvider.LayerScope layers = consumers.withLayerState(noshading ? BBSShaders.getModelCapturePipeline() : null, false, true, true))
        {
            CustomVertexConsumerProvider.hijackVertexFormat((layer) -> this.prepareLayer(false, noshading));
            baked.renderSoft(stack.last(), consumers, light, tint, view, false);
            consumers.endBatch();

            CustomVertexConsumerProvider.clearRunnables();
            blockEntities.run();
            consumers.endBatch();

            CustomVertexConsumerProvider.hijackVertexFormat((layer) -> this.prepareLayer(true, noshading));
            try (CustomVertexConsumerProvider.LayerScope stamp = consumers.withLayerState(null, true, false, true))
            {
                GlStateManager._colorMask(0);
                baked.renderSoft(stack.last(), consumers, light, tint, view, true);
                consumers.endBatch();
            }
        }
        finally
        {
            GlStateManager._colorMask(15);
            consumers.setSubstitute(null);
            CustomVertexConsumerProvider.clearRunnables();
        }
    }

    private void prepareLayer(boolean depthWrite, boolean noshading)
    {
        GlStateManager._enableBlend(0);
        GlStateManager._blendFuncSeparate(770, 771, 1, 0);
        ShaderDrawScope.setColor(1F, 1F, 1F, 1F);
        GlStateManager._depthMask(depthWrite);

    }
}
