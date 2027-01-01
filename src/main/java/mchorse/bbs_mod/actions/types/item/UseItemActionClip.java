package mchorse.bbs_mod.actions.types.item;

import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.mc.ValueItemStack;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.clips.Clip;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

public class UseItemActionClip extends ItemActionClip
{
    public static final int START = 0;
    public static final int RELEASE = 1;
    public static final int FINISH = 2;

    public final ValueInt phase = new ValueInt("phase", START, START, FINISH);
    public final ValueInt remainingTicks = new ValueInt("remaining_ticks", 0, 0, Integer.MAX_VALUE);
    public final ValueBoolean capturedDrops = new ValueBoolean("captured_drops", false);
    public final ValueItemStack resultStack = new ValueItemStack("result_stack");
    public final ValueBoolean recordedResult = new ValueBoolean("recorded_result", false);

    public UseItemActionClip()
    {
        this.add(this.phase);
        this.add(this.remainingTicks);
        this.add(this.capturedDrops);
        this.add(this.resultStack);
        this.add(this.recordedResult);
    }

    @Override
    public boolean canApplyOnSeek()
    {
        return false;
    }

    @Override
    public void applyAction(LivingEntity actor, SuperFakePlayer player, Film film, Replay replay, int tick)
    {
        InteractionHand hand = this.hand.get() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;

        this.applyPositionRotation(player, replay, tick);
        ItemStack stack = this.itemStack.get().copy();
        player.setItemInHand(hand, stack);

        if (this.capturedProjectiles.get())
        {
            return;
        }

        LivingEntity target = actor == null ? player : actor;

        if (this.phase.get() == FINISH)
        {
            ItemStack result = stack.finishUsingItem(player.level(), target);

            if (this.recordedResult.get())
            {
                result = this.resultStack.get().copy();
            }

            if (actor instanceof ActorEntity entity)
            {
                ItemStack remaining = this.recordedResult.get() ? this.itemStack.get() : stack;
                entity.getActorInventory().finishUse(entity, this.itemStack.get(), remaining, this.capturedDrops.get() ? ItemStack.EMPTY : result);
            }
            else if (actor != null)
            {
                actor.setItemInHand(hand, result);
            }
        }
        else if (this.phase.get() == RELEASE)
        {
            player.startUsingItem(hand);
            stack.releaseUsing(player.level(), player, this.remainingTicks.get());
        }
        else
        {
            stack.use(player.level(), player, hand);
        }
    }

    @Override
    protected Clip create()
    {
        return new UseItemActionClip();
    }
}
