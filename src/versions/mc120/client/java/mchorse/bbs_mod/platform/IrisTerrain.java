package mchorse.bbs_mod.platform;

import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.level.block.Block;

import net.irisshaders.iris.compat.sodium.impl.shader_overrides.IrisChunkProgramOverrides;
import net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings;

import java.util.Map;

/** The chunks of the world as a shader pack wants them written, and the programs they are drawn with. */
public final class IrisTerrain
{
    private final IrisChunkProgramOverrides programs = new IrisChunkProgramOverrides();

    private IrisTerrain()
    {}

    /** The programs of one view, or {@code null} when its pipeline has them. */
    public Object getPrograms()
    {
        return this.programs;
    }

    public void delete()
    {
        this.programs.deleteShaders();
    }

    public static IrisTerrain create()
    {
        return new IrisTerrain();
    }

    /** How the chunks are written, which making a pipeline changes. */
    public record Settings(boolean extended, Map<Block, RenderType> types)
    {
        public static Settings of(WorldRenderingSettings settings)
        {
            return new Settings(settings.shouldUseExtendedVertexFormat(), settings.getBlockTypeIds());
        }

        public void restore(WorldRenderingSettings settings)
        {
            settings.setUseExtendedVertexFormat(this.extended);
            settings.setBlockTypeIds(this.types);
        }
    }
}
