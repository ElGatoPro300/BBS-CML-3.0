package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.mixin.client.GpuDeviceAccessor;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.backend.opengl.GlDevice;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Centralized adapter over Minecraft 26.4's instance-based {@link GlStateManager}.
 * Safely no-ops when the active RenderPearl backend is not OpenGL (e.g. Vulkan).
 */
public final class GlState
{
    private static final Logger LOGGER = LoggerFactory.getLogger("BBS/Vulkan");
    private static final boolean TRACE_NON_GL = Boolean.getBoolean("bbs.vulkan.traceGl");
    private static final Set<String> LOGGED_CALLS = ConcurrentHashMap.newKeySet();
    private static final ThreadLocal<Boolean> CULL_ENABLED = ThreadLocal.withInitial(() -> Boolean.TRUE);
    private static final ThreadLocal<Integer> CULL_FACE = ThreadLocal.withInitial(() -> GL11.GL_BACK);
    private static final ThreadLocal<Boolean> FORCE_DOUBLE_SIDED = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final ThreadLocal<Boolean> DEPTH_WRITE_OVERRIDE = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> COLOR_WRITE_OVERRIDE = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> DEPTH_TEST_OVERRIDE = new ThreadLocal<>();
    private static final ThreadLocal<CompareOp> DEPTH_FUNC_OVERRIDE = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> POLYGON_OFFSET_ENABLED = new ThreadLocal<>();
    private static final ThreadLocal<float[]> POLYGON_OFFSET = ThreadLocal.withInitial(() -> new float[2]);
    private static final ThreadLocal<Boolean> BLEND_ENABLED_OVERRIDE = new ThreadLocal<>();
    private static final ThreadLocal<BlendFunction> BLEND_FUNCTION_OVERRIDE = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> SCISSOR_ENABLED = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final ThreadLocal<int[]> SCISSOR_BOX = ThreadLocal.withInitial(() -> new int[4]);
    private static final ThreadLocal<Boolean> VIEWPORT_SET = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final ThreadLocal<int[]> VIEWPORT = ThreadLocal.withInitial(() -> new int[4]);
    private static volatile boolean loggedNonGlBackend;

    private GlState()
    {}

    public static GlStateManager current()
    {
        GpuDevice device = RenderSystem.tryGetDevice();

        if (device instanceof GpuDeviceAccessor accessor)
        {
            Object backend = accessor.bbs$getBackend();

            if (backend instanceof GlDevice gl)
            {
                return gl.stateManager();
            }

            if (backend != null)
            {
                noteNonGlBackend(backend);
            }
        }

        return null;
    }

    public static boolean isOpenGl()
    {
        return current() != null;
    }

    public static boolean isNonOpenGlBackend()
    {
        GpuDevice device = RenderSystem.tryGetDevice();

        return device instanceof GpuDeviceAccessor accessor
            && accessor.bbs$getBackend() != null
            && !(accessor.bbs$getBackend() instanceof GlDevice);
    }

    private static void noteNonGlBackend(Object backend)
    {
        if (!loggedNonGlBackend)
        {
            loggedNonGlBackend = true;
            LOGGER.info("Running on non-OpenGL RenderPearl backend ({}); legacy GlState calls will no-op.", backend.getClass().getSimpleName());
        }

        if (TRACE_NON_GL)
        {
            String site = StackWalker.getInstance().walk((frames) -> frames
                .skip(2)
                .filter((frame) -> !frame.getClassName().equals(GlState.class.getName()))
                .findFirst()
                .map((frame) -> frame.getClassName() + "#" + frame.getMethodName() + ":" + frame.getLineNumber())
                .orElse("unknown"));

            if (LOGGED_CALLS.add(site))
            {
                LOGGER.warn("Legacy GlState call under non-OpenGL backend at {}", site);
            }
        }
    }

    public static void _enableDepthTest()
    {
        GlStateManager state = current();

        if (state != null)
        {
            state._enableDepthTest();
        }
        else
        {
            DEPTH_TEST_OVERRIDE.set(Boolean.TRUE);
        }
    }

    public static void _disableDepthTest()
    {
        GlStateManager state = current();

        if (state != null)
        {
            state._disableDepthTest();
        }
        else
        {
            DEPTH_TEST_OVERRIDE.set(Boolean.FALSE);
        }
    }

    public static void _depthFunc(int func)
    {
        GlStateManager state = current();

        if (state != null)
        {
            state._depthFunc(func);
        }
        else
        {
            CompareOp op = toCompareOp(func);

            if (op != null)
            {
                DEPTH_FUNC_OVERRIDE.set(op);
            }
        }
    }

    public static void _depthMask(boolean flag)
    {
        GlStateManager state = current();

        if (state != null)
        {
            state._depthMask(flag);
        }
    }

    public static void _enableBlend()
    {
        _enableBlend(0);
    }

    public static void _enableBlend(int index)
    {
        GlStateManager state = current();

        if (state != null)
        {
            state._enableBlend(index);
        }
        else if (index == 0)
        {
            BLEND_ENABLED_OVERRIDE.set(Boolean.TRUE);
        }
    }

    public static void _disableBlend()
    {
        _disableBlend(0);
    }

    public static void _disableBlend(int index)
    {
        GlStateManager state = current();

        if (state != null)
        {
            state._disableBlend(index);
        }
        else if (index == 0)
        {
            BLEND_ENABLED_OVERRIDE.set(Boolean.FALSE);
        }
    }

    public static void _blendFuncSeparate(int srcRgb, int dstRgb, int srcAlpha, int dstAlpha)
    {
        GlStateManager state = current();

        if (state != null)
        {
            state._blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
        }
        else
        {
            BlendFactor sr = toBlendFactor(srcRgb);
            BlendFactor dr = toBlendFactor(dstRgb);
            BlendFactor sa = toBlendFactor(srcAlpha);
            BlendFactor da = toBlendFactor(dstAlpha);

            if (sr != null && dr != null && sa != null && da != null)
            {
                BLEND_FUNCTION_OVERRIDE.set(new BlendFunction(sr, dr, sa, da));
            }
        }
    }

    public static void _colorMask(boolean red, boolean green, boolean blue, boolean alpha)
    {
        int mask = (red ? 1 : 0) | (green ? 2 : 0) | (blue ? 4 : 0) | (alpha ? 8 : 0);

        _colorMask(mask);
    }

    public static void _colorMask(int mask)
    {
        GlStateManager state = current();

        if (state != null)
        {
            state._colorMask(mask);
        }
    }

    public static void _colorMask(int index, int mask)
    {
        GlStateManager state = current();

        if (state != null)
        {
            state._colorMask(index, mask);
        }
    }

    public static boolean isCullEnabled()
    {
        return CULL_ENABLED.get();
    }

    /**
     * The culling state to save before a draw and put back after it: OpenGL asks the driver (a mixin or Iris may have changed it
     * without this class), the other backends read the tracked state that picks the double-sided variant of their pipelines.
     */
    public static boolean queryCullEnabled()
    {
        return isOpenGl() ? GL11.glIsEnabled(GL11.GL_CULL_FACE) : isCullEnabled();
    }

    /**
     * Whether the blend in place drops the source color (its source factor is 0), as the darkening of a negative glow sets it:
     * OpenGL asks the driver, the other backends read the blend override (none means the blend of the pipeline, never that one).
     */
    public static boolean queryBlendSourceZero()
    {
        if (isOpenGl())
        {
            return GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB) == GL11.GL_ZERO;
        }

        BlendFunction blend = BLEND_FUNCTION_OVERRIDE.get();

        return blend != null && blend.color().sourceFactor() == BlendFactor.ZERO;
    }

    public static int getCullFace()
    {
        return CULL_FACE.get();
    }

    public static boolean isFrontFaceCulled()
    {
        return CULL_FACE.get() == GL11.GL_FRONT;
    }

    public static void _cullFace(int mode)
    {
        CULL_FACE.set(mode);

        if (isOpenGl())
        {
            GL11C.glCullFace(mode);
        }
    }

    public static Boolean getDepthWriteOverride()
    {
        return DEPTH_WRITE_OVERRIDE.get();
    }

    public static Boolean getColorWriteOverride()
    {
        return COLOR_WRITE_OVERRIDE.get();
    }

    /** Scopes immutable pipeline depth/color write overrides for RenderPearl backends (no-op when both null). */
    public static WriteScope overrideWrites(Boolean depthWrite, Boolean colorWrite)
    {
        Boolean previousDepth = DEPTH_WRITE_OVERRIDE.get();
        Boolean previousColor = COLOR_WRITE_OVERRIDE.get();

        setOverride(DEPTH_WRITE_OVERRIDE, depthWrite);
        setOverride(COLOR_WRITE_OVERRIDE, colorWrite);

        return new WriteScope(previousDepth, previousColor);
    }

    private static void setOverride(ThreadLocal<Boolean> slot, Boolean value)
    {
        if (value == null)
        {
            slot.remove();
        }
        else
        {
            slot.set(value);
        }
    }

    public static final class WriteScope implements AutoCloseable
    {
        private final Boolean previousDepth;
        private final Boolean previousColor;

        private WriteScope(Boolean previousDepth, Boolean previousColor)
        {
            this.previousDepth = previousDepth;
            this.previousColor = previousColor;
        }

        @Override
        public void close()
        {
            setOverride(DEPTH_WRITE_OVERRIDE, this.previousDepth);
            setOverride(COLOR_WRITE_OVERRIDE, this.previousColor);
        }
    }

    public static boolean isForceDoubleSided()
    {
        return FORCE_DOUBLE_SIDED.get();
    }

    public static void setForceDoubleSided(boolean forceDoubleSided)
    {
        FORCE_DOUBLE_SIDED.set(forceDoubleSided);
    }

    public static void _enableCull()
    {
        CULL_ENABLED.set(Boolean.TRUE);

        GlStateManager state = current();

        if (state != null)
        {
            state._enableCull();
        }
    }

    public static void _disableCull()
    {
        CULL_ENABLED.set(Boolean.FALSE);

        GlStateManager state = current();

        if (state != null)
        {
            state._disableCull();
        }
    }

    public static void _enablePolygonOffset()
    {
        GlStateManager state = current();

        if (state != null)
        {
            state._enablePolygonOffset();
        }
        else
        {
            POLYGON_OFFSET_ENABLED.set(Boolean.TRUE);
        }
    }

    public static void _disablePolygonOffset()
    {
        GlStateManager state = current();

        if (state != null)
        {
            state._disablePolygonOffset();
        }
        else
        {
            POLYGON_OFFSET_ENABLED.set(Boolean.FALSE);
        }
    }

    public static void _polygonOffset(float factor, float units)
    {
        GlStateManager state = current();

        if (state != null)
        {
            state._polygonOffset(factor, units);
        }
        else
        {
            float[] values = POLYGON_OFFSET.get();

            values[0] = factor;
            values[1] = units;
        }
    }

    public static Boolean getDepthTestOverride()
    {
        return DEPTH_TEST_OVERRIDE.get();
    }

    public static void setDepthTestOverride(Boolean value)
    {
        setOverride(DEPTH_TEST_OVERRIDE, value);
    }

    public static CompareOp getDepthFuncOverride()
    {
        return DEPTH_FUNC_OVERRIDE.get();
    }

    public static void setDepthFuncOverride(CompareOp op)
    {
        if (op == null)
        {
            DEPTH_FUNC_OVERRIDE.remove();
        }
        else
        {
            DEPTH_FUNC_OVERRIDE.set(op);
        }
    }

    public static Boolean getPolygonOffsetEnabled()
    {
        return POLYGON_OFFSET_ENABLED.get();
    }

    public static void setPolygonOffsetEnabled(Boolean enabled)
    {
        setOverride(POLYGON_OFFSET_ENABLED, enabled);
    }

    public static float getPolygonOffsetFactor()
    {
        return POLYGON_OFFSET.get()[0];
    }

    public static float getPolygonOffsetUnits()
    {
        return POLYGON_OFFSET.get()[1];
    }

    public static void setPolygonOffsetValues(float factor, float units)
    {
        float[] values = POLYGON_OFFSET.get();

        values[0] = factor;
        values[1] = units;
    }

    public static Boolean getBlendEnabledOverride()
    {
        return BLEND_ENABLED_OVERRIDE.get();
    }

    public static void setBlendEnabledOverride(Boolean enabled)
    {
        setOverride(BLEND_ENABLED_OVERRIDE, enabled);
    }

    public static BlendFunction getBlendFunctionOverride()
    {
        return BLEND_FUNCTION_OVERRIDE.get();
    }

    public static void setBlendFunctionOverride(BlendFunction blend)
    {
        if (blend == null)
        {
            BLEND_FUNCTION_OVERRIDE.remove();
        }
        else
        {
            BLEND_FUNCTION_OVERRIDE.set(blend);
        }
    }

    private static CompareOp toCompareOp(int func)
    {
        return switch (func)
        {
            case GL11.GL_ALWAYS -> CompareOp.ALWAYS_PASS;
            case GL11.GL_LESS -> CompareOp.LESS_THAN;
            case GL11.GL_LEQUAL -> CompareOp.LESS_THAN_OR_EQUAL;
            case GL11.GL_EQUAL -> CompareOp.EQUAL;
            case GL11.GL_NOTEQUAL -> CompareOp.NOT_EQUAL;
            case GL11.GL_GEQUAL -> CompareOp.GREATER_THAN_OR_EQUAL;
            case GL11.GL_GREATER -> CompareOp.GREATER_THAN;
            case GL11.GL_NEVER -> CompareOp.NEVER_PASS;
            default -> null;
        };
    }

    private static BlendFactor toBlendFactor(int factor)
    {
        return switch (factor)
        {
            case GL11.GL_ZERO -> BlendFactor.ZERO;
            case GL11.GL_ONE -> BlendFactor.ONE;
            case GL11.GL_SRC_COLOR -> BlendFactor.SRC_COLOR;
            case GL11.GL_ONE_MINUS_SRC_COLOR -> BlendFactor.ONE_MINUS_SRC_COLOR;
            case GL11.GL_DST_COLOR -> BlendFactor.DST_COLOR;
            case GL11.GL_ONE_MINUS_DST_COLOR -> BlendFactor.ONE_MINUS_DST_COLOR;
            case GL11.GL_SRC_ALPHA -> BlendFactor.SRC_ALPHA;
            case GL11.GL_ONE_MINUS_SRC_ALPHA -> BlendFactor.ONE_MINUS_SRC_ALPHA;
            case GL11.GL_DST_ALPHA -> BlendFactor.DST_ALPHA;
            case GL11.GL_ONE_MINUS_DST_ALPHA -> BlendFactor.ONE_MINUS_DST_ALPHA;
            case GL14.GL_CONSTANT_COLOR -> BlendFactor.CONSTANT_COLOR;
            case GL14.GL_ONE_MINUS_CONSTANT_COLOR -> BlendFactor.ONE_MINUS_CONSTANT_COLOR;
            case GL14.GL_CONSTANT_ALPHA -> BlendFactor.CONSTANT_ALPHA;
            case GL14.GL_ONE_MINUS_CONSTANT_ALPHA -> BlendFactor.ONE_MINUS_CONSTANT_ALPHA;
            case GL11.GL_SRC_ALPHA_SATURATE -> BlendFactor.SRC_ALPHA_SATURATE;
            default -> null;
        };
    }

    public static boolean isScissorEnabled()
    {
        return SCISSOR_ENABLED.get();
    }

    public static int[] getScissorBox()
    {
        return SCISSOR_BOX.get().clone();
    }

    public static boolean hasViewport()
    {
        return VIEWPORT_SET.get();
    }

    public static int[] getViewport()
    {
        return VIEWPORT.get().clone();
    }

    public static void resetViewport()
    {
        VIEWPORT_SET.set(Boolean.FALSE);
    }

    public static void _enableScissorTest()
    {
        SCISSOR_ENABLED.set(Boolean.TRUE);

        GlStateManager state = current();

        if (state != null)
        {
            state._enableScissorTest();
        }
    }

    public static void _disableScissorTest()
    {
        SCISSOR_ENABLED.set(Boolean.FALSE);

        GlStateManager state = current();

        if (state != null)
        {
            state._disableScissorTest();
        }
    }

    public static void _scissorBox(int x, int y, int width, int height)
    {
        int[] box = SCISSOR_BOX.get();

        box[0] = x;
        box[1] = y;
        box[2] = width;
        box[3] = height;

        if (isOpenGl())
        {
            GL11C.glScissor(x, y, width, height);
        }
    }

    public static void _viewport(int x, int y, int width, int height)
    {
        int[] vp = VIEWPORT.get();

        vp[0] = x;
        vp[1] = y;
        vp[2] = width;
        vp[3] = height;
        VIEWPORT_SET.set(Boolean.TRUE);

        if (isOpenGl())
        {
            GL11C.glViewport(x, y, width, height);
        }
    }

    public static void _activeTexture(int texture)
    {
        GlStateManager state = current();

        if (state != null)
        {
            state._activeTexture(texture);
        }
    }

    public static int _genTexture()
    {
        GlStateManager state = current();

        return state != null ? state._genTexture() : 0;
    }

    public static void _deleteTexture(int texture)
    {
        GlStateManager state = current();

        if (state != null)
        {
            state._deleteTexture(texture);
        }
    }

    public static void _bindTexture(int texture)
    {
        GlStateManager state = current();

        if (state != null)
        {
            state._bindTexture(texture);
        }
    }

    public static void _glBindFramebuffer(int target, int framebuffer)
    {
        GlStateManager state = current();

        if (state != null)
        {
            state._glBindFramebuffer(target, framebuffer);
        }
    }

    public static void _glDeleteFramebuffers(int framebuffer)
    {
        GlStateManager state = current();

        if (state != null)
        {
            state._glDeleteFramebuffers(framebuffer);
        }
    }

    public static void _glBindVertexArray(int array)
    {
        if (isOpenGl())
        {
            GL30C.glBindVertexArray(array);
        }
    }

    public static void _glUseProgram(int program)
    {
        if (isOpenGl())
        {
            GL20C.glUseProgram(program);
        }
    }

    public static void _glUniform1i(int location, int value)
    {
        if (isOpenGl())
        {
            GL20C.glUniform1i(location, value);
        }
    }
}
