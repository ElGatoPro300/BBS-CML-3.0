package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.mixin.client.iris.IrisPipelineManagerAccessor;

import net.minecraft.world.level.block.Block;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.PipelineManager;
import net.irisshaders.iris.pipeline.VanillaRenderingPipeline;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.irisshaders.iris.shaderpack.materialmap.BlockRenderType;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;
import net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings;

import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType;

import java.util.Map;

/**
 * Per-view shader buffers and histories; the primary's pipeline stays owned by Iris.
 */
final class SceneShaderPipeline implements AutoCloseable
{
    private final boolean plain;
    private WorldRenderingPipeline pipeline;
    private WorldRenderingPipeline primary;
    private NamespacedId dimension;
    private SceneShaderState state;

    /** @param plain whether the view is drawn as with no shader pack */
    SceneShaderPipeline(boolean plain)
    {
        this.plain = plain;
    }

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
            this.pipeline = this.plain ? createPlain() : ((IrisPipelineManagerAccessor) manager).bbs$getFactory().apply(currentDimension);
        }

        return this.pipeline;
    }

    /** It changes how the chunks are built when it is made, and they are still the ones of the pack: the settings go back to what they were. */
    private static WorldRenderingPipeline createPlain()
    {
        WorldRenderingSettings settings = WorldRenderingSettings.INSTANCE;
        boolean reload = settings.isReloadRequired();
        boolean shading = settings.shouldDisableDirectionalShading();
        boolean occlusion = settings.shouldUseSeparateAo();
        boolean entities = settings.shouldSeparateEntityDraws();
        boolean lights = settings.shouldVoxelizeLightBlocks();
        float level = settings.getAmbientOcclusionLevel();
        ChunkVertexType format = settings.getVertexFormat();
        Map<Block, BlockRenderType> types = settings.getBlockTypeIds();

        try
        {
            return new VanillaRenderingPipeline();
        }
        finally
        {
            settings.setDisableDirectionalShading(shading);
            settings.setUseSeparateAo(occlusion);
            settings.setSeparateEntityDraws(entities);
            settings.setVoxelizeLightBlocks(lights);
            settings.setAmbientOcclusionLevel(level);
            settings.setVertexFormat(format);
            settings.setBlockTypeIds(types);

            if (!reload)
            {
                settings.clearReloadRequired();
            }
        }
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
            this.pipeline.destroy();
            this.pipeline = null;
        }

        this.primary = null;
        this.dimension = null;
    }
}
