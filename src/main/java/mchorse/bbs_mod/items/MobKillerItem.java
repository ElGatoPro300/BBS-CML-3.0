package mchorse.bbs_mod.items;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;

/** A sword that kills in one hit anything that is not a player, to clean a scene while filming. */
public class MobKillerItem extends Item
{
    public MobKillerItem(Settings settings)
    {
        super(settings);
    }

    @Override
    public boolean hasGlint(ItemStack stack)
    {
        return true;
    }

    @Override
    public void postHit(ItemStack stack, LivingEntity target, LivingEntity attacker)
    {
        if (target.getEntityWorld() instanceof ServerWorld world && !(target instanceof PlayerEntity))
        {
            target.kill(world);
        }

        super.postHit(stack, target, attacker);
    }
}
