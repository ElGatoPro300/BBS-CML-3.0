package mchorse.bbs_mod.platform;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.Leashable;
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
        return entity.startRiding(vehicle, force, true);
    }

    /** Gives a tamed animal of the player to another one. */
    public static void passOwnership(Entity entity, Player from, LivingEntity to)
    {
        if (entity instanceof TamableAnimal animal && isOf(animal.getOwnerReference(), from))
        {
            animal.setOwner(to);
        }
        else if (entity instanceof AbstractHorse horse && isOf(horse.getOwnerReference(), from))
        {
            horse.setOwner(to);
        }
    }

    private static boolean isOf(EntityReference<LivingEntity> owner, Player player)
    {
        return owner != null && owner.matches(player);
    }

    /** Sends a packet to the players that see the entity. */
    public static void broadcast(ServerLevel world, Entity entity, Packet<ClientGamePacketListener> packet)
    {
        world.getChunkSource().sendToTrackingPlayers(entity, packet);
    }

    /** Makes the clients get where the entity is and how it moves on this tick. */
    public static void sync(Entity entity)
    {
        entity.needsSync = true;
    }

    /** Where its leash is tied, from its place. */
    public static Vec3 leash(Entity entity, float transition)
    {
        return entity instanceof Leashable leashable ? leashable.getLeashOffset(transition) : Vec3.ZERO;
    }
}
