package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.platform.GameRegistries;
import mchorse.bbs_mod.platform.Ids;
import mchorse.bbs_mod.platform.PlatformHeights;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;

import org.jetbrains.annotations.Nullable;

/**
 * StructureRenderWorld
 *
 * Virtual BlockRenderView used by the block and fluid renderers for ambient occlusion (AO),
 * interior sky-light occlusion, and biome-dependent color resolution.
 */
public class StructureRenderWorld implements BlockAndTintGetter, PlatformHeights
{
    private final StructureRenderData data;
    private final Biome biome;
    private final boolean skyOcclusion;
    private final LevelLightEngine lighting;

    public StructureRenderWorld(StructureRenderData data, String biomeId)
    {
        this(data, biomeId, false);
    }

    public StructureRenderWorld(StructureRenderData data, String biomeId, boolean skyOcclusion)
    {
        this.data = data;
        this.biome = resolveBiome(biomeId);
        this.skyOcclusion = skyOcclusion;

        this.lighting = new LevelLightEngine(new LightChunkGetter()
        {
            @Nullable
            @Override
            public LightChunk getChunkForLighting(int chunkX, int chunkZ)
            {
                return null;
            }

            @Override
            public BlockGetter getLevel()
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
        Minecraft mc = Minecraft.getInstance();

        if (mc.level == null)
        {
            return null;
        }

        Registry<Biome> registry = GameRegistries.ofWorld(mc.level.registryAccess(), Registries.BIOME);
        Identifier identifier = Identifier.tryParse(id == null ? "" : id);
        Biome biome = identifier == null ? null : GameRegistries.value(registry, identifier);

        if (biome == null)
        {
            biome = GameRegistries.value(registry, Ids.of(Biomes.PLAINS));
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
    public float getShade(Direction direction, boolean shaded)
    {
        return StructureLighting.getBrightness(direction, shaded);
    }

    @Override
    public LevelLightEngine getLightEngine()
    {
        return this.lighting;
    }

    @Override
    public int getBlockTint(BlockPos pos, ColorResolver colorResolver)
    {
        if (this.biome == null)
        {
            return -1;
        }

        return colorResolver.getColor(this.biome, pos.getX(), pos.getZ());
    }

    @Override
    public int getBrightness(LightLayer type, BlockPos pos)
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
    public int bottom()
    {
        return 0;
    }
}
