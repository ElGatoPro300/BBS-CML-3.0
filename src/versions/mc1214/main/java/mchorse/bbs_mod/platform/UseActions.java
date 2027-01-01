package mchorse.bbs_mod.platform;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;

/** What is done with an item while it is used, by its name. */
public final class UseActions
{
    /** What these versions call the throw of a trident. Since 1.21.11 it is the one of the spears, which are another item. */
    private static final String THROW = "SPEAR";
    private static final String TRIDENT = "TRIDENT";

    private UseActions()
    {}

    public static String of(ItemStack stack)
    {
        String name = stack.getUseAnimation().name();

        return name.equals(THROW) ? TRIDENT : name;
    }

    /** Whether this version of the game has an action with this name. */
    public static boolean exists(String name)
    {
        if (name.equals(TRIDENT) || name.equals(THROW))
        {
            return name.equals(TRIDENT);
        }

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
