package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.mixin.FishingBobberEntityAccessor;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.Level;

/** The bobbers of the fishing rods. */
public final class FishingHooks
{
    private FishingHooks()
    {}

    /** How many ticks sooner the fish come, as of the enchantment of the rod. */
    public static int waitReduction(FishingHook hook)
    {
        return ((FishingBobberEntityAccessor) hook).bbs$getWaitTimeReductionTicks();
    }

    public static FishingHook create(Player player, Level world, int luck, int waitReduction)
    {
        return new FishingHook(player, world, luck, waitReduction);
    }
}
