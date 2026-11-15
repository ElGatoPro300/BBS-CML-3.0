package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.window.EngineApi;

/**
 * View matrices and fog are additional to the shared GL pass scope.
 */
final class SceneViewState implements AutoCloseable
{
    private final RenderPassState graphics = new RenderPassState();
    private final EngineApi.ProjectionState projection = new EngineApi.ProjectionState();
    private final EngineApi.CameraState camera = new EngineApi.CameraState();
    private final EngineApi.FogState fog = new EngineApi.FogState();
    private final EngineApi.ColorState color = new EngineApi.ColorState();
    private final EngineApi.ProgramState program = new EngineApi.ProgramState();

    SceneViewState()
    {
        EngineApi.pushModelView();
    }

    @Override
    public void close()
    {
        EngineApi.popModelView();
        EngineApi.applyModelView();
        this.projection.close();
        this.fog.close();
        this.color.close();
        this.camera.close();
        this.graphics.close();
        this.program.close();
    }
}
