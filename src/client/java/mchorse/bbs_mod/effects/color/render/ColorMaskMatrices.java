package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskVolume;

import org.joml.Matrix4f;

/** Shared conversion from view-space vertices to a normalized mask volume. */
public final class ColorMaskMatrices
{
    public static Matrix4f fromView(SpatialColorMask mask, Matrix4f rootView)
    {
        if (mask.size().x() <= 0F || mask.size().y() <= 0F || mask.size().z() <= 0F
            || !rootView.isFinite() || Math.abs(rootView.determinant()) <= 1E-12F)
        {
            return null;
        }

        Matrix4f matrix = new Matrix4f().translate(mask.position().x(), mask.position().y(), mask.position().z())
            .rotateZ((float) Math.toRadians(mask.rotation().z()))
            .rotateY((float) Math.toRadians(mask.rotation().y()))
            .rotateX((float) Math.toRadians(mask.rotation().x()))
            .scale(mask.size().x() / 2F, mask.size().y() / 2F, mask.size().z() / 2F)
            .invert().mul(new Matrix4f(rootView).invert());

        return matrix.isFinite() ? matrix : null;
    }

    /** The same conversion for a volume of a colour modifier, placed in the bounds of the form when it is relative to them. */
    public static Matrix4f fromView(ColorMaskVolume volume, ColorBounds bounds, Matrix4f rootView)
    {
        ColorMaskVolume.Frame frame = volume.frame(bounds);

        if (frame == null || !rootView.isFinite() || Math.abs(rootView.determinant()) <= 1E-12F)
        {
            return null;
        }

        Matrix4f matrix = new Matrix4f().translate((float) frame.centerX(), (float) frame.centerY(), (float) frame.centerZ())
            .rotateZ((float) Math.toRadians(volume.rotationZ()))
            .rotateY((float) Math.toRadians(volume.rotationY()))
            .rotateX((float) Math.toRadians(volume.rotationX()))
            .scale((float) frame.halfX(), (float) frame.halfY(), (float) frame.halfZ())
            .invert().mul(new Matrix4f(rootView).invert());

        return matrix.isFinite() ? matrix : null;
    }

    private ColorMaskMatrices()
    {}
}
