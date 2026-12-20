package mchorse.bbs_mod.graphics;

import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.CompareOp;

import org.lwjgl.opengl.GL11;

/**
 * The state {@link GlState} keeps on the backends that are not OpenGL: the overrides that {@link RenderPearlDraw} applies to
 * the pipeline of every draw. A pass that changes that state takes a snapshot first and gives it back after, as OpenGL gives
 * back what was enabled: putting back a fixed value instead leaves an override that every later draw inherits.
 */
public record GlOverrides(Boolean depthTest, CompareOp depthFunc, Boolean blend, BlendFunction blendFunction, Boolean polygonOffset,
    float offsetFactor, float offsetUnits, boolean cull, int cullFace, boolean forceDoubleSided)
{
    public static GlOverrides capture()
    {
        return new GlOverrides(
            GlState.getDepthTestOverride(),
            GlState.getDepthFuncOverride(),
            GlState.getBlendEnabledOverride(),
            GlState.getBlendFunctionOverride(),
            GlState.getPolygonOffsetEnabled(),
            GlState.getPolygonOffsetFactor(),
            GlState.getPolygonOffsetUnits(),
            GlState.isCullEnabled(),
            GlState.getCullFace(),
            GlState.isForceDoubleSided()
        );
    }

    /**
     * Clears every override at the start of a frame, so what a pass leaves by mistake lasts one frame at most. OpenGL keeps its
     * state in the driver, so there it does nothing.
     */
    public static void reset()
    {
        new GlOverrides(null, null, null, null, null, 0F, 0F, true, GL11.GL_BACK, false).restore();
    }

    /** Gives the snapshot back; on OpenGL it does nothing, the passes there give back what they read from the driver. */
    public void restore()
    {
        if (GlState.isOpenGl())
        {
            return;
        }

        GlState.setDepthTestOverride(this.depthTest);
        GlState.setDepthFuncOverride(this.depthFunc);
        GlState.setBlendEnabledOverride(this.blend);
        GlState.setBlendFunctionOverride(this.blendFunction);
        GlState.setPolygonOffsetEnabled(this.polygonOffset);
        GlState.setPolygonOffsetValues(this.offsetFactor, this.offsetUnits);
        GlState.setForceDoubleSided(this.forceDoubleSided);
        GlState._cullFace(this.cullFace);

        if (this.cull)
        {
            GlState._enableCull();
        }
        else
        {
            GlState._disableCull();
        }
    }
}
