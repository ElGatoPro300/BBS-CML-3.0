package mchorse.bbs_mod.ui.windows;

import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.graphics.RenderPassState;

/**
 * Restores Minecraft's cached rendering state as well as framebuffer/viewport state.
 */
final class WindowRenderState implements AutoCloseable
{
    private final RenderPassState pass = new RenderPassState();
    private final RenderBackend.ProjectionState projection = new RenderBackend.ProjectionState();
    private final RenderBackend.ColorState color = new RenderBackend.ColorState();

    WindowRenderState()
    {
        RenderBackend.pushModelView();
    }

    @Override
    public void close()
    {
        RenderBackend.popModelView();
        this.projection.close();
        this.color.close();
        this.pass.close();
    }
}
