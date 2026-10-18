package mchorse.bbs_mod.forms.structure;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.level.material.FluidState;

import org.jetbrains.annotations.Nullable;

import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;

import java.util.Map;

/**
 * StructureLighting
 *
 * Computes and simulates block light propagation (BFS flood-fill) across structure blocks
 * so light emitters (torches, lanterns, glowstone) properly illuminate the structure interior
 * without depending on the world's real light grid.
 */
public class StructureLighting
{
    public static final int MAX_LEVEL = 15;

    private static final Direction[] DIRECTIONS = Direction.values();

    private final Long2ByteMap blockLight;

    public static float getBrightness(Direction direction, boolean shaded)
    {
        if (!shaded)
        {
            return 1F;
        }

        switch (direction)
        {
            case DOWN:
                return 0.5F;
            case UP:
                return 1F;
            case NORTH:
            case SOUTH:
                return 0.8F;
            default:
                return 0.6F;
        }
    }

    private StructureLighting(Long2ByteMap blockLight)
    {
        this.blockLight = blockLight;
    }

    public int getLightLevel(LightLayer type, BlockPos pos)
    {
        return type == LightLayer.SKY ? MAX_LEVEL : this.blockLight.get(pos.asLong());
    }

    public static StructureLighting compute(StructureRenderData data)
    {
        Long2ByteMap levels = new Long2ByteOpenHashMap();
        LongList[] pending = new LongList[MAX_LEVEL + 1];

        for (Map.Entry<BlockPos, BlockState> entry : data.getBlocks().entrySet())
        {
            int luminance = entry.getValue().getLightEmission();

            if (luminance <= 0)
            {
                continue;
            }

            long packed = entry.getKey().asLong();

            levels.put(packed, (byte) luminance);
            queue(pending, luminance).add(packed);
        }

        if (!levels.isEmpty())
        {
            propagate(data, levels, pending);
        }

        return new StructureLighting(levels);
    }

    private static void propagate(StructureRenderData data, Long2ByteMap levels, LongList[] pending)
    {
        BlockGetter view = new LightView(data);
        BlockPos.MutableBlockPos source = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos target = new BlockPos.MutableBlockPos();

        for (int level = MAX_LEVEL; level > 1; level--)
        {
            LongList queue = pending[level];

            if (queue == null)
            {
                continue;
            }

            for (int i = 0; i < queue.size(); i++)
            {
                long packed = queue.getLong(i);

                if (levels.get(packed) != level)
                {
                    continue;
                }

                source.set(packed);
                BlockState sourceState = data.getBlockState(source);

                for (Direction direction : DIRECTIONS)
                {
                    target.setWithOffset(source, direction);

                    long targetPacked = target.asLong();

                    if (levels.get(targetPacked) >= level - 1)
                    {
                        continue;
                    }

                    BlockState targetState = data.getBlockState(target);

                    int opacity = LightEngine.getLightDampeningInto(
                        sourceState, targetState, direction, targetState.getLightDampening());
                    int next = level - Math.max(1, opacity);

                    if (next > levels.get(targetPacked))
                    {
                        levels.put(targetPacked, (byte) next);

                        if (next > 1)
                        {
                            queue(pending, next).add(targetPacked);
                        }
                    }
                }
            }
        }
    }

    private static LongList queue(LongList[] pending, int level)
    {
        LongList list = pending[level];

        if (list == null)
        {
            list = new LongArrayList();
            pending[level] = list;
        }

        return list;
    }

    private record LightView(StructureRenderData data) implements BlockGetter
    {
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
            return this.data.getBlockState(pos).getFluidState();
        }

        @Override
        public int getHeight()
        {
            return this.data.size.getY() + MAX_LEVEL * 2;
        }

        @Override
        public int getMinY()
        {
            return -MAX_LEVEL;
        }
    }
}
