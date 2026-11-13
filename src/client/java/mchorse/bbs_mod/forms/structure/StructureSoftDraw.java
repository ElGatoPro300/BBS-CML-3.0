package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.utils.colors.Color;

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
     * @param glint draws the glint of the modifiers over the blocks, last: the blocks of a soft structure write no depth while they are drawn, so the glint would come out on the faces
     *              that are not seen (the far faces, the ones inside); after the depth stamp of the solid blocks it tests against what is really in front
     */
    public void draw(BakedStructure baked, MatrixStack stack, int light, int tint, boolean noshading, Runnable blockEntities, StructureColor color, Runnable glint)
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        Matrix4f view = new Matrix4f(RenderSystem.getModelViewMatrix());

        try
        {
            /* The colour effects are passes of the blocks; with none this is the one draw there always was */
            VanillaFormColorPass.run(color.plan(), color.bounds(), color.root(), color.tint(), light, (program, shade, illumination) ->
            {
                ShaderProgram effect = VanillaFormColorPass.shaderOf(program);

                CustomVertexConsumerProvider.hijackVertexFormat((layer) -> this.prepareLayer(false, noshading, effect));
                baked.renderSoft(stack.peek(), consumers, illumination, shade.getARGBColor(), view, false, color.active());
                consumers.draw();
            });

            CustomVertexConsumerProvider.clearRunnables();
            blockEntities.run();
            consumers.draw();

            CustomVertexConsumerProvider.hijackVertexFormat((layer) -> this.prepareLayer(true, noshading, null));
            RenderSystem.colorMask(false, false, false, false);
            baked.renderSoft(stack.peek(), consumers, light, tint, view, true, color.active());
            consumers.draw();

            RenderSystem.colorMask(true, true, true, true);
            CustomVertexConsumerProvider.clearRunnables();
            glint.run();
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
