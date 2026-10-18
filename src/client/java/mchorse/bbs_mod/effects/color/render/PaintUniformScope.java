package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;

import org.joml.Matrix4f;

/** Paint retains its own volume when grading has a different volume. */
public final class PaintUniformScope implements AutoCloseable
{
    private final byte[] previous = BBSUniforms.PAINT.snapshot();

    public PaintUniformScope(SurfaceColor paint, Matrix4f rootView)
    {
        SpatialColorMask mask = paint.mask();
        Matrix4f matrix = ColorMaskMatrices.fromView(mask, rootView);

        BBSUniforms.PAINT.set("bbsPaintTint", paint.red(), paint.green(), paint.blue(), paint.intensity());
        BBSUniforms.PAINT.set("bbsPaintFromView", matrix == null ? new Matrix4f() : matrix);
        BBSUniforms.PAINT.set("bbsPaintShape", mask.shape() == SpatialColorMask.Shape.BOX ? 0F : 1F, mask.softness(),
            !mask.enabled() ? 2F : matrix == null ? 0F : 1F);
    }

    @Override
    public void close()
    {
        BBSUniforms.PAINT.restore(this.previous);
    }
}
