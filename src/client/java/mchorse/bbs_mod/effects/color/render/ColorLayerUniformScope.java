package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskLayer;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskVolume;

import org.joml.Matrix4d;
import org.joml.Matrix4f;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import java.util.function.Supplier;

/**
 * Uploads the plan of the colour modifiers of a form to the actual compiled program, for the length of one draw: the
 * effects, and for each the masks that restrict it. The count is restored on close, so no effect stays active outside
 * this scope. Scopes of this kind are not nested.
 */
public final class ColorLayerUniformScope implements AutoCloseable
{
    private static final int STEPS = ColorPassPlan.MAX_STEPS;
    private static final int MASKS = 4;

    private final int program;
    private final int count;
    private final int previousCount;

    public static boolean supports(int program)
    {
        return GL20.glGetUniformLocation(program, "bbsFxCount") >= 0
            && GL20.glGetUniformLocation(program, "bbsFxFromView[0]") >= 0
            && GL20.glGetUniformLocation(program, "bbsFxShape[0]") >= 0;
    }

    public ColorLayerUniformScope(int program, ColorPassPlan plan, ColorBounds bounds, Matrix4f rootView)
    {
        this(program, plan, bounds, rootView, null);
    }

    /** @param viewToWorld where the view stands in the world, for the masks in the WORLD space; read only when one is in the plan */
    public ColorLayerUniformScope(int program, ColorPassPlan plan, ColorBounds bounds, Matrix4f rootView, Supplier<Matrix4d> viewToWorld)
    {
        this.program = program;
        this.count = GL20.glGetUniformLocation(program, "bbsFxCount");
        this.previousCount = GL20.glGetUniformi(program, this.count);

        int[] kinds = new int[STEPS];
        int[] modes = new int[STEPS];
        int[] maskCounts = new int[STEPS];
        float[] values = new float[STEPS * 4];
        float[] matrices = new float[STEPS * MASKS * 16];
        float[] shapes = new float[STEPS * MASKS * 3];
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
                shapes[index * 3] = volume.shape().ordinal();
                shapes[index * 3 + 1] = volume.softness();
                shapes[index * 3 + 2] = fromView == null ? 0F : 1F;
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
            GL20.glUniform3fv(this.location("bbsFxOp[0]"), ops);
            GL20.glUniform1i(this.count, steps);
        }
        finally
        {
            GL20.glUseProgram(previousProgram);
        }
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
        }
        finally
        {
            GL20.glUseProgram(previousProgram);
        }
    }
}
