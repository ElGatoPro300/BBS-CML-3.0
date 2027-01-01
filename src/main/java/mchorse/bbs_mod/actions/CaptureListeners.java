package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.film.capture.CaptureConditions;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The players whose client has a capture running, in the world or from the film editor. They are told what happens to the mobs around
 * that a client cannot know: the hits, the conversions and, for the ones that asked, the births.
 */
final class CaptureListeners
{
    /** The players, with whether they want the births. */
    private final Map<UUID, Boolean> players = new HashMap<>();
    /** Above 0 while entities are spawned that are not births: the successor of a conversion, what a film puts back. */
    private int paused;

    void start(ServerPlayer player, boolean births)
    {
        this.players.put(player.getUUID(), births);
    }

    void stop(UUID player)
    {
        this.players.remove(player);
    }

    void clear()
    {
        this.players.clear();
        this.paused = 0;
    }

    boolean isEmpty()
    {
        return this.players.isEmpty();
    }

    boolean contains(ServerPlayer player)
    {
        return this.players.containsKey(player.getUUID());
    }

    /** Runs something whose spawned entities are not births. */
    <T> T withoutBirths(Supplier<T> operation)
    {
        this.paused += 1;

        try
        {
            return operation.get();
        }
        finally
        {
            this.paused -= 1;
        }
    }

    /** Gives the players that can capture an entity that was just spawned. */
    void born(Entity entity, Consumer<ServerPlayer> consumer)
    {
        if (this.isEmpty() || this.paused > 0 || !(entity.level() instanceof ServerLevel world) || !CapturableSpawns.accepts(entity))
        {
            return;
        }

        for (ServerPlayer player : world.players())
        {
            if (this.players.getOrDefault(player.getUUID(), false) && player.distanceToSqr(entity) <= CaptureConditions.MAX_SIZE * CaptureConditions.MAX_SIZE)
            {
                consumer.accept(player);
            }
        }
    }
}
