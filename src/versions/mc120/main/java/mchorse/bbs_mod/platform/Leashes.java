package mchorse.bbs_mod.platform;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

/** The leads entities are tied with. */
public final class Leashes
{
    /** The key of the lead in the data of an entity. */
    public static final String KEY = "Leash";

    /** The distance at which a lead breaks. */
    public static final double MAX_LENGTH = 10D;

    private Leashes()
    {}

    public static boolean canTie(Entity entity, Player player)
    {
        return entity instanceof Mob mob && mob.canBeLeashed(player);
    }

    /** Takes the lead off, and tells the clients. */
    public static void untie(Entity entity)
    {
        if (entity instanceof Mob mob && mob.isLeashed())
        {
            mob.dropLeash(true, false);
        }
    }

    /** Takes the lead off, and drops it. */
    public static void drop(Mob mob)
    {
        mob.dropLeash(true, false);
    }
}
