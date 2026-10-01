package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;

import org.joml.Matrix4f;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

/** Per-program parameters; no active effect is stored outside this draw scope. */
public final class ColorMaskUniformScope implements AutoCloseable
{
    private final int program;
    private final int enabled;
    private final int adjustments;
    private final int transform;
    private final int shape;
    private final int previousEnabled;
    private final float[] previousAdjustments = new float[4];
    private final float[] previousTransform = new float[16];
    private final float[] previousShape = new float[3];

    public static boolean supports(int program)
    {
        return program > 0
            && GL20.glGetUniformLocation(program, "bbsColorMaskEnabled") >= 0
            && GL20.glGetUniformLocation(program, "bbsColorMaskFromView") >= 0
            && GL20.glGetUniformLocation(program, "bbsColorAdjustments") >= 0
            && GL20.glGetUniformLocation(program, "bbsColorMaskShape") >= 0;
    }

    public ColorMaskUniformScope(int program, ColorEffects effects, Matrix4f rootView)
    {
        this.program = program;
        this.enabled = GL20.glGetUniformLocation(program, "bbsColorMaskEnabled");
        this.adjustments = GL20.glGetUniformLocation(program, "bbsColorAdjustments");
        this.transform = GL20.glGetUniformLocation(program, "bbsColorMaskFromView");
        this.shape = GL20.glGetUniformLocation(program, "bbsColorMaskShape");

        this.previousEnabled = this.enabled >= 0 ? GL20.glGetUniformi(program, this.enabled) : 0;
        if (this.adjustments >= 0)
        {
            GL20.glGetUniformfv(program, this.adjustments, this.previousAdjustments);
        }
        if (this.transform >= 0)
        {
            GL20.glGetUniformfv(program, this.transform, this.previousTransform);
        }
        if (this.shape >= 0)
        {
            GL20.glGetUniformfv(program, this.shape, this.previousShape);
        }

        SpatialColorMask mask = effects.mask();
        boolean valid = mask.size().x() > 0F && mask.size().y() > 0F && mask.size().z() > 0F
            && rootView.isFinite() && Math.abs(rootView.determinant()) > 1E-12F;
        Matrix4f fromView = new Matrix4f();

        if (valid)
        {
            fromView.translate(mask.position().x(), mask.position().y(), mask.position().z())
                .rotateZ((float) Math.toRadians(mask.rotation().z()))
                .rotateY((float) Math.toRadians(mask.rotation().y()))
                .rotateX((float) Math.toRadians(mask.rotation().x()))
                .scale(mask.size().x() / 2F, mask.size().y() / 2F, mask.size().z() / 2F)
                .invert().mul(new Matrix4f(rootView).invert());
            valid = fromView.isFinite();
        }

        int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

        try
        {
            GL20.glUseProgram(this.program);
            if (this.enabled >= 0)
            {
                GL20.glUniform1i(this.enabled, 1);
            }
            if (this.adjustments >= 0)
            {
                GL20.glUniform4f(this.adjustments, effects.brightness(), effects.contrast(), effects.hue() / 360F, effects.saturation());
            }
            if (this.transform >= 0)
            {
                GL20.glUniformMatrix4fv(this.transform, false, (valid ? fromView : new Matrix4f()).get(new float[16]));
            }
            if (this.shape >= 0)
            {
                GL20.glUniform3f(this.shape, mask.shape() == SpatialColorMask.Shape.BOX ? 0F : 1F, mask.softness(), valid ? 1F : 0F);
            }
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
            if (this.enabled >= 0)
            {
                GL20.glUniform1i(this.enabled, this.previousEnabled);
            }
            if (this.adjustments >= 0)
            {
                GL20.glUniform4fv(this.adjustments, this.previousAdjustments);
            }
            if (this.transform >= 0)
            {
                GL20.glUniformMatrix4fv(this.transform, false, this.previousTransform);
            }
            if (this.shape >= 0)
            {
                GL20.glUniform3fv(this.shape, this.previousShape);
            }
        }
        finally
        {
            GL20.glUseProgram(previousProgram);
        }
    }
}
