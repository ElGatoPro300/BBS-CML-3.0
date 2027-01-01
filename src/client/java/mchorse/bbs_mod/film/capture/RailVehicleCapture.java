package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.forms.entities.MCEntity;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.OldMinecartBehavior;
import net.minecraft.world.phys.Vec3;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Reads a minecart for the capture. The game draws a cart facing along the rail it is on (the renderer works the yaw and the pitch out from
 * two points of the rail a little way before and behind it), while the entity holds the angle the server sent it, reached a few ticks
 * later, so the take lagged on a curve. A cart that is on a rail is read with the angles it is drawn with; any other entity, or a cart off
 * its rail, as it is.
 */
final class RailVehicleCapture
{
    /** How far along the rail, in blocks, the renderer of the game looks for the direction. */
    private static final double REACH = 0.30000001192092896D;

    /** The yaw last written for each cart, which the next one is brought next to so a turn never goes the long way round. */
    private final Map<Entity, Float> last = new IdentityHashMap<>();

    void clear()
    {
        this.last.clear();
    }

    MCEntity read(Entity entity)
    {
        if (!(entity instanceof AbstractMinecart cart) || !(cart.getBehavior() instanceof OldMinecartBehavior controller))
        {
            return new MCEntity(entity);
        }

        double x = cart.getX();
        double y = cart.getY();
        double z = cart.getZ();
        Vec3 snapped = controller.getPos(x, y, z);
        Vec3 ahead = controller.getPosOffs(x, y, z, REACH);
        Vec3 behind = controller.getPosOffs(x, y, z, -REACH);
        float[] angles = RailAngles.of(place(snapped), place(ahead), place(behind));

        /* The renderer draws the cart on its rail: the place is the one on the rail, and its height the middle of the two points along it */
        Vec3 onRail = snapped == null ? null : new Vec3(snapped.x, ((ahead == null ? snapped : ahead).y + (behind == null ? snapped : behind).y) / 2D, snapped.z);

        if (angles == null)
        {
            return onRail == null ? new MCEntity(entity) : new RailVehicleEntity(entity, cart.getYRot(), cart.getXRot(), onRail);
        }

        float yaw = RailAngles.unwrap(angles[0], this.last.getOrDefault(cart, cart.getYRot()));

        this.last.put(cart, yaw);

        return new RailVehicleEntity(entity, yaw, angles[1], onRail);
    }

    private static double[] place(Vec3 point)
    {
        return point == null ? null : new double[] {point.x, point.y, point.z};
    }
}
