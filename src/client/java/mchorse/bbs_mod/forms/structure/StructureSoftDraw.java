package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.renderers.PackColorPasses;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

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
    /** The replay with no colour effects. */
    public void draw(BakedStructure baked, MatrixStack stack, int light, int tint, boolean noshading, Runnable blockEntities)
    {
        this.draw(baked, stack, light, tint, noshading, blockEntities, new StructureColor(ColorPassPlan.EMPTY, ColorBounds.UNIT, null, new Color().set(tint, true)));
    }

    public void draw(BakedStructure baked, MatrixStack stack, int light, int tint, boolean noshading, Runnable blockEntities, StructureColor color)
    {
        this.draw(baked, stack, light, tint, noshading, blockEntities, color, () -> {});
    }

    /**
     * @param glint draws the glint of the modifiers over the blocks, or {@code null}: the blocks of a soft structure write no depth while they are drawn, so the glint would come out on
     *              the faces that are not seen (the far faces, the ones inside); it is drawn over a depth of its own, which has the blocks as they are drawn (see below)
     */
    public void draw(BakedStructure baked, MatrixStack stack, int light, int tint, boolean noshading, Runnable blockEntities, StructureColor color, Runnable glint)
    {
        this.draw(baked, stack, light, tint, noshading, blockEntities, color, glint, StructureFilter.NONE);
    }

    public void draw(BakedStructure baked, MatrixStack stack, int light, int tint, boolean noshading, Runnable blockEntities, StructureColor color, Runnable glint, StructureFilter filter)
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
                    this.prepareLayer(false, noshading, null);
                    hook.accept(layer);
                });
                baked.renderSoft(stack.peek(), consumers, illumination, shade.getARGBColor(), view, false, color.active(), filter);
                consumers.draw();
            }, (effect, shade, illumination) ->
            {
                /* The vertex colors of the blocks carry the shade of their faces already: the model program of the effects must not shade them again (the soft structure came out darker) */
                GlUniform diffuse = effect == null ? null : effect.getUniform("NoDiffuse");

                if (diffuse != null)
                {
                    diffuse.set(1F);
                }

                try
                {
                    CustomVertexConsumerProvider.hijackVertexFormat((layer) -> this.prepareLayer(false, noshading, effect));
                    baked.renderSoft(stack.peek(), consumers, illumination, shade.getARGBColor(), view, false, color.active(), filter);
                    consumers.draw();
                }
                finally
                {
                    if (diffuse != null)
                    {
                        diffuse.set(0F);
                    }
                }
            });

            CustomVertexConsumerProvider.clearRunnables();
            blockEntities.run();
            consumers.draw();

            /* The depth the glint tests against: the blocks with the cutout layer of the entities, which leaves out the texels a leaf leaves transparent, so the faces that are seen through them
             * (the leaves inside) get their glint. The depth stamp below is of the quads whole (the terrain layers have no cutout), and the glint over it would lose them. This depth is part of
             * the one the stamp writes, so what is hidden afterwards is the same */
            if (glint != null)
            {
                CustomVertexConsumerProvider.hijackVertexFormat((layer) -> this.prepareLayer(true, noshading, null));
                RenderSystem.colorMask(false, false, false, false);
                baked.renderSoft(stack.peek(), consumers, light, tint, view, true, true, filter);
                consumers.draw();
                RenderSystem.colorMask(true, true, true, true);
                CustomVertexConsumerProvider.clearRunnables();
                glint.run();
            }

            CustomVertexConsumerProvider.hijackVertexFormat((layer) -> this.prepareLayer(true, noshading, null));
            RenderSystem.colorMask(false, false, false, false);
            baked.renderSoft(stack.peek(), consumers, light, tint, view, true, color.active(), filter);
            consumers.draw();
        }
        finally
        {
            RenderSystem.colorMask(true, true, true, true);
            consumers.setSubstitute(null);
            CustomVertexConsumerProvider.clearRunnables();
        }
    }

    private void prepareLayer(boolean depthWrite, boolean noshading, ShaderProgram effect)
    {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.depthMask(depthWrite);

        if (noshading)
        {
            RenderSystem.setShader(BBSShaders::getModel);
        }

        if (effect != null)
        {
            RenderSystem.setShader(() -> effect);
        }
    }
}
