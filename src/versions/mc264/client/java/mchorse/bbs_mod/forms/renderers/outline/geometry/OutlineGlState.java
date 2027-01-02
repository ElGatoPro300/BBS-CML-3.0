package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.graphics.GlOverrides;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;

/** The state that the shell passes change, to put back when they are done. */
record OutlineGlState(GlOverrides overrides, Boolean depthWrite, int mask)
{
    /** Where the silhouette of the body goes. */
    private static final int MASK = 3;

    static OutlineGlState capture()
    {
        return new OutlineGlState(GlOverrides.capture(), GlState.getDepthWriteOverride(), ShaderDrawScope.getShaderTexture(MASK));
    }

    void restore()
    {
        this.overrides.restore();
        ShaderDrawScope.setShaderTexture(MASK, this.mask);

        if (this.depthWrite == null)
        {
            GlState.depthMask(true);
        }
        else
        {
            GlState.writeDepth(this.depthWrite);
        }
    }
}
