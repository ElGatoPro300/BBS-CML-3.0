package mchorse.bbs_mod.graphics;

import org.joml.Matrix4f;
import org.joml.Vector2f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Single source of truth for the engine's depth convention.
 *
 * <p>Since 26.2 the engine renders with reverse-Z: depth clears to 0, nearer
 * fragments have greater depth and projections swap near/far, using a 0..1 clip
 * range when the device supports it. Every BBS depth test, depth clear and
 * projection matrix must go through here instead of assuming classic GL depth.</p>
 */
public final class DepthConvention
{
    /** Depth func that passes fragments closer than or at the stored depth. */
    public static final int CLOSER_OR_EQUAL = GL11.GL_GEQUAL;

    /** Depth func that passes fragments strictly closer than the stored depth. */
    public static final int CLOSER = GL11.GL_GREATER;

    /** Depth func that passes fragments strictly farther than the stored depth. */
    public static final int FARTHER = GL11.GL_LESS;

    public static final CompareOp CLOSER_OR_EQUAL_OP = CompareOp.GREATER_THAN_OR_EQUAL;

    /** Depth value of an empty depth buffer, which is also the farthest depth. */
    public static final double FARTHEST = RenderSystem.DEFAULT_DEPTH_CLEAR_VALUE;

    public static final double NEAREST = 1D - FARTHEST;

    public static void depthCloserOrEqual()
    {
        GlStateManager._depthFunc(CLOSER_OR_EQUAL);
    }

    /** Sets the offset of the drawn faces with the signs of classic GL depth: negative values bring them closer. */
    public static void polygonOffset(float factor, float units)
    {
        GlStateManager._polygonOffset(-factor, -units);
    }

    /** Clears the bound depth buffer to the farthest depth. */
    public static void clearDepth()
    {
        clear(GL11.GL_DEPTH_BUFFER_BIT);
    }

    /** Clears the given buffers, ensuring depth clears to the farthest depth. */
    public static void clear(int mask)
    {
        if ((mask & GL11.GL_DEPTH_BUFFER_BIT) != 0)
        {
            GL11.glClearDepth(FARTHEST);
        }

        GL11.glClear(mask);
    }

    /** Clears the depth attachment of the bound draw framebuffer to the farthest depth. */
    public static void clearDepthAttachment()
    {
        GL30.glClearBufferfv(GL30.GL_DEPTH, 0, new float[] {(float) FARTHEST});
    }

    /** Sets a perspective projection the way vanilla's Projection builds it. */
    public static Matrix4f perspective(Matrix4f dest, float fovRadians, float aspect, float near, float far)
    {
        return dest.setPerspective(fovRadians, aspect, far, near, isZeroToOne());
    }

    /** Sets an orthographic projection the way vanilla's Projection builds it. */
    public static Matrix4f ortho(Matrix4f dest, float left, float right, float bottom, float top, float near, float far)
    {
        return dest.setOrtho(left, right, bottom, top, far, near, isZeroToOne());
    }

    /**
     * Converts a classic GL projection (near at NDC z -1, far at +1), such as the
     * ones built by the domain {@code Camera}, into the engine's depth convention.
     * Only the clip-space z row changes, so x/y projection math is unaffected.
     */
    public static Matrix4f fromClassic(Matrix4f classic)
    {
        Matrix4f result = new Matrix4f(classic);
        boolean zeroToOne = isZeroToOne();
        float scale = zeroToOne ? -0.5F : -1F;
        float wScale = zeroToOne ? 0.5F : 0F;

        result.m02(classic.m02() * scale + classic.m03() * wScale);
        result.m12(classic.m12() * scale + classic.m13() * wScale);
        result.m22(classic.m22() * scale + classic.m23() * wScale);
        result.m32(classic.m32() * scale + classic.m33() * wScale);

        return result;
    }

    /** Undoes {@link #fromClassic(Matrix4f)}, for what expects the planes of a classic GL projection. */
    public static Matrix4f toClassic(Matrix4f projection)
    {
        Matrix4f result = new Matrix4f(projection);
        boolean zeroToOne = isZeroToOne();
        float scale = zeroToOne ? -2F : -1F;
        float wScale = zeroToOne ? 1F : 0F;

        result.m02(projection.m02() * scale + projection.m03() * wScale);
        result.m12(projection.m12() * scale + projection.m13() * wScale);
        result.m22(projection.m22() * scale + projection.m23() * wScale);
        result.m32(projection.m32() * scale + projection.m33() * wScale);

        return result;
    }

    /**
     * The two terms of a projection with perspective that turn what a depth texture holds into the distance along
     * the look of the camera: {@code y / (depth + x)}. The farther something is, the closer to 0 the sum gets.
     */
    public static Vector2f distanceTerms(Matrix4f projection)
    {
        return isZeroToOne()
            ? new Vector2f(projection.m22(), projection.m32())
            : new Vector2f((projection.m22() - 1F) / 2F, projection.m32() / 2F);
    }

    private static boolean isZeroToOne()
    {
        return RenderSystem.getDevice().getDeviceInfo().isZZeroToOne();
    }

    private DepthConvention()
    {}
}
