package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.graphics.window.EngineApi;
import mchorse.bbs_mod.mixin.client.iris.IrisPipelineManagerAccessor;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.PipelineManager;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;

/**
 * Per-view shader buffers and histories; the primary's pipeline stays owned by Iris.
 */
final class SceneShaderPipeline implements AutoCloseable
{
    private EngineApi.TerrainPrograms terrain;
    private WorldRenderingPipeline pipeline;
    private WorldRenderingPipeline primary;
    private NamespacedId dimension;
    private SceneShaderState state;

    WorldRenderingPipeline prepare()
    {
        this.state = new SceneShaderState();

        try
        {
            return this.getOrCreate();
        }
        catch (RuntimeException failure)
        {
            this.state.close();
            this.state = null;
            throw failure;
        }
    }

    private WorldRenderingPipeline getOrCreate()
    {
        PipelineManager manager = Iris.getPipelineManager();
        WorldRenderingPipeline current = manager.getPipelineNullable();
        NamespacedId currentDimension = Iris.getCurrentDimension();

        if (this.pipeline != null && (this.primary != current || !currentDimension.equals(this.dimension)))
        {
            this.close();
        }

        if (this.pipeline == null)
        {
            this.primary = current;
            this.dimension = currentDimension;
            this.pipeline = ((IrisPipelineManagerAccessor) manager).bbs$getFactory().apply(currentDimension);
            this.terrain = new EngineApi.TerrainPrograms();
        }

        return this.pipeline;
    }

    Object terrainPrograms()
    {
        return this.terrain == null ? null : this.terrain.nativePrograms();
    }

    void restore()
    {
        ((IrisPipelineManagerAccessor) Iris.getPipelineManager()).bbs$setPipeline(this.primary);

        if (this.state != null)
        {
            this.state.close();
            this.state = null;
        }
    }

    @Override
    public void close()
    {
        if (this.pipeline != null)
        {
            this.terrain.close();
            this.terrain = null;
            this.pipeline.destroy();
            this.pipeline = null;
        }

        this.primary = null;
        this.dimension = null;
    }
}
