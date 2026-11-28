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
 * Computes and simulates block light and optional interior sky light propagation
 * (BFS flood-fill) across structure blocks without depending on the world's real light grid.
 */
public class StructureLighting
{
    public static final int MAX_LEVEL = 15;

    private static final Direction[] DIRECTIONS = Direction.values();

    private final Long2ByteMap blockLight;
    private final Long2ByteMap skyLight;
    private final boolean skyOcclusion;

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

    private StructureLighting(Long2ByteMap blockLight, Long2ByteMap skyLight, boolean skyOcclusion)
    {
        this.blockLight = blockLight;
        this.skyLight = skyLight;
        this.skyOcclusion = skyOcclusion;
    }

    public boolean hasSkyOcclusion()
    {
        return this.skyOcclusion;
    }

    public int getLightLevel(LightLayer type, BlockPos pos)
    {
        if (type == LightLayer.SKY)
        {
            if (!this.skyOcclusion || this.skyLight == null)
            {
                return MAX_LEVEL;
            }

            return this.skyLight.get(pos.asLong());
        }

        return this.blockLight.get(pos.asLong());
    }

    public static StructureLighting compute(StructureRenderData data)
    {
        return compute(data, false);
    }

    public static StructureLighting compute(StructureRenderData data, boolean skyOcclusion)
    {
        Long2ByteMap blockLevels = computeBlockLight(data);
        Long2ByteMap skyLevels = skyOcclusion ? computeSkyLight(data) : null;

        return new StructureLighting(blockLevels, skyLevels, skyOcclusion);
    }

    private static Long2ByteMap computeBlockLight(StructureRenderData data)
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
            propagate(data, levels, pending, false);
        }

        return levels;
    }

    private static Long2ByteMap computeSkyLight(StructureRenderData data)
    {
        int sx = Math.max(1, data.size.getX());
        int sy = Math.max(1, data.size.getY());
        int sz = Math.max(1, data.size.getZ());

        Long2ByteMap levels = new Long2ByteOpenHashMap();
        LongList[] pending = new LongList[MAX_LEVEL + 1];
        BlockGetter view = new LightView(data);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        /* Seed full sky light from the top boundary and exterior sides around the structure. */
        for (int x = -1; x <= sx; x++)
        {
            for (int z = -1; z <= sz; z++)
            {
                boolean borderXZ = x < 0 || x >= sx || z < 0 || z >= sz;

                if (borderXZ)
                {
                    for (int y = -1; y <= sy; y++)
                    {
                        long packed = BlockPos.asLong(x, y, z);

                        levels.put(packed, (byte) MAX_LEVEL);
                        queue(pending, MAX_LEVEL).add(packed);
                    }
                }
                else
                {
                    long topPacked = BlockPos.asLong(x, sy, z);

                    levels.put(topPacked, (byte) MAX_LEVEL);
                    queue(pending, MAX_LEVEL).add(topPacked);

                    /* Straight downward skylight column through transparent cells. */
                    for (int y = sy - 1; y >= 0; y--)
                    {
                        cursor.set(x, y, z);
                        BlockState state = data.getBlockState(cursor);

                        if (state.getLightDampening() > 0)
                        {
                            break;
                        }

                        long packed = cursor.asLong();

                        levels.put(packed, (byte) MAX_LEVEL);
                        queue(pending, MAX_LEVEL).add(packed);
                    }
                }
            }
        }

        propagate(data, levels, pending, true);

        return levels;
    }

    private static void propagate(StructureRenderData data, Long2ByteMap levels, LongList[] pending, boolean bounded)
    {
        BlockGetter view = new LightView(data);
        BlockPos.MutableBlockPos source = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos target = new BlockPos.MutableBlockPos();
        int minX = -1;
        int minY = -1;
        int minZ = -1;
        int maxX = data.size.getX();
        int maxY = data.size.getY();
        int maxZ = data.size.getZ();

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

                    if (bounded && (target.getX() < minX || target.getX() > maxX
                        || target.getY() < minY || target.getY() > maxY
                        || target.getZ() < minZ || target.getZ() > maxZ))
                    {
                        continue;
                    }

                    long targetPacked = target.asLong();

                    if (levels.get(targetPacked) >= level - 1)
                    {
                        continue;
                    }

                    BlockState targetState = data.getBlockState(target);

                    int opacity = LightEngine.getLightDampeningInto(
                        sourceState, targetState, direction, targetState.getLightDampening());
                    int drop = (bounded && direction == Direction.DOWN && level == MAX_LEVEL && opacity == 0) ? 0 : Math.max(1, opacity);
                    int next = level - drop;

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
