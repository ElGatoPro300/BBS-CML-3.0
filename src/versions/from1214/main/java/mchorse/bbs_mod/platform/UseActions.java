package mchorse.bbs_mod.platform;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;

/** What is done with an item while it is used, by its name. */
public final class UseActions
{
    private UseActions()
    {}

    public static String of(ItemStack stack)
    {
        return stack.getUseAnimation().name();
    }

    /** Whether this version of the game has an action with this name. */
    public static boolean exists(String name)
    {
        for (ItemUseAnimation action : ItemUseAnimation.values())
        {
            if (action.name().equals(name))
            {
                return true;
            }
        }

        return false;
    }
}
