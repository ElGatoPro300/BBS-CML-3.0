package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.film.capture.CaptureConditions;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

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

    void start(ServerPlayerEntity player, boolean births)
    {
        this.players.put(player.getUuid(), births);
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

    boolean contains(ServerPlayerEntity player)
    {
        return this.players.containsKey(player.getUuid());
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
    void born(Entity entity, Consumer<ServerPlayerEntity> consumer)
    {
        if (this.isEmpty() || this.paused > 0 || !(entity.getEntityWorld() instanceof ServerWorld world) || !CapturableSpawns.accepts(entity))
        {
            return;
        }

        for (ServerPlayerEntity player : world.getPlayers())
        {
            if (this.players.getOrDefault(player.getUuid(), false) && player.squaredDistanceTo(entity) <= CaptureConditions.MAX_SIZE * CaptureConditions.MAX_SIZE)
            {
                consumer.accept(player);
            }
        }
    }
}
