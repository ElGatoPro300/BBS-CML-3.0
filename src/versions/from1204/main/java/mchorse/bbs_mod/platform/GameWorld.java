package mchorse.bbs_mod.platform;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Small questions to the world that changed after 1.20.1. */
public final class GameWorld
{
    private GameWorld()
    {}

    /** @return the text when it is plain, or {@code null} */
    public static String plain(Component text)
    {
        return text.tryCollapseToString();
    }

    /** The stack an arrow is picked up as. */
    public static ItemStack pickup(AbstractArrow arrow)
    {
        return arrow.getPickupItemStackOrigin();
    }

    /** Places an entity where the one it rides has it. */
    public static void seat(Entity entity, Entity vehicle)
    {
        entity.setPos(vehicle.getPassengerRidingPosition(entity));
    }

    /** A ray through the blocks that is of nobody. */
    public static ClipContext ray(Level world, Vec3 from, Vec3 to)
    {
        return new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty());
    }
}
