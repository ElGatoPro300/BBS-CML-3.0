package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.entity.ActorEntity;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Small questions to the world that changed after 1.20.1. */
public final class GameWorld
{
    private GameWorld()
    {}

    /** @return the text when it is plain, or {@code null}; this version cannot tell, and gives all of them */
    public static String plain(Component text)
    {
        return text.getString();
    }

    /** The stack an arrow is picked up as. */
    public static ItemStack pickup(AbstractArrow arrow)
    {
        return arrow.getPickupItem();
    }

    /** Places an entity where the one it rides has it. */
    public static void seat(Entity entity, Entity vehicle)
    {
        entity.setPos(vehicle.getX(), vehicle.getY() + vehicle.getPassengersRidingOffset() + entity.getMyRidingOffset(), vehicle.getZ());
    }

    /** A ray through the blocks that is of nobody: this version needs an entity for it. */
    public static ClipContext ray(Level world, Vec3 from, Vec3 to)
    {
        ActorEntity entity = new ActorEntity(BBSMod.ACTOR_ENTITY, world);

        entity.setPosRaw(from.x, from.y, from.z);

        return new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity);
    }
}
