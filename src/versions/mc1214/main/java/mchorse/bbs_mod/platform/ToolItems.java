package mchorse.bbs_mod.platform;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.Unbreakable;

/** Wooden tools without an attack of their own. */
public final class ToolItems
{
    private ToolItems()
    {}

    /* The material gives them a durability, which they did not have with a stack size of their own */
    private static Item.Properties unbreakable(Item.Properties settings)
    {
        return settings.component(DataComponents.UNBREAKABLE, new Unbreakable(false));
    }

    public static class Sword extends SwordItem
    {
        public Sword(Properties settings)
        {
            super(ToolMaterial.WOOD, 0F, 0F, unbreakable(settings));
        }

        /** Called before the item wears out. */
        protected void onHit(LivingEntity target)
        {}

        @Override
        public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker)
        {
            this.onHit(target);

            return super.hurtEnemy(stack, target, attacker);
        }
    }

    public static class Hoe extends HoeItem
    {
        public Hoe(Properties settings)
        {
            super(ToolMaterial.WOOD, 0F, 0F, unbreakable(settings));
        }
    }

    public static class Shovel extends ShovelItem
    {
        public Shovel(Properties settings)
        {
            super(ToolMaterial.WOOD, 0F, 0F, unbreakable(settings));
        }
    }
}
