package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.modifiers.geometry.ShapedStack;
import mchorse.bbs_mod.rendering.soft.SoftClass;
import mchorse.bbs_mod.rendering.soft.SoftDrawSpec;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;
import mchorse.bbs_mod.rendering.soft.SoftRange;
import mchorse.bbs_mod.rendering.soft.SoftSortKey;

import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;

import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/**
 * Soft queue entry point for forms that are one self-contained draw (a
 * billboard, an extruded texture, ...): the draw is replayed with the textures
 * and culling it had when it was submitted, and anything else it needs (shader,
 * lightmap, blend) it sets itself, as it does live.
 */
public final class SoftFlatDraw
{
    private SoftFlatDraw()
    {}

    /**
     * @param distanceSq the squared eye-space distance used for sorting, only asked for when the draw is queued
     * @param draw       the whole draw; it must not depend on state the caller changes after returning
     * @return {@code true} if the draw was queued and must not be drawn live
     */
    public static boolean tryDefer(float alpha, boolean ui, boolean picking, boolean depthWrite, DoubleSupplier distanceSq, Runnable draw)
    {
        SoftTransparency soft = BBSModClient.getSoftTransparency();

        if (!soft.getGate().shouldDefer(alpha, ui, picking))
        {
            return false;
        }

        SoftTextureState textures = SoftTextureState.capture();
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        SoftDrawSpec spec = new SoftDrawSpec(
            SoftSortKey.of(0D, distanceSq.getAsDouble()),
            depthWrite && SoftOpacityPolicy.writesDepth(alpha)
        ).withAlpha(alpha);

        soft.getQueue().submit(spec, replaying(textures, cull, draw));

        return true;
    }

    /**
     * Same as {@link #tryDefer} for a draw that is translucent whatever the alpha of its color (a fluid, whose texture is): it is queued whenever the
     * frame allows it, and writes depth only when its alpha is nearly opaque.
     */
    public static boolean tryDeferTranslucent(float alpha, boolean ui, boolean picking, DoubleSupplier distanceSq, Runnable draw)
    {
        SoftTransparency soft = BBSModClient.getSoftTransparency();

        if (!soft.getGate().canDefer(ui, picking))
        {
            return false;
        }

        SoftTextureState textures = SoftTextureState.capture();
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        SoftDrawSpec spec = new SoftDrawSpec(SoftSortKey.of(0D, distanceSq.getAsDouble()), SoftOpacityPolicy.writesDepth(alpha)).withAlpha(alpha);

        soft.getQueue().submit(spec, replaying(textures, cull, draw));

        return true;
    }

    /** Same as {@link #tryDefer} for a draw that sorts by a key of its own (several draws that share one distance). */
    public static boolean tryDefer(float alpha, boolean ui, boolean picking, boolean depthWrite, SoftSortKey key, Runnable draw)
    {
        SoftTransparency soft = BBSModClient.getSoftTransparency();

        if (!soft.getGate().shouldDefer(alpha, ui, picking))
        {
            return false;
        }

        SoftTextureState textures = SoftTextureState.capture();
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        soft.getQueue().submit(new SoftDrawSpec(key, depthWrite && SoftOpacityPolicy.writesDepth(alpha)).withAlpha(alpha), replaying(textures, cull, draw));

        return true;
    }

    /**
     * Same as {@link #tryDefer} for a draw with No shading: under Iris it is replayed after the shader pack
     * composed the frame, so the pack lighting and shadows do not touch it. The caller builds the draw with
     * the BBS model shader.
     *
     * @param flag      whether the form asks for no shading
     * @param depthTest false for zero-thickness flats, whose captured depth does not match the pack depth
     */
    public static boolean tryDeferPostComposite(float alpha, boolean flag, boolean ui, boolean picking, boolean depthWrite, boolean depthTest, DoubleSupplier distanceSq, Runnable draw)
    {
        return tryDeferPostComposite(alpha, flag, ui, picking, depthWrite, depthTest, false, distanceSq, draw);
    }

    /** @param opaqueDepth whether the draw is tested against the opaque depth of the pack only, so it is still seen behind the soft forms (see {@link SoftDrawSpec#opaqueDepth()}) */
    public static boolean tryDeferPostComposite(float alpha, boolean flag, boolean ui, boolean picking, boolean depthWrite, boolean depthTest, boolean opaqueDepth, DoubleSupplier distanceSq, Runnable draw)
    {
        SoftTransparency soft = BBSModClient.getSoftTransparency();

        if (!soft.getGate().shouldDeferPostComposite(alpha, flag, ui, picking))
        {
            return false;
        }

        SoftTextureState textures = SoftTextureState.capture();
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        SoftDrawSpec spec = new SoftDrawSpec(SoftSortKey.of(0D, distanceSq.getAsDouble()), depthWrite && SoftOpacityPolicy.writesDepth(alpha), depthTest, opaqueDepth).withAlpha(alpha);

        soft.getPostComposite().submit(spec, replaying(textures, cull, draw));

        return true;
    }

    /**
     * A draw that goes to the post-composite queue whenever there is a shader pack, whatever its alpha: the pack drew the form with its
     * own program, and this one draws it again after the pack composed the frame, with a program of ours (the colour effects the pack
     * program cannot take). It writes no depth.
     *
     * @param depthTest whether it is tested against the depth of the scene
     */
    public static boolean deferPostComposite(boolean ui, boolean picking, boolean depthTest, DoubleSupplier distanceSq, Runnable draw)
    {
        SoftTransparency soft = BBSModClient.getSoftTransparency();

        if (!soft.getGate().canDeferPostComposite(ui, picking))
        {
            return false;
        }

        SoftTextureState textures = SoftTextureState.capture();
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        soft.getPostComposite().submit(new SoftDrawSpec(SoftSortKey.of(0D, distanceSq.getAsDouble()), false, depthTest), replaying(textures, cull, draw));

        return true;
    }

    /**
     * Same as {@link #tryDefer} for a form that is long as it is seen: what is among its parts is drawn among them.
     *
     * @param color draws what is in a range, and leaves depth alone
     * @param end   closes the form once all of it is drawn: its depth, for what is drawn later
     */
    public static boolean tryDeferSlices(float alpha, boolean ui, boolean picking, Supplier<SoftSlices> slices, Consumer<SoftRange> color, Runnable end)
    {
        SoftTransparency soft = BBSModClient.getSoftTransparency();

        return soft.getGate().shouldDefer(alpha, ui, picking) && submit(soft.getQueue(), alpha, slices.get(), color, end);
    }

    /** The same with No shading, see {@link #tryDeferPostComposite}. */
    public static boolean tryDeferSlicesPostComposite(float alpha, boolean flag, boolean ui, boolean picking, Supplier<SoftSlices> slices, Consumer<SoftRange> color, Runnable end)
    {
        SoftTransparency soft = BBSModClient.getSoftTransparency();

        return soft.getGate().shouldDeferPostComposite(alpha, flag, ui, picking) && submit(soft.getPostComposite(), alpha, slices.get(), color, end);
    }

    private static boolean submit(SoftDrawQueue queue, float alpha, SoftSlices slices, Consumer<SoftRange> color, Runnable end)
    {
        SoftTextureState textures = SoftTextureState.capture();
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        for (int i = 0; i < slices.count(); i++)
        {
            int slice = i;

            queue.submit(new SoftDrawSpec(slices.key(i), false).withAlpha(alpha), replaying(textures, cull, () -> color.accept(slices.range(slice))), slices, i);
        }

        queue.submit(new SoftDrawSpec(slices.end(), false).withAlpha(alpha), replaying(textures, cull, end));

        return true;
    }

    /**
     * Whether a live draw of a body has nothing to show: a form with no opacity is not queued, and drawn now its invisible fragments would still write depth and cut what is drawn after it
     * (the entities and forms behind it). A preview and picking keep the draw.
     */
    public static boolean hiddenBody(float alpha, boolean ui, boolean picking)
    {
        return !ui && !picking && SoftOpacityPolicy.classify(alpha) == SoftClass.HIDDEN;
    }

    /** Squared distance from the camera to the draw root, in eye space (valid for both shader paths). */
    public static double eyeDistanceSq(MatrixStack stack)
    {
        return eyeDistanceSq(stack, 0F, 0F, 0F);
    }

    /** Same as {@link #eyeDistanceSq(MatrixStack)} for a point given in the local space of the stack. */
    public static double eyeDistanceSq(MatrixStack stack, float x, float y, float z)
    {
        Vector3f position = new Vector3f(x, y, z);

        new Matrix4f(BBSRendering.getModelViewMatrix()).mul(seen(stack, position)).transformPosition(position);

        return SoftSortKey.lengthSq(position.x, position.y, position.z);
    }

    /** @return where a point of what is drawn with a stack is seen: the stack does not say it while the geometry modifiers move the points one by one */
    public static Matrix4f seen(MatrixStack stack, Vector3f point)
    {
        GeometryStream stream = FormUtilsClient.getProvider().getStream();

        return stream == null ? stack.peek().getPositionMatrix() : stream.follow(stack.peek().getPositionMatrix(), point);
    }

    /** A stack of its own with the matrices of the top of {@code stack}, safe to keep after the caller moves on. */
    public static MatrixStack copyOf(MatrixStack stack)
    {
        return ShapedStack.copyOf(stack);
    }

    /** What the geometry modifiers do to the points of the draw goes with it. */
    private static Runnable replaying(SoftTextureState textures, boolean cull, Runnable draw)
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        GeometryStream stream = consumers.getStream();

        return stream == null ? () -> replay(textures, cull, draw) : () -> replay(textures, cull, () -> consumers.deforming(stream, draw));
    }

    private static void replay(SoftTextureState textures, boolean cull, Runnable draw)
    {
        boolean previousCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        textures.apply();
        setCull(cull);

        try
        {
            draw.run();
        }
        finally
        {
            setCull(previousCull);
        }
    }

    private static void setCull(boolean enabled)
    {
        if (enabled)
        {
            GlStateManager._enableCull();
        }
        else
        {
            GlStateManager._disableCull();
        }
    }
}
