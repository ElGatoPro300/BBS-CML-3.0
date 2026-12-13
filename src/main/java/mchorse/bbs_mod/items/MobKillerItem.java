package mchorse.bbs_mod.items;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SwordItem;
import net.minecraft.item.ToolMaterial;
import net.minecraft.server.world.ServerWorld;

/** A sword that kills in one hit anything that is not a player, to clean a scene while filming. */
public class MobKillerItem extends SwordItem
{
    public MobKillerItem(Settings settings)
    {
        super(ToolMaterial.WOOD, 0F, 0F, settings);
    }

    @Override
    public boolean hasGlint(ItemStack stack)
    {
        return true;
    }

    @Override
    public boolean postHit(ItemStack stack, LivingEntity target, LivingEntity attacker)
    {
        if (target.getWorld() instanceof ServerWorld world && !(target instanceof PlayerEntity))
        {
            target.kill(world);
        }

        return super.postHit(stack, target, attacker);
    }
}
