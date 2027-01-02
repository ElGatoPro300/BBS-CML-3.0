package mchorse.bbs_mod.graphics;

import net.minecraft.client.Minecraft;

import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector4f;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;

import java.util.ArrayList;
import java.util.List;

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
    public static final CompareOp CLOSER_OR_EQUAL = CompareOp.GREATER_THAN_OR_EQUAL;

    /** Depth func that passes fragments strictly closer than the stored depth. */
    public static final CompareOp CLOSER = CompareOp.GREATER_THAN;

    /** Depth func that passes fragments strictly farther than the stored depth. */
    public static final CompareOp FARTHER = CompareOp.LESS_THAN;

    /** Depth value of an empty depth buffer, which is also the farthest depth. */
    public static final double FARTHEST = RenderSystem.DEFAULT_DEPTH_CLEAR_VALUE;

    public static final double NEAREST = 1D - FARTHEST;

    public static void depthCloserOrEqual()
    {
        GlState.depthFunc(CLOSER_OR_EQUAL);
    }

    /** Sets the offset of the drawn faces with the signs of classic GL depth: negative values bring them closer. */
    public static void polygonOffset(float factor, float units)
    {
        GlState.polygonOffset(-factor, -units);
    }

    /** Clears the bound depth buffer to the farthest depth. */
    public static void clearDepth()
    {
        clear(false, true);
    }

    /** Clears the color of the bound target to transparent. */
    public static void clearColor()
    {
        clear(true, false);
    }

    /** Clears the color of the bound target to transparent and its depth to the farthest one. */
    public static void clearColorAndDepth()
    {
        clear(true, true);
    }

    /** Clears the depth of the bound target, which the shared code made itself. */
    public static void clearDepthAttachment()
    {
        clear(false, true);
    }

    /** With the numbers of OpenGL that the shared code has. */
    public static void clear(int mask)
    {
        clear((mask & 0x4000) != 0, (mask & 0x100) != 0);
    }

    private static void clear(boolean clearColor, boolean clearDepth)
    {
        GpuDevice device = RenderSystem.tryGetDevice();

        if (device == null)
        {
            return;
        }

        List<GpuTexture> colors = new ArrayList<>(2);
        GpuTexture depth = null;
        Framebuffer fb = Framebuffer.current();
        OffscreenTarget offscreen = OffscreenTarget.current();

        if (fb != null)
        {
            for (GpuTextureView cv : fb.getColorTextureViews())
            {
                if (cv != null && !cv.isClosed())
                {
                    colors.add(cv.texture());
                }
            }

            GpuTextureView dv = fb.getDepthTextureView();
            depth = dv != null && !dv.isClosed() ? dv.texture() : null;
        }
        else if (offscreen != null)
        {
            GpuTextureView cv = offscreen.colorView();
            GpuTextureView dv = offscreen.depthView();

            if (cv != null && !cv.isClosed())
            {
                colors.add(cv.texture());
            }

            depth = dv != null && !dv.isClosed() ? dv.texture() : null;
        }
        else
        {
            RenderTarget mc = Framebuffer.currentMinecraft();

            if (mc == null && Minecraft.getInstance().gameRenderer != null)
            {
                mc = Minecraft.getInstance().getMainRenderTarget();
            }

            if (mc != null)
            {
                if (mc.getColorTexture() != null && !mc.getColorTexture().isClosed())
                {
                    colors.add(mc.getColorTexture());
                }

                depth = mc.getDepthTexture();
            }
        }

        boolean validColor = clearColor && !colors.isEmpty();
        boolean validDepth = clearDepth && depth != null && !depth.isClosed();
        CommandEncoder encoder = device.createCommandEncoder();
        Vector4f zero = new Vector4f(0F, 0F, 0F, 0F);

        if (validColor && validDepth)
        {
            encoder.clearColorAndDepthTextures(colors.get(0), zero, depth, FARTHEST);

            for (int i = 1; i < colors.size(); i++)
            {
                encoder.clearColorTexture(colors.get(i), zero);
            }
        }
        else if (validColor)
        {
            for (GpuTexture color : colors)
            {
                encoder.clearColorTexture(color, zero);
            }
        }
        else if (validDepth)
        {
            encoder.clearDepthTexture(depth, FARTHEST);
        }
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
