package mchorse.bbs_mod.platform;

import net.minecraft.advancements.DisplayInfo;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.item.ItemStack;

/** The items the game only keeps to show them. */
public final class ShownItems
{
    private ShownItems()
    {}

    public static ItemStack of(ItemParticleOption particle)
    {
        return particle.getItem();
    }

    public static ItemStack of(DisplayInfo display)
    {
        return display.getIcon();
    }

    /** The crumbs of an item that is not empty. */
    public static ItemParticleOption crumbs(ItemStack stack)
    {
        return new ItemParticleOption(ParticleTypes.ITEM, stack.copy());
    }
}
