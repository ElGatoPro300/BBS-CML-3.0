package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.ProgramBindings;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.platform.Programs;

import org.joml.Matrix4f;

import com.mojang.blaze3d.opengl.GlProgram;

import org.lwjgl.opengl.GL20;

/** Color mask parameters; no active effect is stored outside this draw scope. */
public final class ColorMaskUniformScope implements AutoCloseable
{
    private final byte[] previous = BBSUniforms.COLOR_MASK.snapshot();
    private final PaintUniformScope paint;

    public static boolean supports(GlProgram program)
    {
        return program != null && program.getProgramId() > 0
            && (ProgramBindings.get(program).block(BBSUniforms.COLOR_MASK.getName()) >= 0
                || GL20.glGetUniformLocation(program.getProgramId(), "bbsColorMaskEnabled") >= 0);
    }

    public static boolean supports(GpuProgram program)
    {
        return supports(Programs.vanilla(program));
    }

    /** @return whether it can redraw the surface for a glow or a luminous paint */
    public static boolean supportsSurface(GpuProgram program)
    {
        return BBSUniforms.hasField(Programs.vanilla(program), "bbsSurfaceMode");
    }

    public ColorMaskUniformScope(GpuProgram program, ColorEffects effects, Matrix4f rootView, SurfaceColor surface, int mode)
    {
        this(effects, rootView, surface, mode);
    }

    public ColorMaskUniformScope(ColorEffects effects, Matrix4f rootView)
    {
        this(effects, rootView, SurfaceColor.DISABLED, 0);
    }

    public ColorMaskUniformScope(ColorEffects effects, Matrix4f rootView, SurfaceColor surface, int mode)
    {
        SpatialColorMask mask = effects.mask();
        Matrix4f fromView = ColorMaskMatrices.fromView(mask, rootView);
        boolean valid = fromView != null;

        this.paint = new PaintUniformScope(effects.paint(), rootView);

        BBSUniforms.COLOR_MASK.set("bbsColorMaskEnabled", 1);
        BBSUniforms.COLOR_MASK.set("bbsColorAdjustments", effects.brightness(), effects.contrast(), effects.hue() / 360F, effects.saturation());
        BBSUniforms.COLOR_MASK.set("bbsColorMaskFromView", valid ? fromView : new Matrix4f());
        BBSUniforms.COLOR_MASK.set("bbsColorMaskShape", mask.shape() == SpatialColorMask.Shape.BOX ? 0F : 1F, mask.softness(),
            !mask.enabled() ? 2F : valid ? 1F : 0F);
        BBSUniforms.COLOR_MASK.set("bbsSurfaceTint", surface.red(), surface.green(), surface.blue(), surface.intensity());
        BBSUniforms.COLOR_MASK.set("bbsSurfaceMode", mode);
        BBSUniforms.COLOR_MASK.set("bbsSurfaceFlat", surface.flatMix());
    }

    @Override
    public void close()
    {
        this.paint.close();
        BBSUniforms.COLOR_MASK.restore(this.previous);
    }
}
