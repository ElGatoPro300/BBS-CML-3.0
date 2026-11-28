package mchorse.bbs_mod.forms.renderers.block;

import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.forms.structure.StructureLighting;
import mchorse.bbs_mod.forms.structure.StructureRenderWorld;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * Virtual single-block {@link BlockAndTintGetter} supplying biome tinting, face brightness,
 * and unpacked block/sky light levels for {@link mchorse.bbs_mod.forms.forms.BlockForm}.
 */
public class SingleBlockRenderView implements BlockAndTintGetter
{
    private final LevelLightEngine lighting;

    private BlockState state = Blocks.AIR.defaultBlockState();
    private String biomeId;
    private Biome biome;
    private int blockLight = 15;
    private int skyLight = 15;

    public SingleBlockRenderView()
    {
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
                return SingleBlockRenderView.this;
            }
        }, false, false);
    }

    public void configure(BlockState state, String biomeId, int light)
    {
        this.state = state == null ? Blocks.AIR.defaultBlockState() : state;
        this.blockLight = LightTexture.block(light);
        this.skyLight = LightTexture.sky(light);

        if (this.biome == null || !Objects.equals(this.biomeId, biomeId))
        {
            this.biomeId = biomeId;
            this.biome = StructureRenderWorld.resolveBiome(biomeId);
        }
    }

    @Override
    public CardinalLighting cardinalLighting()
    {
        return CardinalLighting.DEFAULT;
    }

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
        return type == LightLayer.SKY ? this.skyLight : this.blockLight;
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
        return BlockPos.ZERO.equals(pos) ? this.state : Blocks.AIR.defaultBlockState();
    }

    @Override
    public FluidState getFluidState(BlockPos pos)
    {
        return BlockPos.ZERO.equals(pos) ? this.state.getFluidState() : Fluids.EMPTY.defaultFluidState();
    }

    @Override
    public int getHeight()
    {
        return 16;
    }

    @Override
    public int getMinY()
    {
        return 0;
    }
}
