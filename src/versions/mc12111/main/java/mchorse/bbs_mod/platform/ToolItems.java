package mchorse.bbs_mod.platform;

import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.ToolMaterial;

/** Wooden tools without an attack of their own. */
public final class ToolItems
{
    private ToolItems()
    {}

    /* The material gives them a durability, which they did not have with a stack size of their own */
    private static Item.Properties unbreakable(Item.Properties settings)
    {
        return settings.component(DataComponents.UNBREAKABLE, Unit.INSTANCE);
    }

    public static class Sword extends Item
    {
        public Sword(Properties settings)
        {
            super(unbreakable(settings.sword(ToolMaterial.WOOD, 0F, 0F)));
        }

        /** Called before the item wears out. */
        protected void onHit(LivingEntity target)
        {}

        @Override
        public void hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker)
        {
            this.onHit(target);

            super.hurtEnemy(stack, target, attacker);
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
