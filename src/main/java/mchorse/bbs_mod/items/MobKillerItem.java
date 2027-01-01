package mchorse.bbs_mod.items;

import mchorse.bbs_mod.platform.EntityActions;
import mchorse.bbs_mod.platform.ToolItems;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** A sword that kills in one hit anything that is not a player, to clean a scene while filming. */
public class MobKillerItem extends ToolItems.Sword
{
    public MobKillerItem(Properties settings)
    {
        super(settings);
    }

    @Override
    public boolean isFoil(ItemStack stack)
    {
        return true;
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker)
    {
        if (!target.level().isClientSide && !(target instanceof Player))
        {
            EntityActions.kill(target);
        }

        return super.hurtEnemy(stack, target, attacker);
    }
}
