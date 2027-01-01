package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.platform.Programs;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;

/** Draws the limbs of a model. The state of the program is set once for all of them, and each limb only moves it. */
public final class LimbDraws
{
    private final GpuProgram program;
    /** The one the limbs share, or null when each sets its own. */
    private ShaderDrawScope scope;

    public LimbDraws(GpuProgram program)
    {
        this.program = program;
    }

    /** Draws all the limbs of a model, which have the same program. */
    public void share(PoseStack stack, Runnable limbs)
    {
        try (ShaderDrawScope shared = new ShaderDrawScope(Programs.vanilla(this.program), view(stack)))
        {
            this.scope = shared;
            limbs.run();
        }
        finally
        {
            this.scope = null;
        }
    }

    public void whole(ModelVAO limb, PoseStack stack, float r, float g, float b, float a, int light, int overlay, int piece)
    {
        if (this.move(stack))
        {
            limb.render(this.format(), r, g, b, a, light, overlay, piece);
        }
        else
        {
            ModelVAORenderer.render(this.program, limb, stack, r, g, b, a, light, overlay, piece);
        }
    }

    public void ordered(ModelVAO limb, PoseStack stack, float r, float g, float b, float a, int light, int overlay, int[] order)
    {
        if (this.move(stack))
        {
            limb.renderOrdered(this.format(), r, g, b, a, light, overlay, order);
        }
        else
        {
            ModelVAORenderer.renderOrdered(this.program, limb, stack, r, g, b, a, light, overlay, order);
        }
    }

    public void range(ModelVAO limb, PoseStack stack, float r, float g, float b, float a, int light, int overlay, int first, int count)
    {
        if (this.move(stack))
        {
            limb.renderRange(this.format(), r, g, b, a, light, overlay, first, count);
        }
        else
        {
            ModelVAORenderer.renderRange(this.program, limb, stack, r, g, b, a, light, overlay, first, count);
        }
    }

    private boolean move(PoseStack stack)
    {
        if (this.scope == null)
        {
            return false;
        }

        this.scope.updateModelView(view(stack));
        ModelVAORenderer.setupUniforms(stack, this.program);

        return true;
    }

    private VertexFormat format()
    {
        return BBSShaders.pipelineOf(Programs.vanilla(this.program)).getVertexFormat();
    }

    private static Matrix4f view(PoseStack stack)
    {
        return new Matrix4f(BBSRendering.getModelViewMatrix()).mul(stack.last().pose());
    }
}
