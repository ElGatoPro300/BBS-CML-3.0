package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;

import org.joml.Matrix4f;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

/** Paint retains its own volume when grading has a different volume. */
public final class PaintUniformScope implements AutoCloseable
{
    private final int program;
    private final int tint;
    private final int transform;
    private final int shape;
    private final float[] previousTint = new float[4];
    private final float[] previousTransform = new float[16];
    private final float[] previousShape = new float[3];

    public PaintUniformScope(int program, SurfaceColor paint, Matrix4f rootView)
    {
        this.program = program;
        this.tint = GL20.glGetUniformLocation(program, "bbsPaintTint");
        this.transform = GL20.glGetUniformLocation(program, "bbsPaintFromView");
        this.shape = GL20.glGetUniformLocation(program, "bbsPaintShape");
        if (this.tint >= 0) GL20.glGetUniformfv(program, this.tint, this.previousTint);
        if (this.transform >= 0) GL20.glGetUniformfv(program, this.transform, this.previousTransform);
        if (this.shape >= 0) GL20.glGetUniformfv(program, this.shape, this.previousShape);
        SpatialColorMask mask = paint.mask();
        Matrix4f matrix = ColorMaskMatrices.fromView(mask, rootView);
        int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

        try
        {
            GL20.glUseProgram(program);
            GL20.glUniform4f(this.tint, paint.red(), paint.green(), paint.blue(), paint.intensity());
            GL20.glUniformMatrix4fv(this.transform, false, (matrix == null ? new Matrix4f() : matrix).get(new float[16]));
            GL20.glUniform3f(this.shape, mask.shape() == SpatialColorMask.Shape.BOX ? 0F : 1F, mask.softness(),
                !mask.enabled() ? 2F : matrix == null ? 0F : 1F);
        }
        finally
        {
            GL20.glUseProgram(previousProgram);
        }
    }

    @Override
    public void close()
    {
        int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

        try
        {
            GL20.glUseProgram(this.program);
            GL20.glUniform4fv(this.tint, this.previousTint);
            GL20.glUniformMatrix4fv(this.transform, false, this.previousTransform);
            GL20.glUniform3fv(this.shape, this.previousShape);
        }
        finally
        {
            GL20.glUseProgram(previousProgram);
        }
    }
}
