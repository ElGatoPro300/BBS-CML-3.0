package mchorse.bbs_mod.graphics;

import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.CompareOp;

/**
 * The draw state the passes of the mod ask for. RenderPearl pipelines are immutable, so nothing here reaches the device by itself:
 * these are overrides that {@link RenderPearlDraw} resolves into a variant of the pipeline of every draw.
 */
public final class GlState
{
    private static final ThreadLocal<Boolean> CULL_ENABLED = ThreadLocal.withInitial(() -> Boolean.TRUE);
    private static final ThreadLocal<Boolean> CULL_FRONT_FACES = ThreadLocal.withInitial(() -> Boolean.FALSE);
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

    private GlState()
    {}

    public static void _depthFunc(CompareOp op)
    {
        DEPTH_FUNC_OVERRIDE.set(op);
    }

    public static void _enableBlend()
    {
        BLEND_ENABLED_OVERRIDE.set(Boolean.TRUE);
    }

    public static void _disableBlend()
    {
        BLEND_ENABLED_OVERRIDE.set(Boolean.FALSE);
    }

    public static void _blendFuncSeparate(BlendFactor sourceColor, BlendFactor destinationColor, BlendFactor sourceAlpha, BlendFactor destinationAlpha)
    {
        BLEND_FUNCTION_OVERRIDE.set(new BlendFunction(sourceColor, destinationColor, sourceAlpha, destinationAlpha));
    }

    /** Whether the culling drops the faces that point toward the camera instead of the ones that point away (see {@link FrontFaceWinding}). */
    public static boolean isFrontFaceCulled()
    {
        return CULL_FRONT_FACES.get();
    }

    public static void setFrontFaceCulled(boolean front)
    {
        CULL_FRONT_FACES.set(front);
    }

    public static void _enableDepthTest()
    {
        DEPTH_TEST_OVERRIDE.set(Boolean.TRUE);
    }

    public static void _disableDepthTest()
    {
        DEPTH_TEST_OVERRIDE.set(Boolean.FALSE);
    }

    public static boolean isCullEnabled()
    {
        return CULL_ENABLED.get();
    }

    /**
     * Whether the blend in place drops the source color (its source factor is 0), as the darkening of a negative glow sets it
     * (no override means the blend of the pipeline, never that one).
     */
    public static boolean queryBlendSourceZero()
    {
        BlendFunction blend = BLEND_FUNCTION_OVERRIDE.get();

        return blend != null && blend.color().sourceFactor() == BlendFactor.ZERO;
    }

    public static Boolean getDepthWriteOverride()
    {
        return DEPTH_WRITE_OVERRIDE.get();
    }

    public static Boolean getColorWriteOverride()
    {
        return COLOR_WRITE_OVERRIDE.get();
    }

    /** Scopes immutable pipeline depth/color write overrides in place of the current ones (null leaves what the pipeline declares). */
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
    }

    public static void _disableCull()
    {
        CULL_ENABLED.set(Boolean.FALSE);
    }

    public static void _enablePolygonOffset()
    {
        POLYGON_OFFSET_ENABLED.set(Boolean.TRUE);
    }

    public static void _disablePolygonOffset()
    {
        POLYGON_OFFSET_ENABLED.set(Boolean.FALSE);
    }

    public static void _polygonOffset(float factor, float units)
    {
        float[] values = POLYGON_OFFSET.get();

        values[0] = factor;
        values[1] = units;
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
    }

    public static void _disableScissorTest()
    {
        SCISSOR_ENABLED.set(Boolean.FALSE);
    }

    public static void _scissorBox(int x, int y, int width, int height)
    {
        int[] box = SCISSOR_BOX.get();

        box[0] = x;
        box[1] = y;
        box[2] = width;
        box[3] = height;
    }

    public static void _viewport(int x, int y, int width, int height)
    {
        int[] vp = VIEWPORT.get();

        vp[0] = x;
        vp[1] = y;
        vp[2] = width;
        vp[3] = height;
        VIEWPORT_SET.set(Boolean.TRUE);
    }
}
