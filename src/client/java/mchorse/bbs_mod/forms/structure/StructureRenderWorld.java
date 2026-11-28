package mchorse.bbs_mod.forms.structure;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.fluid.FluidState;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockRenderView;
import net.minecraft.world.BlockView;
import net.minecraft.world.LightType;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeKeys;
import net.minecraft.world.biome.ColorResolver;
import net.minecraft.world.chunk.ChunkProvider;
import net.minecraft.world.chunk.light.LightSourceView;
import net.minecraft.world.chunk.light.LightingProvider;

import org.jetbrains.annotations.Nullable;

/**
 * StructureRenderWorld
 *
 * Virtual BlockRenderView used by the block and fluid renderers for ambient occlusion (AO),
 * interior sky-light occlusion, and biome-dependent color resolution.
 */
public class StructureRenderWorld implements BlockRenderView
{
    private final StructureRenderData data;
    private final Biome biome;
    private final boolean skyOcclusion;
    private final LightingProvider lighting;

    public StructureRenderWorld(StructureRenderData data, String biomeId)
    {
        this(data, biomeId, false);
    }

    public StructureRenderWorld(StructureRenderData data, String biomeId, boolean skyOcclusion)
    {
        this.data = data;
        this.biome = resolveBiome(biomeId);
        this.skyOcclusion = skyOcclusion;

        this.lighting = new LightingProvider(new ChunkProvider()
        {
            @Nullable
            @Override
            public LightSourceView getChunk(int chunkX, int chunkZ)
            {
                return null;
            }

            @Override
            public BlockView getWorld()
            {
                return StructureRenderWorld.this;
            }
        }, false, false);
    }

    public boolean hasSkyOcclusion()
    {
        return this.skyOcclusion;
    }

    public static Biome resolveBiome(String id)
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc.world == null)
        {
            return null;
        }

        Registry<Biome> registry = mc.world.getRegistryManager().getOrThrow(RegistryKeys.BIOME);
        Identifier identifier = Identifier.tryParse(id == null ? "" : id);
        Biome biome = identifier == null ? null : registry.get(identifier);

        if (biome == null)
        {
            biome = registry.get(BiomeKeys.PLAINS);
        }

        if (biome == null)
        {
            for (Biome b : registry)
            {
                return b;
            }
        }

        return biome;
    }

    @Override
    public float getBrightness(Direction direction, boolean shaded)
    {
        return StructureLighting.getBrightness(direction, shaded);
    }

    @Override
    public LightingProvider getLightingProvider()
    {
        return this.lighting;
    }

    @Override
    public int getColor(BlockPos pos, ColorResolver colorResolver)
    {
        if (this.biome == null)
        {
            return -1;
        }

        return colorResolver.getColor(this.biome, pos.getX(), pos.getZ());
    }

    @Override
    public int getLightLevel(LightType type, BlockPos pos)
    {
        return this.data.getLighting(this.skyOcclusion).getLightLevel(type, pos);
    }

    @Nullable
    @Override
    public BlockEntity getBlockEntity(BlockPos pos)
    {
        return null;
    }

    @Override
    public BlockState getBlockState(BlockPos pos)
    {
        return this.data.getBlockState(pos);
    }

    @Override
    public FluidState getFluidState(BlockPos pos)
    {
        return this.getBlockState(pos).getFluidState();
    }

    @Override
    public int getHeight()
    {
        return Math.max(this.data.size.getY(), 16);
    }

    @Override
    public int getBottomY()
    {
        return 0;
    }
}
