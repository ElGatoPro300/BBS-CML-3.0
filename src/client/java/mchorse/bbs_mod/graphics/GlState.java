package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.mixin.client.GpuDeviceAccessor;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.backend.opengl.GlDevice;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL11C;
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
    }

    public static void _disableDepthTest()
    {
        GlStateManager state = current();

        if (state != null)
        {
            state._disableDepthTest();
        }
    }

    public static void _depthFunc(int func)
    {
        GlStateManager state = current();

        if (state != null)
        {
            state._depthFunc(func);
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
    }

    public static void _blendFuncSeparate(int srcRgb, int dstRgb, int srcAlpha, int dstAlpha)
    {
        GlStateManager state = current();

        if (state != null)
        {
            state._blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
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
    }

    public static void _disablePolygonOffset()
    {
        GlStateManager state = current();

        if (state != null)
        {
            state._disablePolygonOffset();
        }
    }

    public static void _polygonOffset(float factor, float units)
    {
        GlStateManager state = current();

        if (state != null)
        {
            state._polygonOffset(factor, units);
        }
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
