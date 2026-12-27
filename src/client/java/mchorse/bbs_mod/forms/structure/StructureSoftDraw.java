package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.renderers.PackColorPasses;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.RenderPipeline;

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
     * @param gpu       keeps the blocks in the graphics card, or {@code null} to write them each time
     * @param noshading whether the structure is drawn after the shader pack composed the frame, with the BBS
     *                  model shader (it is sorted and stamped like a soft one, whatever its opacity)
     * @param glint     draws the glint of the modifiers over the blocks, or {@code null}: the blocks of a soft structure write no depth while they are drawn, so the glint would come out on
     *                  the faces that are not seen (the far faces, the ones inside); it is drawn over a depth of its own, which has the blocks as they are drawn (see below)
     */
    public void draw(
        BakedStructure baked, StructureGpuBuffer gpu, MatrixStack stack, int light, int tint, boolean noshading, Runnable blockEntities, StructureColor color, Runnable glint, StructureFilter filter
    )
    {
        /* The glint is tested against the depth of the same vertices, so they have to be written in the same way */
        boolean plain = gpu != null && glint == null && !noshading && !color.active() && !filter.isActive();
        CustomVertexConsumerProvider provider = FormUtilsClient.getProvider();
        GeometryStream stream = provider.getStream();
        BakedStructure.Cut cut = plain && stream != null ? baked.cut(stack.peek(), stream) : null;

        if (cut != null)
        {
            /* It is another structure, that nothing moves; its chests and signs still go through the stream */
            provider.deforming(null, () ->
                this.draw(cut.structure(), cut.buffer(), stack, light, tint, false, () -> provider.deforming(stream, blockEntities), color, null, filter));

            return;
        }

        StructureGpuBuffer.Sheet sheet = plain && StructureGpuBuffer.canBeUsed() ? gpu.sheetOf(baked, light) : null;

        if (sheet == null)
        {
            this.drawWritten(baked, stack, light, tint, noshading, blockEntities, color, glint, filter);
        }
        else
        {
            this.drawKept(gpu, sheet, stack, blockEntities, color.tint());
        }
    }

    /** The same steps, with the vertices that are in the graphics card already. */
    private void drawKept(StructureGpuBuffer gpu, StructureGpuBuffer.Sheet sheet, MatrixStack stack, Runnable blockEntities, Color tint)
    {
        try
        {
            CustomVertexConsumerProvider.clearRunnables();
            gpu.drawSoft(sheet, stack.peek(), tint, false, () -> this.prepareLayer(false, false, null));
            blockEntities.run();
            FormUtilsClient.getProvider().draw();
            gpu.drawSoft(sheet, stack.peek(), tint, true, () ->
            {
                this.prepareLayer(true, false, null);
                GlStateManager._colorMask(false, false, false, false);
            });
        }
        finally
        {
            GlStateManager._colorMask(true, true, true, true);
        }
    }

    private void drawWritten(BakedStructure baked, MatrixStack stack, int light, int tint, boolean noshading, Runnable blockEntities, StructureColor color, Runnable glint, StructureFilter filter)
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        Matrix4f view = new Matrix4f(BBSRendering.getModelViewMatrix());

        try (CustomVertexConsumerProvider.LayerScope layers = consumers.withLayerState(pipelineOf(noshading), false, true, true))
        {
            /* The colour effects are passes of the blocks; with none this is the one draw there always was */
            PackColorPasses.run(color.plan(), color.bounds(), color.root(), color.tint(), light, (shade, illumination, hook) ->
            {
                /* The layers of the pack, with the effects of the pass put into the program each one chose, after the state of the replay */
                CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
                {
                    this.prepareLayer(false, noshading, null);
                    hook.accept(layer);
                });
                baked.renderSoft(stack.peek(), consumers, illumination, shade.getARGBColor(), view, false, filter);
                consumers.draw();
            }, (effect, shade, illumination) ->
            {
                try (CustomVertexConsumerProvider.LayerScope effectScope = effect == null ? null : consumers.withLayerState(BBSShaders.pipelineOf(effect), false, true, true))
                {
                    CustomVertexConsumerProvider.hijackVertexFormat((layer) -> this.prepareLayer(false, noshading, effect));
                    baked.renderSoft(stack.peek(), consumers, illumination, shade.getARGBColor(), view, false, filter);
                    consumers.draw();
                }
            });

            CustomVertexConsumerProvider.clearRunnables();
            blockEntities.run();
            consumers.draw();

            /* The depth the glint tests against: the blocks without the texels a leaf leaves transparent, so the faces that are seen through them (the leaves inside) get their glint */
            if (glint != null)
            {
                CustomVertexConsumerProvider.hijackVertexFormat((layer) -> this.prepareLayer(true, noshading, null));
                try (CustomVertexConsumerProvider.LayerScope stamp = consumers.withLayerState(null, true, false, true))
                {
                    GlStateManager._colorMask(false, false, false, false);
                    baked.renderSoft(stack.peek(), consumers, light, tint, view, true, filter);
                    consumers.draw();
                }
                GlStateManager._colorMask(true, true, true, true);
                CustomVertexConsumerProvider.clearRunnables();
                glint.run();
            }

            CustomVertexConsumerProvider.hijackVertexFormat((layer) -> this.prepareLayer(true, noshading, null));
            try (CustomVertexConsumerProvider.LayerScope stamp = consumers.withLayerState(null, true, false, true))
            {
                GlStateManager._colorMask(false, false, false, false);
                baked.renderSoft(stack.peek(), consumers, light, tint, view, true, filter);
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

    /**
     * Without a pack the programs of the entities leave out what has less than a tenth of its opacity, and a structure that fades away would go all at once: the one of BBS looks at the texture
     * alone.
     */
    private static RenderPipeline pipelineOf(boolean noshading)
    {
        if (noshading)
        {
            return BBSShaders.getModelCapturePipeline();
        }

        return BBSRendering.isIrisShadersEnabled() ? null : BBSShaders.modelPipeline;
    }

    private void prepareLayer(boolean depthWrite, boolean noshading, ShaderProgram effect)
    {
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(770, 771, 1, 0);
        ShaderDrawScope.setColor(1F, 1F, 1F, 1F);
        GlStateManager._depthMask(depthWrite);

        if (effect == null && !noshading && !BBSRendering.isIrisShadersEnabled())
        {
            FramebufferEmission.prepareMeshProgram(BBSShaders.getModel());
        }
        else if (effect != null)
        {
            FramebufferEmission.prepareMeshProgram(effect);
        }
    }
}
