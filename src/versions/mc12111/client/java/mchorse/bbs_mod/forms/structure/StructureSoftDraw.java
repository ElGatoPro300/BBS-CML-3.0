package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.renderers.PackColorPasses;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.platform.Programs;
import mchorse.bbs_mod.rendering.soft.SoftRange;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.renderer.texture.OverlayTexture;

import org.joml.Matrix4f;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.PoseStack;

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
    /** The chests and the signs are not on the picture of the blocks. */
    private static void finish(Holes holes)
    {
        if (holes != null)
        {
            holes.finish();
        }
    }

    /**
     * @param gpu       keeps the blocks in the graphics card, or {@code null} to write them each time
     * @param noshading whether the structure is drawn after the shader pack composed the frame, with the BBS
     *                  model shader (it is sorted and stamped like a soft one, whatever its opacity)
     * @param glint     draws the glint of the modifiers over the blocks, or {@code null}: the blocks of a soft structure write no depth while they are drawn, so the glint would come out on
     *                  the faces that are not seen (the far faces, the ones inside); it is drawn over a depth of its own, which has the blocks as they are drawn (see below)
     * @param range     which blocks are drawn, or {@code null} for none
     * @param closes    whether it goes on with what comes after all the blocks: the chests, the glint and the depth
     */
    public void draw(
        BakedStructure baked, StructureGpuBuffer gpu, PoseStack stack, int light, int tint, boolean noshading, Runnable blockEntities, StructureColor color, Runnable glint, StructureFilter filter,
        SoftRange range, boolean closes
    )
    {
        /* The glint is tested against the depth of the same vertices, so they have to be written in the same way */
        boolean plain = gpu != null && glint == null && !noshading && !color.active() && !filter.isActive();
        CustomVertexConsumerProvider provider = FormUtilsClient.getProvider();
        GeometryStream stream = provider.getStream();
        BakedFaces.Holed holed = plain && stream != null ? baked.holed(stack.last(), provider) : null;

        if (holed != null && holed.buffer() != null)
        {
            boolean[] drawn = {false};

            /* The chests and the signs still go through the stream */
            baked.with(holed, provider, () -> drawn[0] = this.drawHoled(baked, holed, stack, light, () -> provider.deforming(stream, blockEntities), color, range, closes));

            if (drawn[0])
            {
                return;
            }
        }

        StructureGpuBuffer.Sheet sheet = plain && StructureGpuBuffer.canBeUsed() ? gpu.sheetOf(baked, light) : null;

        if (sheet == null)
        {
            this.drawWritten(baked, stack, light, tint, noshading, blockEntities, color, glint, filter, range, closes);
        }
        else
        {
            this.drawKept(gpu, sheet, stack, blockEntities, color.tint(), null, range, closes);
        }
    }

    /** The blocks with their holes apart, from the graphics card. @return whether they are there */
    private boolean drawHoled(BakedStructure baked, BakedFaces.Holed holed, PoseStack stack, int light, Runnable blockEntities, StructureColor color, SoftRange range, boolean closes)
    {
        StructureGpuBuffer.Sheet sheet = StructureGpuBuffer.canBeUsed() ? holed.buffer().sheetOf(baked, light) : null;

        if (sheet == null)
        {
            return false;
        }

        try
        {
            this.drawKept(holed.buffer(), sheet, stack, blockEntities, color.tint(), holed.holes(), range, closes);
        }
        finally
        {
            finish(holed.holes());
        }

        return true;
    }

    /**
     * The same steps, with the vertices that are in the graphics card already.
     *
     * @param holes the ones of the blocks, or {@code null}
     */
    private void drawKept(
        StructureGpuBuffer gpu, StructureGpuBuffer.Sheet sheet, PoseStack stack, Runnable blockEntities, Color tint, Holes holes, SoftRange range, boolean closes
    )
    {
        try
        {
            CustomVertexConsumerProvider.clearRunnables();

            if (range != null)
            {
                gpu.drawSoft(sheet, stack.last(), tint, false, range, (program) -> this.prepareLayer(false, false, null, program, holes));
                finish(holes);
            }

            if (!closes)
            {
                return;
            }

            blockEntities.run();
            FormUtilsClient.getProvider().endBatch();
            gpu.drawSoft(sheet, stack.last(), tint, true, SoftRange.ALL, (program) ->
            {
                this.prepareLayer(true, false, null, program, holes);
                GlStateManager._colorMask(false, false, false, false);
            });
        }
        finally
        {
            GlStateManager._colorMask(true, true, true, true);
        }
    }

    private void drawColor(BakedStructure baked, PoseStack stack, int light, boolean noshading, StructureColor color, StructureFilter filter, SoftRange range, Matrix4f view)
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

        /* The colour effects are passes of the blocks; with none this is the one draw there always was */
        PackColorPasses.run(color.plan(), color.bounds(), color.root(), color.tint(), light, (shade, illumination, hook) ->
        {
            /* The layers of the pack, with the effects of the pass put into the program each one chose, after the state of the replay */
            CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
            {
                this.prepareLayer(false, noshading, null, null, null);
                hook.accept(layer);
            });
            baked.renderSoft(stack.last(), consumers, illumination, shade.getARGBColor(), view, false, filter, range);
            consumers.endBatch();
        }, (effect, shade, illumination) ->
        {
            try (CustomVertexConsumerProvider.LayerScope scope = effect == null ? null : consumers.withLayerState(Programs.pipeline(effect), false, true, true))
            {
                CustomVertexConsumerProvider.hijackVertexFormat((layer) -> this.prepareLayer(false, noshading, effect, null, null));
                baked.renderSoft(stack.last(), consumers, illumination, shade.getARGBColor(), view, false, filter, range);
                consumers.endBatch();
            }
        });
    }

    private void drawWritten(
        BakedStructure baked, PoseStack stack, int light, int tint, boolean noshading, Runnable blockEntities, StructureColor color, Runnable glint, StructureFilter filter, SoftRange range,
        boolean closes
    )
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        Matrix4f view = new Matrix4f(BBSRendering.getModelViewMatrix());

        try (CustomVertexConsumerProvider.LayerScope layers = consumers.withLayerState(pipelineOf(noshading), false, true, true))
        {
            if (range != null)
            {
                this.drawColor(baked, stack, light, noshading, color, filter, range, view);
            }

            CustomVertexConsumerProvider.clearRunnables();

            if (!closes)
            {
                return;
            }

            blockEntities.run();
            consumers.endBatch();

            /* The depth the glint tests against: the blocks without the texels a leaf leaves transparent, so the faces that are seen through them (the leaves inside) get their glint */
            if (glint != null)
            {
                CustomVertexConsumerProvider.hijackVertexFormat((layer) -> this.prepareLayer(true, noshading, null, null, null));

                try (CustomVertexConsumerProvider.LayerScope stamp = consumers.withLayerState(null, true, false, true))
                {
                    GlStateManager._colorMask(false, false, false, false);
                    baked.renderSoft(stack.last(), consumers, light, tint, view, true, filter, SoftRange.ALL);
                    consumers.endBatch();
                }

                GlStateManager._colorMask(true, true, true, true);
                CustomVertexConsumerProvider.clearRunnables();
                glint.run();
            }

            CustomVertexConsumerProvider.hijackVertexFormat((layer) -> this.prepareLayer(true, noshading, null, null, null));

            try (CustomVertexConsumerProvider.LayerScope stamp = consumers.withLayerState(null, true, false, true))
            {
                GlStateManager._colorMask(false, false, false, false);
                baked.renderSoft(stack.last(), consumers, light, tint, view, true, filter, SoftRange.ALL);
                consumers.endBatch();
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

    /**
     * @param program what is drawn from the graphics card is drawn with
     * @param holes   the ones of that, or {@code null}: the layers that are written have their own
     */
    private void prepareLayer(boolean depthWrite, boolean noshading, GpuProgram effect, GpuProgram program, Holes holes)
    {
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(770, 771, 1, 0);
        ShaderDrawScope.setColor(1F, 1F, 1F, 1F);
        GlStateManager._depthMask(depthWrite);

        if (effect == null && !noshading && !BBSRendering.isIrisShadersEnabled())
        {
            FramebufferEmission.prepareMeshProgram(BBSPrograms.getModel());
        }
        else if (effect != null)
        {
            FramebufferEmission.prepareMeshProgram(effect);
        }

        if (holes != null)
        {
            holes.begin(program, OverlayTexture.NO_OVERLAY);
        }
    }
}
