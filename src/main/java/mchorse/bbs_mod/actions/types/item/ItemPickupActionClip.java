package mchorse.bbs_mod.actions.types.item;

import mchorse.bbs_mod.actions.ItemTransfer;
import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.actions.values.EntityActionTarget;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.utils.clips.Clip;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

public final class ItemPickupActionClip extends ItemActionClip
{
    public final EntityActionTarget target = new EntityActionTarget("target");

    public ItemPickupActionClip()
    {
        this.add(this.target);
    }

    @Override
    public boolean canApplyOnSeek()
    {
        return false;
    }

    @Override
    public void shift(double dx, double dy, double dz)
    {
        this.target.shift(dx, dy, dz);
    }

    @Override
    public void applyAction(LivingEntity actor, SuperFakePlayer player, Film film, Replay replay, int tick)
    {
        if (player.getRecordedSession().isFaithfulItems())
        {
            return;
        }
        Entity entity = this.target.find(player, value -> value instanceof ItemEntity item
            && ItemStack.isSameItemSameComponents(item.getItem(), this.itemStack.get()));

        if (!(entity instanceof ItemEntity item) || !ItemStack.isSameItemSameComponents(item.getItem(), this.itemStack.get())
            || item.hasPickUpDelay() || this.itemStack.get().isEmpty())
        {
            return;
        }

        ItemTransfer.pickup(actor == null ? player : actor, item, this.itemStack.get().getCount());
    }

    @Override
    protected Clip create()
    {
        return new ItemPickupActionClip();
    }
}
