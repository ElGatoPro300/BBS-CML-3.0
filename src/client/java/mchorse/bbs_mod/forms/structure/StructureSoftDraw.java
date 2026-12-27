package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.renderers.PackColorPasses;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.function.BooleanSupplier;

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
        /* A curve moves the points in each frame, and a shader pack draws nothing that is kept: there the holes go apart. The chests and the signs still go through the stream */
        BooleanSupplier masked = () -> plain && stream != null && baked.masking(stack.peek(), provider, (mask) ->
            this.drawWritten(baked, stack, light, tint, false, () -> provider.deforming(stream, blockEntities), color, null, filter, mask));

        if (BBSRendering.isIrisShadersEnabled() && masked.getAsBoolean())
        {
            return;
        }

        BakedStructure.Cut cut = plain && stream != null ? baked.cut(stack.peek(), stream) : null;

        if (cut != null)
        {
            /* It is another structure, that nothing moves; its chests and signs still go through the stream */
            provider.deforming(null, () ->
                this.draw(cut.structure(), cut.buffer(), stack, light, tint, false, () -> provider.deforming(stream, blockEntities), color, null, filter));

            return;
        }

        if (masked.getAsBoolean())
        {
            return;
        }

        StructureGpuBuffer.Sheet sheet = plain && StructureGpuBuffer.canBeUsed() ? gpu.sheetOf(baked, light) : null;

        if (sheet == null)
        {
            this.drawWritten(baked, stack, light, tint, noshading, blockEntities, color, glint, filter, null);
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
            gpu.drawSoft(sheet, stack.peek(), tint, false, () -> this.prepareLayer(false, false, null, null));
            blockEntities.run();
            FormUtilsClient.getProvider().draw();
            gpu.drawSoft(sheet, stack.peek(), tint, true, () ->
            {
                this.prepareLayer(true, false, null, null);
                RenderSystem.colorMask(false, false, false, false);
            });
        }
        finally
        {
            RenderSystem.colorMask(true, true, true, true);
        }
    }

    /** @param mask the holes of the blocks when they are not left out of their faces, or {@code null} */
    private void drawWritten(
        BakedStructure baked, MatrixStack stack, int light, int tint, boolean noshading, Runnable blockEntities, StructureColor color, Runnable glint, StructureFilter filter, HoleMask mask
    )
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        Matrix4f view = new Matrix4f(RenderSystem.getModelViewMatrix());

        try
        {
            /* The colour effects are passes of the blocks; with none this is the one draw there always was */
            PackColorPasses.run(color.plan(), color.bounds(), color.root(), color.tint(), light, (shade, illumination, hook) ->
            {
                /* The layers of the pack, with the effects of the pass put into the program each one chose, after the state of the replay */
                CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
                {
                    this.prepareLayer(false, noshading, null, mask);
                    hook.accept(layer);
                });
                baked.renderSoft(stack.peek(), consumers, illumination, shade.getARGBColor(), view, false, filter);
                consumers.draw();
            }, (effect, shade, illumination) ->
            {
                CustomVertexConsumerProvider.hijackVertexFormat((layer) -> this.prepareLayer(false, noshading, effect, mask));
                baked.renderSoft(stack.peek(), consumers, illumination, shade.getARGBColor(), view, false, filter);
                consumers.draw();
            });

            CustomVertexConsumerProvider.clearRunnables();

            if (mask != null)
            {
                /* They are not on it */
                mask.finish();
            }

            blockEntities.run();
            consumers.draw();

            /* The depth the glint tests against: the blocks without the texels a leaf leaves transparent, so the faces that are seen through them (the leaves inside) get their glint */
            if (glint != null)
            {
                CustomVertexConsumerProvider.hijackVertexFormat((layer) -> this.prepareLayer(true, noshading, null, mask));
                RenderSystem.colorMask(false, false, false, false);
                baked.renderSoft(stack.peek(), consumers, light, tint, view, true, filter);
                consumers.draw();
                RenderSystem.colorMask(true, true, true, true);
                CustomVertexConsumerProvider.clearRunnables();
                glint.run();
            }

            CustomVertexConsumerProvider.hijackVertexFormat((layer) -> this.prepareLayer(true, noshading, null, mask));
            RenderSystem.colorMask(false, false, false, false);
            baked.renderSoft(stack.peek(), consumers, light, tint, view, true, filter);
            consumers.draw();
        }
        finally
        {
            RenderSystem.colorMask(true, true, true, true);
            consumers.setSubstitute(null);
            CustomVertexConsumerProvider.clearRunnables();
        }
    }

    private void prepareLayer(boolean depthWrite, boolean noshading, ShaderProgram effect, HoleMask mask)
    {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.depthMask(depthWrite);

        /* Without a pack the programs of the entities leave out what has less than a tenth of its opacity, and a structure that fades away would go all at once: the one of BBS looks at the texture alone */
        if (noshading || !BBSRendering.isIrisShadersEnabled())
        {
            RenderSystem.setShader(BBSShaders::getModel);
            FramebufferEmission.prepareMeshProgram(BBSShaders.getModel());
        }

        if (mask != null)
        {
            mask.begin();
        }

        if (effect != null)
        {
            RenderSystem.setShader(() -> effect);
        }
    }
}
