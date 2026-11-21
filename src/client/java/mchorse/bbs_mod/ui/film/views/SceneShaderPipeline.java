package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.mixin.client.iris.IrisPipelineManagerAccessor;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.compat.sodium.impl.shader_overrides.IrisChunkProgramOverrides;
import net.irisshaders.iris.pipeline.PipelineManager;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;

/**
 * Per-view shader buffers and histories; the primary's pipeline stays owned by Iris.
 */
final class SceneShaderPipeline implements AutoCloseable
{
    final IrisChunkProgramOverrides terrainPrograms = new IrisChunkProgramOverrides();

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
        }

        return this.pipeline;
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
            this.terrainPrograms.deleteShaders();
            this.pipeline.destroy();
            this.pipeline = null;
        }

        this.primary = null;
        this.dimension = null;
    }
}
