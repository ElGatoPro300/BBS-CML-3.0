package mchorse.bbs_mod.film.world;

import mchorse.bbs_mod.platform.BlockLooks;
import mchorse.bbs_mod.platform.WorldHeights;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Adapter: copies the loaded blocks around the cameras and replays of a film out of the client world. Game thread only. */
public final class ClientWorldSnapshotter
{
    /* Non-empty sections copied at most (8 KiB each, so about 64 MiB). */
    public static final int MAX_SECTIONS = 8192;

    private ClientWorldSnapshotter()
    {}

    public record Capture(BlockSnapshot snapshot, boolean capped)
    {}

    public static Capture capture(ClientLevel world, List<CameraSample> samples, List<ReplayAnchors.Anchor> anchors, WorldExportSettings settings)
    {
        BlockSnapshot snapshot = new BlockSnapshot();
        int maxDistance = settings.maxDistance.get() + (settings.includeLightSources.get() ? settings.lightRadius.get() : 0);
        int padding = settings.padding.get();
        Set<Long> wanted = new HashSet<>();
        int lastX = Integer.MIN_VALUE;
        int lastY = Integer.MIN_VALUE;
        int lastZ = Integer.MIN_VALUE;

        for (CameraSample sample : samples)
        {
            int cx = (int) Math.floor(sample.x()) >> 4;
            int cy = (int) Math.floor(sample.y()) >> 4;
            int cz = (int) Math.floor(sample.z()) >> 4;

            if (cx != lastX || cy != lastY || cz != lastZ)
            {
                request(wanted, sample.x(), sample.y(), sample.z(), maxDistance + 1, world);

                lastX = cx;
                lastY = cy;
                lastZ = cz;
            }
        }

        for (ReplayAnchors.Anchor anchor : anchors)
        {
            request(wanted, anchor.x(), anchor.y(), anchor.z(), padding + 2, world);
        }

        if (settings.includeOccluders.get())
        {
            /* The sky above every column that is captured: what shades the blocks below is up there */
            Map<Long, Integer> highest = new HashMap<>();

            for (long key : wanted)
            {
                highest.merge(PackedBlockSet.pack(PackedBlockSet.unpackX(key), 0, PackedBlockSet.unpackZ(key)), PackedBlockSet.unpackY(key), Math::max);
            }

            for (Map.Entry<Long, Integer> column : highest.entrySet())
            {
                for (int sy = column.getValue() + 1; sy <= WorldHeights.topSection(world); sy++)
                {
                    wanted.add(PackedBlockSet.pack(PackedBlockSet.unpackX(column.getKey()), sy, PackedBlockSet.unpackZ(column.getKey())));
                }
            }
        }

        Map<BlockState, Integer> states = new HashMap<>();
        int copied = 0;
        boolean capped = false;

        for (long key : wanted)
        {
            int sx = PackedBlockSet.unpackX(key);
            int sy = PackedBlockSet.unpackY(key);
            int sz = PackedBlockSet.unpackZ(key);
            ChunkAccess chunk = world.getChunkSource().getChunk(sx, sz, false);

            if (chunk == null)
            {
                continue;
            }

            LevelChunkSection section = chunk.getSection(world.getSectionIndexFromSectionY(sy));

            if (section.hasOnlyAir())
            {
                snapshot.putSection(sx, sy, sz, null);

                continue;
            }

            if (copied >= MAX_SECTIONS)
            {
                capped = true;

                continue;
            }

            snapshot.putSection(sx, sy, sz, copy(world, section, snapshot, states));
            copied += 1;
        }

        return new Capture(snapshot, capped);
    }

    private static void request(Set<Long> wanted, double x, double y, double z, int radius, ClientLevel world)
    {
        int minSection = WorldHeights.bottomSection(world);
        int maxSection = WorldHeights.topSection(world);
        int fromY = Math.max(minSection, ((int) Math.floor(y) - radius) >> 4);
        int toY = Math.min(maxSection, ((int) Math.floor(y) + radius) >> 4);

        for (int sz = ((int) Math.floor(z) - radius) >> 4; sz <= ((int) Math.floor(z) + radius) >> 4; sz++)
        {
            for (int sx = ((int) Math.floor(x) - radius) >> 4; sx <= ((int) Math.floor(x) + radius) >> 4; sx++)
            {
                for (int sy = fromY; sy <= toY; sy++)
                {
                    wanted.add(PackedBlockSet.pack(sx, sy, sz));
                }
            }
        }
    }

    private static short[] copy(ClientLevel world, LevelChunkSection section, BlockSnapshot snapshot, Map<BlockState, Integer> states)
    {
        short[] data = new short[4096];

        for (int y = 0; y < 16; y++)
        {
            for (int z = 0; z < 16; z++)
            {
                for (int x = 0; x < 16; x++)
                {
                    BlockState state = section.getBlockState(x, y, z);

                    if (state.isAir())
                    {
                        continue;
                    }

                    Integer index = states.get(state);

                    if (index == null)
                    {
                        boolean opaque = BlockLooks.isSolid(state, world, BlockPos.ZERO);

                        index = snapshot.addState(BlockStateParser.serialize(state), opaque, state.getLightEmission());
                        states.put(state, index);
                    }

                    data[x + z * 16 + y * 256] = index.shortValue();
                }
            }
        }

        return data;
    }
}
