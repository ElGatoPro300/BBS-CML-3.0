package mchorse.bbs_mod.platform;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** How the items swing when they hit. */
public final class Swings
{
    /** Whether each item has its own swing, and there are spears. */
    public static final boolean EXIST = false;

    private Swings()
    {}

    /** All the items swing the same way. */
    public static String of(ItemStack stack)
    {
        return "WHACK";
    }

    /** @return nothing, as there is nothing to record */
    public static String recorded(LivingEntity entity)
    {
        return "";
    }

    public static int duration(LivingEntity entity)
    {
        return 6;
    }
}
