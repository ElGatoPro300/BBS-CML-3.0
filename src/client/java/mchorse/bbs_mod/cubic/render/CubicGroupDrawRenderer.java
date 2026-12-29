package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.forms.renderers.outline.OutlineCubeMarking;
import mchorse.bbs_mod.graphics.ImmediateDraw;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.util.math.MatrixStack;

import com.mojang.blaze3d.vertex.VertexFormat;

import java.util.function.Supplier;

/**
 * Draws a model built on the CPU one group at a time, for what a program takes per group from a uniform and the one buffer of a whole model cannot carry: the strength of the glint, faded by the
 * alpha of the group (its program has no color slot), and the mark of the group in the mask of an outline around every cube.
 */
public final class CubicGroupDrawRenderer extends CubicCubeRenderer
{
    private final CubicCubeRenderer renderer;
    private final Supplier<ShaderProgram> shader;
    private final VertexFormat format;

    public CubicGroupDrawRenderer(CubicCubeRenderer renderer, Supplier<ShaderProgram> shader, VertexFormat format)
    {
        super(0, 0, null, null);

        this.renderer = renderer;
        this.shader = shader;
        this.format = format;
    }

    @Override
    public boolean renderGroup(BufferBuilder ignored, MatrixStack stack, ModelGroup group, Model model)
    {
        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, this.format);
        boolean result = this.renderer.renderGroup(builder, stack, group, model);
        BuiltBuffer built = builder.endNullable();

        if (built != null)
        {
            OutlineCubeMarking.limb(group);
            this.renderer.drawHoled(this.shader.get(), () -> GlintModelPass.fadedByLimb(group.color.a, () -> ImmediateDraw.draw(built, BBSShaders.pipelineOf(this.shader.get()), this.shader.get(), true)));
        }

        return result;
    }
}
