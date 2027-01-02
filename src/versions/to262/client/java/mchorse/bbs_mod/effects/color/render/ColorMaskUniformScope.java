package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;
import mchorse.bbs_mod.graphics.GpuProgram;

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
    private final int surfaceTint;
    private final int surfaceMode;
    private final int surfaceFlat;
    private final float previousFlat;
    private final int previousEnabled;
    private final float[] previousAdjustments = new float[4];
    private final float[] previousTransform = new float[16];
    private final float[] previousShape = new float[3];
    private final float[] previousTint = new float[4];
    private final int previousMode;
    private final PaintUniformScope paint;

    public static boolean supports(int program)
    {
        return GL20.glGetUniformLocation(program, "bbsColorMaskEnabled") >= 0
            && GL20.glGetUniformLocation(program, "bbsColorMaskFromView") >= 0
            && GL20.glGetUniformLocation(program, "bbsColorAdjustments") >= 0
            && GL20.glGetUniformLocation(program, "bbsColorMaskShape") >= 0;
    }

    public static boolean supports(GpuProgram program)
    {
        return program != null && supports(program.bbs$id());
    }

    /** @return whether it can redraw the surface for a glow or a luminous paint. The program is asked: its json does not say it. */
    public static boolean supportsSurface(GpuProgram program)
    {
        return program != null && GL20.glGetUniformLocation(program.bbs$id(), "bbsSurfaceMode") >= 0;
    }

    public ColorMaskUniformScope(GpuProgram program, ColorEffects effects, Matrix4f rootView, SurfaceColor surface, int mode)
    {
        this(program.bbs$id(), effects, rootView, surface, mode);
    }

    public ColorMaskUniformScope(int program, ColorEffects effects, Matrix4f rootView)
    {
        this(program, effects, rootView, SurfaceColor.DISABLED, 0);
    }

    public ColorMaskUniformScope(int program, ColorEffects effects, Matrix4f rootView, SurfaceColor surface, int mode)
    {
        this.program = program;
        this.enabled = GL20.glGetUniformLocation(program, "bbsColorMaskEnabled");
        this.adjustments = GL20.glGetUniformLocation(program, "bbsColorAdjustments");
        this.transform = GL20.glGetUniformLocation(program, "bbsColorMaskFromView");
        this.shape = GL20.glGetUniformLocation(program, "bbsColorMaskShape");
        this.surfaceTint = GL20.glGetUniformLocation(program, "bbsSurfaceTint");
        this.surfaceMode = GL20.glGetUniformLocation(program, "bbsSurfaceMode");
        this.surfaceFlat = GL20.glGetUniformLocation(program, "bbsSurfaceFlat");
        this.previousFlat = this.surfaceFlat < 0 ? 0F : GL20.glGetUniformf(program, this.surfaceFlat);
        this.previousMode = this.surfaceMode < 0 ? 0 : GL20.glGetUniformi(program, this.surfaceMode);
        if (this.surfaceTint >= 0) GL20.glGetUniformfv(program, this.surfaceTint, this.previousTint);
        this.previousEnabled = GL20.glGetUniformi(program, this.enabled);
        GL20.glGetUniformfv(program, this.adjustments, this.previousAdjustments);
        GL20.glGetUniformfv(program, this.transform, this.previousTransform);
        GL20.glGetUniformfv(program, this.shape, this.previousShape);

        SpatialColorMask mask = effects.mask();
        Matrix4f fromView = ColorMaskMatrices.fromView(mask, rootView);
        boolean valid = fromView != null;
        this.paint = new PaintUniformScope(program, effects.paint(), rootView);

        int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

        try
        {
            GL20.glUseProgram(this.program);
            GL20.glUniform1i(this.enabled, 1);
            GL20.glUniform4f(this.adjustments, effects.brightness(), effects.contrast(), effects.hue() / 360F, effects.saturation());
            GL20.glUniformMatrix4fv(this.transform, false, (valid ? fromView : new Matrix4f()).get(new float[16]));
            GL20.glUniform3f(this.shape, mask.shape() == SpatialColorMask.Shape.BOX ? 0F : 1F, mask.softness(),
                !mask.enabled() ? 2F : valid ? 1F : 0F);
            GL20.glUniform4f(this.surfaceTint, surface.red(), surface.green(), surface.blue(), surface.intensity());
            GL20.glUniform1i(this.surfaceMode, mode);

            if (this.surfaceFlat >= 0)
            {
                GL20.glUniform1f(this.surfaceFlat, surface.flatMix());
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
        this.paint.close();
        int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

        try
        {
            GL20.glUseProgram(this.program);
            GL20.glUniform1i(this.enabled, this.previousEnabled);
            GL20.glUniform4fv(this.adjustments, this.previousAdjustments);
            GL20.glUniformMatrix4fv(this.transform, false, this.previousTransform);
            GL20.glUniform3fv(this.shape, this.previousShape);
            GL20.glUniform4fv(this.surfaceTint, this.previousTint);
            GL20.glUniform1i(this.surfaceMode, this.previousMode);

            if (this.surfaceFlat >= 0)
            {
                GL20.glUniform1f(this.surfaceFlat, this.previousFlat);
            }
        }
        finally
        {
            GL20.glUseProgram(previousProgram);
        }
    }
}
