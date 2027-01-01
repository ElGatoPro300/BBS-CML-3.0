package mchorse.bbs_mod.platform;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** An item that does something when it is used. */
public abstract class PlatformUseItem extends Item
{
    public PlatformUseItem(Properties settings)
    {
        super(settings);
    }

    /** @return whether using it was all there is to do */
    protected abstract boolean onUse(Level world, Player user, InteractionHand hand);

    @Override
    public InteractionResultHolder<ItemStack> use(Level world, Player user, InteractionHand hand)
    {
        ItemStack stack = user.getItemInHand(hand);

        return new InteractionResultHolder<>(this.onUse(world, user, hand) ? InteractionResult.SUCCESS : InteractionResult.PASS, stack);
    }
}
