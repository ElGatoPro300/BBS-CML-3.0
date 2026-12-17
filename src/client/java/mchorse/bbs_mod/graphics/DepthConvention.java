package mchorse.bbs_mod.graphics;

import net.minecraft.client.Minecraft;

import org.joml.Matrix4f;
import org.joml.Vector4f;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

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
    public static final int CLOSER_OR_EQUAL = GL11.GL_GEQUAL;

    /** Depth func that passes fragments strictly closer than the stored depth. */
    public static final int CLOSER = GL11.GL_GREATER;

    public static final CompareOp CLOSER_OR_EQUAL_OP = CompareOp.GREATER_THAN_OR_EQUAL;

    /** Depth value of an empty depth buffer, which is also the farthest depth. */
    public static final double FARTHEST = RenderSystem.DEFAULT_DEPTH_CLEAR_VALUE;

    public static final double NEAREST = 1D - FARTHEST;

    public static void depthCloserOrEqual()
    {
        GlState._depthFunc(CLOSER_OR_EQUAL);
    }

    /** Pulls coplanar decals (glints, overlays) slightly toward the camera under reverse-Z. */
    public static void pullTowardCamera(float slope, float units)
    {
        GlState._polygonOffset(slope, units);
    }

    /** Clears the bound depth buffer to the farthest depth. */
    public static void clearDepth()
    {
        clear(GL11.GL_DEPTH_BUFFER_BIT);
    }

    /** Clears the given buffers, ensuring depth clears to the farthest depth. */
    public static void clear(int mask)
    {
        if (!GlState.isOpenGl())
        {
            clearRenderPearl((mask & GL11.GL_COLOR_BUFFER_BIT) != 0, (mask & GL11.GL_DEPTH_BUFFER_BIT) != 0);

            return;
        }

        if ((mask & GL11.GL_DEPTH_BUFFER_BIT) != 0)
        {
            GL11.glClearDepth(FARTHEST);
        }

        GL11.glClear(mask);
    }

    /** Clears the depth attachment of the bound draw framebuffer to the farthest depth. */
    public static void clearDepthAttachment()
    {
        if (!GlState.isOpenGl())
        {
            clearRenderPearl(false, true);

            return;
        }

        GL30.glClearBufferfv(GL30.GL_DEPTH, 0, new float[] {(float) FARTHEST});
    }

    private static void clearRenderPearl(boolean clearColor, boolean clearDepth)
    {
        GpuDevice device = RenderSystem.tryGetDevice();

        if (device == null)
        {
            return;
        }

        List<GpuTexture> colors = new ArrayList<>(2);
        GpuTexture depth = null;
        OffscreenTarget offscreen = OffscreenTarget.current();

        if (offscreen != null)
        {
            GpuTextureView cv = offscreen.colorView();
            GpuTextureView dv = offscreen.depthView();

            if (cv != null && !cv.isClosed())
            {
                colors.add(cv.texture());
            }

            depth = dv != null && !dv.isClosed() ? dv.texture() : null;
        }
        else if (Framebuffer.current() != null)
        {
            Framebuffer fb = Framebuffer.current();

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
        else
        {
            RenderTarget mc = Framebuffer.currentMinecraft();

            if (mc == null && Minecraft.getInstance().gameRenderer != null)
            {
                mc = Minecraft.getInstance().gameRenderer.mainRenderTarget();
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

    private static boolean isZeroToOne()
    {
        return RenderSystem.getDevice().getDeviceInfo().isZZeroToOne();
    }

    private DepthConvention()
    {}
}
