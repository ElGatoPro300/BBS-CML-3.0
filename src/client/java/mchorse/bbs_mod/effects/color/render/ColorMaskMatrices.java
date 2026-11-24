package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskSpace;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskVolume;

import org.joml.Matrix4d;
import org.joml.Matrix4f;

import java.util.function.Supplier;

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
        return fromView(volume, bounds, rootView, null);
    }

    /**
     * @param viewToWorld where the view stands in the world, for a volume in the WORLD space (read only for that space,
     *                    so a draw with no such mask never builds it)
     */
    public static Matrix4f fromView(ColorMaskVolume volume, ColorBounds bounds, Matrix4f rootView, Supplier<Matrix4d> viewToWorld)
    {
        ColorMaskVolume.Frame frame = volume.frame(bounds);

        boolean replay = volume.space() == ColorMaskSpace.REPLAY;

        if (frame != null && (volume.space() == ColorMaskSpace.WORLD || replay))
        {
            Matrix4d toWorld = viewToWorld == null ? null : viewToWorld.get();
            /* A volume on a replay is placed around it: the replay is the origin, and a replay that is not there leaves the mask unusable */
            Matrix4d origin = replay ? ColorReplayView.replayToWorld(volume.replayFrom(), volume.replay(), volume.replayMix(), volume.replayRotation()) : new Matrix4d();

            if (toWorld == null || origin == null)
            {
                return null;
            }

            /* Everything is composed in double precision; only the result, with small numbers, is a float */
            Matrix4d inWorld = new Matrix4d(origin).translate(frame.centerX(), frame.centerY(), frame.centerZ())
                .translate(frame.pivotX(), frame.pivotY(), frame.pivotZ())
                .rotateZ(Math.toRadians(volume.rotationZ()))
                .rotateY(Math.toRadians(volume.rotationY()))
                .rotateX(Math.toRadians(volume.rotationX()))
                .translate(-frame.pivotX(), -frame.pivotY(), -frame.pivotZ())
                .scale(frame.halfX(), frame.halfY(), frame.halfZ());
            Matrix4f fromWorld = new Matrix4f().set(inWorld.invert().mul(toWorld));

            return fromWorld.isFinite() ? fromWorld : null;
        }

        if (frame == null || !rootView.isFinite() || Math.abs(rootView.determinant()) <= 1E-12F)
        {
            return null;
        }

        Matrix4f matrix = new Matrix4f().translate((float) frame.centerX(), (float) frame.centerY(), (float) frame.centerZ())
            .translate((float) frame.pivotX(), (float) frame.pivotY(), (float) frame.pivotZ())
            .rotateZ((float) Math.toRadians(volume.rotationZ()))
            .rotateY((float) Math.toRadians(volume.rotationY()))
            .rotateX((float) Math.toRadians(volume.rotationX()))
            .translate((float) -frame.pivotX(), (float) -frame.pivotY(), (float) -frame.pivotZ())
            .scale((float) frame.halfX(), (float) frame.halfY(), (float) frame.halfZ())
            .invert().mul(new Matrix4f(rootView).invert());

        return matrix.isFinite() ? matrix : null;
    }

    private ColorMaskMatrices()
    {}
}
