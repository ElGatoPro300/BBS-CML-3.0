package mchorse.bbs_mod.platform;

import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.OldMinecartBehavior;
import net.minecraft.world.phys.Vec3;

/** Where the carts of the game are on their rails. */
public final class CartRails
{
    private CartRails()
    {}

    /** The carts of the experiment of the game have their own way. Whether its renderer places it on the rail. */
    public static boolean isPlaced(AbstractMinecart cart)
    {
        return cart.getBehavior() instanceof OldMinecartBehavior;
    }

    /** @return the place on the rail, or {@code null} without one */
    public static Vec3 at(AbstractMinecart cart, double x, double y, double z)
    {
        return ((OldMinecartBehavior) cart.getBehavior()).getPos(x, y, z);
    }

    /** @return the place some way ahead on the rail, or {@code null} */
    public static Vec3 along(AbstractMinecart cart, double x, double y, double z, double distance)
    {
        return ((OldMinecartBehavior) cart.getBehavior()).getPosOffs(x, y, z, distance);
    }
}
