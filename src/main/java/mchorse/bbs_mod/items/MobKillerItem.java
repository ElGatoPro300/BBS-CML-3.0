package mchorse.bbs_mod.items;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.ToolMaterial;

/** A sword that kills in one hit anything that is not a player, to clean a scene while filming. */
public class MobKillerItem extends SwordItem
{
    public MobKillerItem(Properties settings)
    {
        super(ToolMaterial.WOOD, 0F, 0F, settings);
    }

    @Override
    public boolean isFoil(ItemStack stack)
    {
        return true;
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker)
    {
        if (target.level() instanceof ServerLevel world && !(target instanceof Player))
        {
            target.kill(world);
        }

        return super.hurtEnemy(stack, target, attacker);
    }
}
