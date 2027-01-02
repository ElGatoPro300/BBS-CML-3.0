package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.modifiers.color.ColorLimits;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskLayer;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskShape;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskVolume;
import mchorse.bbs_mod.resources.Link;

import org.joml.Matrix4d;
import org.joml.Matrix4f;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/**
 * Uploads the plan of the colour modifiers of a form to the actual compiled program, for the length of one draw: the
 * effects, and for each the masks that restrict it. The count is restored on close, so no effect stays active outside
 * this scope. Scopes of this kind are not nested.
 */
public final class ColorLayerUniformScope implements AutoCloseable
{
    private final int program;
    private final int count;
    private final int previousCount;

    private int texture;
    private int unit;
    private int previousActive;
    private int previousBinding;

    public static boolean supports(int program)
    {
        return GL20.glGetUniformLocation(program, "bbsFxCount") >= 0
            && GL20.glGetUniformLocation(program, "bbsFxFromView[0]") >= 0
            && GL20.glGetUniformLocation(program, "bbsFxShape[0]") >= 0;
    }

    public static boolean supports(GpuProgram program)
    {
        return program != null && supports(program.bbs$id());
    }

    public ColorLayerUniformScope(GpuProgram program, ColorPassPlan plan, ColorBounds bounds, Matrix4f rootView, Supplier<Matrix4d> viewToWorld)
    {
        this(program.bbs$id(), plan, bounds, rootView, viewToWorld);
    }

    public ColorLayerUniformScope(int program, ColorPassPlan plan, ColorBounds bounds, Matrix4f rootView)
    {
        this(program, plan, bounds, rootView, null);
    }

    /** @param viewToWorld where the view stands in the world, for the masks in the WORLD space; read only when one is in the plan */
    public ColorLayerUniformScope(int program, ColorPassPlan plan, ColorBounds bounds, Matrix4f rootView, Supplier<Matrix4d> viewToWorld)
    {
        this(program, plan, bounds, rootView, viewToWorld, (link) -> ColorMaskImages.glTexture(link));
    }

    /** @param textures the GL texture of the image of a Texture mask, or 0 when there is none */
    public ColorLayerUniformScope(int program, ColorPassPlan plan, ColorBounds bounds, Matrix4f rootView, Supplier<Matrix4d> viewToWorld, ToIntFunction<Link> textures)
    {
        this(program, plan, bounds, rootView, viewToWorld, textures, ColorLimits.compiled());
    }

    /** @param limits the sizes of the arrays of the program (the ones it was compiled with) */
    public ColorLayerUniformScope(int program, ColorPassPlan plan, ColorBounds bounds, Matrix4f rootView, Supplier<Matrix4d> viewToWorld, ToIntFunction<Link> textures, ColorLimits limits)
    {
        final int STEPS = limits.shaderEffects();
        final int MASKS = limits.masksPerEffect();

        this.program = program;
        this.count = GL20.glGetUniformLocation(program, "bbsFxCount");
        this.previousCount = GL20.glGetUniformi(program, this.count);

        int[] kinds = new int[STEPS];
        int[] modes = new int[STEPS];
        int[] maskCounts = new int[STEPS];
        float[] values = new float[STEPS * 4];
        float[] matrices = new float[STEPS * MASKS * 16];
        float[] shapes = new float[STEPS * MASKS * 3];
        float[] halves = new float[STEPS * MASKS * 3];
        float[] ops = new float[STEPS * MASKS * 3];
        int steps = Math.min(plan.steps().size(), STEPS);

        for (int i = 0; i < steps; i++)
        {
            ColorPassPlan.Step step = plan.steps().get(i);
            boolean grade = step.kind() == ColorPassPlan.Kind.GRADE;

            /* The shader knows tint 0, grade 1 and paint 2; a glow or a luminous paint is drawn alone and only reads its masks */
            kinds[i] = grade ? 1 : step.kind() == ColorPassPlan.Kind.PAINT ? 2 : 0;
            modes[i] = step.mode().ordinal();
            values[i * 4] = step.a();
            values[i * 4 + 1] = step.b();
            values[i * 4 + 2] = grade ? step.c() / 360F : step.c();
            values[i * 4 + 3] = step.d();
            maskCounts[i] = Math.min(step.masks().size(), MASKS);

            for (int j = 0; j < maskCounts[i]; j++)
            {
                int index = i * MASKS + j;
                ColorMaskLayer layer = step.masks().get(j);
                ColorMaskVolume volume = layer.volume();
                Matrix4f fromView = ColorMaskMatrices.fromView(volume, bounds, rootView, viewToWorld);

                (fromView == null ? new Matrix4f() : fromView).get(matrices, index * 16);
                boolean usable = fromView != null;

                /* The shader has one image sampler: the first image the plan names is the one every Texture mask reads */
                if (volume.shape() == ColorMaskShape.TEXTURE)
                {
                    int glTexture = layer.texture() == null ? 0 : textures.applyAsInt(layer.texture());

                    if (glTexture == 0 || (this.texture != 0 && this.texture != glTexture) || GL20.glGetUniformLocation(program, "bbsMaskTexture") < 0)
                    {
                        usable = false;
                    }
                    else
                    {
                        this.texture = glTexture;
                    }
                }

                shapes[index * 3] = volume.shape().ordinal();
                shapes[index * 3 + 1] = volume.softness();

                ColorMaskVolume.Frame frame = volume.frame(bounds);

                if (frame != null)
                {
                    halves[index * 3] = (float) frame.halfX();
                    halves[index * 3 + 1] = (float) frame.halfY();
                    halves[index * 3 + 2] = (float) frame.softHalfZ();
                }

                shapes[index * 3 + 2] = usable ? 1F : 0F;
                ops[index * 3] = layer.op().ordinal();
                ops[index * 3 + 1] = layer.invert() ? 1F : 0F;
                ops[index * 3 + 2] = layer.strength();
            }
        }

        int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

        try
        {
            GL20.glUseProgram(program);
            GL20.glUniform1iv(this.location("bbsFxKind[0]"), kinds);
            GL20.glUniform4fv(this.location("bbsFxValue[0]"), values);
            GL20.glUniform1iv(this.location("bbsFxMode[0]"), modes);
            GL20.glUniform1iv(this.location("bbsFxMasks[0]"), maskCounts);
            GL20.glUniformMatrix4fv(this.location("bbsFxFromView[0]"), false, matrices);
            GL20.glUniform3fv(this.location("bbsFxShape[0]"), shapes);
            GL20.glUniform3fv(this.location("bbsFxHalf[0]"), halves);
            GL20.glUniform3fv(this.location("bbsFxOp[0]"), ops);
            GL20.glUniform1i(this.count, steps);

            if (this.texture != 0)
            {
                this.bindTexture();
            }
        }
        finally
        {
            GL20.glUseProgram(previousProgram);
        }
    }

    /** Puts the image of the Texture masks on a unit that no sampler of the program uses. */
    private void bindTexture()
    {
        this.unit = ColorMaskTextures.freeUnit(this.program);
        this.previousActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);

        GL13.glActiveTexture(GL13.GL_TEXTURE0 + this.unit);

        this.previousBinding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.texture);
        GL20.glUniform1i(this.location("bbsMaskTexture"), this.unit);
        GL13.glActiveTexture(this.previousActive);
    }

    private int location(String name)
    {
        return GL20.glGetUniformLocation(this.program, name);
    }

    @Override
    public void close()
    {
        int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

        try
        {
            GL20.glUseProgram(this.program);
            GL20.glUniform1i(this.count, this.previousCount);

            if (this.texture != 0)
            {
                GL13.glActiveTexture(GL13.GL_TEXTURE0 + this.unit);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.previousBinding);
                GL13.glActiveTexture(this.previousActive);
            }
        }
        finally
        {
            GL20.glUseProgram(previousProgram);
        }
    }
}
