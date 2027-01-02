package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.mixin.SwingDurationAccessor;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwingAnimationType;

/** How the items swing when they hit. */
public final class Swings
{
    /** Whether each item has its own swing, and there are spears. */
    public static final boolean EXIST = true;

    private Swings()
    {}

    public static String of(ItemStack stack)
    {
        return stack.getSwingAnimation().type().name();
    }

    public static String recorded(LivingEntity entity)
    {
        return of(entity.getMainHandItem());
    }

    /** In ticks, with what the effects of the entity change. */
    public static int duration(LivingEntity entity)
    {
        return Math.max(1, ((SwingDurationAccessor) entity).bbs$getSwingDuration());
    }

    /** The one with this name, or the usual one. */
    public static SwingAnimationType type(String name)
    {
        for (SwingAnimationType type : SwingAnimationType.values())
        {
            if (type.name().equals(name))
            {
                return type;
            }
        }

        return SwingAnimationType.WHACK;
    }
}
