package mchorse.bbs_mod.platform;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.level.Level;

public final class WorldTimes
{
    private WorldTimes()
    {}

    /** The ticks of the days of the world: each one has 24000. */
    public static long ofDay(Level world)
    {
        return world.getOverworldClockTime();
    }

    public static void setOfDay(ServerLevel world, long time)
    {
        world.clockManager().setTotalTicks(world.registryAccess().lookupOrThrow(Registries.WORLD_CLOCK).getOrThrow(WorldClocks.OVERWORLD), time);
    }
}
