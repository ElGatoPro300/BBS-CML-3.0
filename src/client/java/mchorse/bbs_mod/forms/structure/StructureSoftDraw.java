package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.graphics.ShaderDrawScope;

import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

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
    public void draw(BakedStructure baked, MatrixStack stack, int light, int tint, boolean noshading, Runnable blockEntities)
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        Matrix4f view = new Matrix4f(RenderSystem.getModelViewMatrix());

        try (CustomVertexConsumerProvider.LayerScope layers = consumers.withLayerState(noshading ? BBSShaders.getModelCapturePipeline() : null, false, true, true))
        {
            CustomVertexConsumerProvider.hijackVertexFormat((layer) -> this.prepareLayer(false, noshading));
            baked.renderSoft(stack.peek(), consumers, light, tint, view, false);
            consumers.draw();

            CustomVertexConsumerProvider.clearRunnables();
            blockEntities.run();
            consumers.draw();

            CustomVertexConsumerProvider.hijackVertexFormat((layer) -> this.prepareLayer(true, noshading));
            try (CustomVertexConsumerProvider.LayerScope stamp = consumers.withLayerState(null, true, false, true))
            {
                GlStateManager._colorMask(false, false, false, false);
                baked.renderSoft(stack.peek(), consumers, light, tint, view, true);
                consumers.draw();
            }
        }
        finally
        {
            GlStateManager._colorMask(true, true, true, true);
            consumers.setSubstitute(null);
            CustomVertexConsumerProvider.clearRunnables();
        }
    }

    private void prepareLayer(boolean depthWrite, boolean noshading)
    {
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(770, 771, 1, 0);
        ShaderDrawScope.setColor(1F, 1F, 1F, 1F);
        GlStateManager._depthMask(depthWrite);

    }
}
