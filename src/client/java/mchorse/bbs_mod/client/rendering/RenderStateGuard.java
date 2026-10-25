package mchorse.bbs_mod.client.rendering;

import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;

/** Restores the caller's GPU bindings and scoped draw modulation after a form pass. */
public final class RenderStateGuard implements AutoCloseable
{
    private final RenderPassState state = new RenderPassState();
    private final float[] color = ShaderDrawScope.getColorArray();

    @Override
    public void close()
    {
        this.state.close();
        ShaderDrawScope.setColor(this.color[0], this.color[1], this.color[2], this.color[3]);
    }
}
