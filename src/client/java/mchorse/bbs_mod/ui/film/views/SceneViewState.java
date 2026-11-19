package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.window.SceneRenderBackend;

/**
 * View matrices and fog are additional to the shared GL pass scope.
 */
final class SceneViewState implements AutoCloseable
{
    private final RenderPassState graphics = new RenderPassState();
    private final RenderBackend.ProjectionState projection = new RenderBackend.ProjectionState();
    private final SceneRenderBackend.CameraState camera = new SceneRenderBackend.CameraState();
    private final RenderBackend.FogState fog = new RenderBackend.FogState();
    private final RenderBackend.ColorState color = new RenderBackend.ColorState();
    private final RenderBackend.ProgramState program = new RenderBackend.ProgramState();

    SceneViewState()
    {
        RenderBackend.pushModelView();
    }

    @Override
    public void close()
    {
        RenderBackend.popModelView();
        RenderBackend.applyModelView();
        this.projection.close();
        this.fog.close();
        this.color.close();
        this.camera.close();
        this.graphics.close();
        this.program.close();
    }
}
