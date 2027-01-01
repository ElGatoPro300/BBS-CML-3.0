package mchorse.bbs_mod.platform;

import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;

/** Wooden tools without an attack of their own. */
public final class ToolItems
{
    private ToolItems()
    {}

    public static class Sword extends SwordItem
    {
        public Sword(Properties settings)
        {
            super(Tiers.WOOD, 0, 0F, settings);
        }
    }

    public static class Hoe extends HoeItem
    {
        public Hoe(Properties settings)
        {
            super(Tiers.WOOD, 0, 0F, settings);
        }
    }

    public static class Shovel extends ShovelItem
    {
        public Shovel(Properties settings)
        {
            super(Tiers.WOOD, 0F, 0F, settings);
        }
    }
}
