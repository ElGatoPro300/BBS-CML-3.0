package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferBuilder.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.util.math.MatrixStack;

import java.util.function.Supplier;

/**
 * Draws the glint of a model built on the CPU one group at a time, each with the strength faded by the alpha of the group. The program of the glint has no color slot, so the alpha of a limb
 * cannot travel in the vertices, and the one buffer of a whole model cannot carry a strength per group.
 */
public final class CubicGlintFadeRenderer extends CubicCubeRenderer
{
    private final CubicCubeRenderer renderer;
    private final Supplier<ShaderProgram> shader;
    private final VertexFormat format;

    public CubicGlintFadeRenderer(CubicCubeRenderer renderer, Supplier<ShaderProgram> shader, VertexFormat format)
    {
        super(0, 0, null, null);

        this.renderer = renderer;
        this.shader = shader;
        this.format = format;
    }

    @Override
    public boolean renderGroup(BufferBuilder ignored, MatrixStack stack, ModelGroup group, Model model)
    {
        BufferBuilder builder = Tessellator.getInstance().getBuffer();

        builder.begin(VertexFormat.DrawMode.TRIANGLES, this.format);
        boolean result = this.renderer.renderGroup(builder, stack, group, model);
        BuiltBuffer built = builder.endNullable();

        if (built != null)
        {
            GlintModelPass.fadedByLimb(group.color.a, () -> FramebufferEmission.drawCpuMesh(built));
        }

        return result;
    }
}
