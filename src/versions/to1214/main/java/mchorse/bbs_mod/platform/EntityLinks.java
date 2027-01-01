package mchorse.bbs_mod.platform;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** What ties an entity to others: what it rides, its owner and the clients that see it. */
public final class EntityLinks
{
    private EntityLinks()
    {}

    /** @param force whether it also rides what it could not by itself */
    public static boolean ride(Entity entity, Entity vehicle, boolean force)
    {
        return entity.startRiding(vehicle, force);
    }

    /** Gives a tamed animal of the player to another one. */
    public static void passOwnership(Entity entity, Player from, LivingEntity to)
    {
        if (entity instanceof TamableAnimal animal && from.getUUID().equals(animal.getOwnerUUID()))
        {
            animal.setOwnerUUID(to.getUUID());
        }
        else if (entity instanceof AbstractHorse horse && from.getUUID().equals(horse.getOwnerUUID()))
        {
            horse.setOwnerUUID(to.getUUID());
        }
    }

    /** Sends a packet to the players that see the entity. */
    public static void broadcast(ServerLevel world, Entity entity, Packet<ClientGamePacketListener> packet)
    {
        world.getChunkSource().broadcast(entity, packet);
    }

    /** Makes the clients get where the entity is and how it moves on this tick. */
    public static void sync(Entity entity)
    {
        entity.hasImpulse = true;
    }

    /** Where its leash is tied, from its place. */
    public static Vec3 leash(Entity entity, float transition)
    {
        return entity.getLeashOffset(transition);
    }
}
