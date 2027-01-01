package mchorse.bbs_mod.platform;

import net.minecraft.world.level.block.Block;

import net.irisshaders.iris.shaderpack.materialmap.BlockRenderType;
import net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings;

import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType;

import java.util.Map;

/** The chunks of the world as a shader pack wants them written, and the programs they are drawn with. */
public final class IrisTerrain
{
    private IrisTerrain()
    {}

    /** The programs of one view, or {@code null} when its pipeline has them. */
    public Object getPrograms()
    {
        return null;
    }

    public void delete()
    {}

    public static IrisTerrain create()
    {
        return new IrisTerrain();
    }

    /** How the chunks are written, which making a pipeline changes. */
    public record Settings(ChunkVertexType format, Map<Block, BlockRenderType> types)
    {
        public static Settings of(WorldRenderingSettings settings)
        {
            return new Settings(settings.getVertexFormat(), settings.getBlockTypeIds());
        }

        public void restore(WorldRenderingSettings settings)
        {
            settings.setVertexFormat(this.format);
            settings.setBlockTypeIds(this.types);
        }
    }
}
