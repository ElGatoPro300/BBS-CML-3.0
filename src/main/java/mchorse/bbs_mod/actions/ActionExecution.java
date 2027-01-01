package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.types.ActionClip;
import mchorse.bbs_mod.actions.types.item.ItemDropActionClip;
import mchorse.bbs_mod.entity.ActorEntity;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Scoped adapter entry point shared by every server action clip. */
public final class ActionExecution
{
    private ActionExecution()
    {}

    public static void run(SuperFakePlayer player, LivingEntity actor, ActionClip clip, Runnable action)
    {
        try (ActionExecutionScope scope = new ActionExecutionScope(player, actor))
        {
            List<ItemStack> before = actor instanceof Player actual ? ActionInventoryCapture.snapshot(actual) : List.of();
            BBSMod.getActions().beginExecution(player, clip);

            try
            {
                action.run();

                if (actor instanceof ActorEntity entity)
                {
                    for (ItemStack stack : clip.consumedItems.getStacks())
                    {
                        entity.getActorInventory().consume(stack);
                    }
                }
                else if (actor instanceof Player actual)
                {
                    List<ItemStack> removed = ActionInventoryCapture.consumed(before, actual);
                    List<ItemStack> expected = clip.consumedItems.getStacks();

                    if (expected.isEmpty() && clip instanceof ItemDropActionClip drop && drop.consumeOwnership.get())
                    {
                        expected = List.of(drop.itemStack.get());
                    }

                    for (ItemStack stack : expected)
                    {
                        int amount = stack.getCount();

                        for (ItemStack consumed : removed)
                        {
                            if (ItemStack.isSameItemSameComponents(stack, consumed))
                            {
                                amount -= consumed.getCount();
                            }
                        }

                        for (int i = 0; i < actual.getInventory().getContainerSize() && amount > 0; i++)
                        {
                            ItemStack owned = actual.getInventory().getItem(i);

                            if (ItemStack.isSameItemSameComponents(stack, owned))
                            {
                                int taken = Math.min(amount, owned.getCount());
                                owned.shrink(taken);
                                amount -= taken;
                            }
                        }
                    }
                }
            }
            finally
            {
                BBSMod.getActions().endExecution();
            }
        }
    }
}
