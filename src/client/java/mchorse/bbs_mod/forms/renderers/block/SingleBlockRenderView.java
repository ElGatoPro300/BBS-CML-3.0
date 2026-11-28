package mchorse.bbs_mod.forms.renderers.block;

import mchorse.bbs_mod.forms.structure.StructureLighting;
import mchorse.bbs_mod.forms.structure.StructureRenderWorld;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.fluid.FluidState;
import net.minecraft.fluid.Fluids;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockRenderView;
import net.minecraft.world.BlockView;
import net.minecraft.world.LightType;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.ColorResolver;
import net.minecraft.world.chunk.ChunkProvider;
import net.minecraft.world.chunk.light.LightSourceView;
import net.minecraft.world.chunk.light.LightingProvider;

import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * Virtual single-block {@link BlockRenderView} supplying biome tinting, face brightness,
 * and unpacked block/sky light levels for {@link mchorse.bbs_mod.forms.forms.BlockForm}.
 */
public class SingleBlockRenderView implements BlockRenderView
{
    private final LightingProvider lighting;

    private BlockState state = Blocks.AIR.getDefaultState();
    private String biomeId;
    private Biome biome;
    private int blockLight = 15;
    private int skyLight = 15;

    public SingleBlockRenderView()
    {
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
                return SingleBlockRenderView.this;
            }
        }, false, false);
    }

    public void configure(BlockState state, String biomeId, int light)
    {
        this.state = state == null ? Blocks.AIR.getDefaultState() : state;
        this.blockLight = LightmapTextureManager.getBlockLightCoordinates(light);
        this.skyLight = LightmapTextureManager.getSkyLightCoordinates(light);

        if (this.biome == null || !Objects.equals(this.biomeId, biomeId))
        {
            this.biomeId = biomeId;
            this.biome = StructureRenderWorld.resolveBiome(biomeId);
        }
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
        return type == LightType.SKY ? this.skyLight : this.blockLight;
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
        return BlockPos.ORIGIN.equals(pos) ? this.state : Blocks.AIR.getDefaultState();
    }

    @Override
    public FluidState getFluidState(BlockPos pos)
    {
        return BlockPos.ORIGIN.equals(pos) ? this.state.getFluidState() : Fluids.EMPTY.getDefaultState();
    }

    @Override
    public int getHeight()
    {
        return 16;
    }

    @Override
    public int getBottomY()
    {
        return 0;
    }
}
