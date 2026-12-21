package mchorse.bbs_mod.graphics;

import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.CompareOp;

/**
 * A snapshot of the overrides of {@link GlState} that {@link RenderPearlDraw} applies to the pipeline of every draw. A pass that changes
 * that state takes one first and gives it back after: putting back a fixed value instead leaves an override that every later draw inherits.
 */
public record GlOverrides(Boolean depthTest, CompareOp depthFunc, Boolean blend, BlendFunction blendFunction, Boolean polygonOffset,
    float offsetFactor, float offsetUnits, boolean cull, boolean frontFaceCull, boolean forceDoubleSided)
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
            GlState.isFrontFaceCulled(),
            GlState.isForceDoubleSided()
        );
    }

    /**
     * Clears every override at the start of a frame, so what a pass leaves by mistake lasts one frame at most.
     */
    public static void reset()
    {
        new GlOverrides(null, null, null, null, null, 0F, 0F, true, false, false).restore();
    }

    /** Gives the snapshot back. */
    public void restore()
    {
        GlState.setDepthTestOverride(this.depthTest);
        GlState.setDepthFuncOverride(this.depthFunc);
        GlState.setBlendEnabledOverride(this.blend);
        GlState.setBlendFunctionOverride(this.blendFunction);
        GlState.setPolygonOffsetEnabled(this.polygonOffset);
        GlState.setPolygonOffsetValues(this.offsetFactor, this.offsetUnits);
        GlState.setForceDoubleSided(this.forceDoubleSided);
        GlState.setFrontFaceCulled(this.frontFaceCull);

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
