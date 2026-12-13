package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.film.replays.Replay;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.SnowBlock;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.BlockPos;

/**
 * The trail of snow a snow golem leaves: every snow layer that shows up (or grows) around its
 * feet is written as a {@code setblock} command clip at that tick, so the film puts the snow
 * back where the golem walked.
 */
final class SnowTrailCapture
{
    /** How many blocks around the feet are looked at. */
    private static final int RADIUS = 1;

    private SnowTrailCapture()
    {}

    static void record(Replay replay, CaptureSession session, LivingEntity entity, int tick, ClientWorld world)
    {
        BlockPos footing = entity.getBlockPos();

        for (int dx = -RADIUS; dx <= RADIUS; dx++)
        {
            for (int dz = -RADIUS; dz <= RADIUS; dz++)
            {
                BlockPos around = footing.add(dx, 0, dz);

                check(replay, session, tick, world, around);
                check(replay, session, tick, world, around.down());
            }
        }
    }

    private static void check(Replay replay, CaptureSession session, int tick, ClientWorld world, BlockPos pos)
    {
        BlockState state = world.getBlockState(pos);

        if (!state.isOf(Blocks.SNOW))
        {
            return;
        }

        int layers = state.get(SnowBlock.LAYERS);
        Integer known = session.snowLayers.get(pos.asLong());

        /* A layer that is already written, or lower than the one that is, is not news */
        if (layers <= 0 || (known != null && known >= layers))
        {
            return;
        }

        session.snowLayers.put(pos.asLong(), layers);
        WorldEffectCommands.addSetblock(replay, tick, pos, state);
    }
}
