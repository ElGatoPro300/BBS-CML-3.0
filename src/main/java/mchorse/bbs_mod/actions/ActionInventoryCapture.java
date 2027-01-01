package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.platform.Stacks;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Count deltas exclude durability/component-only changes to tools. */
final class ActionInventoryCapture
{
    private ActionInventoryCapture()
    {}

    static List<ItemStack> snapshot(Player player)
    {
        List<ItemStack> result = new ArrayList<>();

        for (int i = 0; i < player.getInventory().getContainerSize(); i++)
        {
            result.add(player.getInventory().getItem(i).copy());
        }

        return result;
    }

    static List<ItemStack> consumed(List<ItemStack> before, Player player)
    {
        Map<Item, Integer> amounts = new HashMap<>();

        for (ItemStack stack : before)
        {
            if (!stack.isEmpty())
            {
                amounts.merge(stack.getItem(), stack.getCount(), Integer::sum);
            }
        }

        for (ItemStack stack : snapshot(player))
        {
            if (!stack.isEmpty())
            {
                amounts.merge(stack.getItem(), -stack.getCount(), Integer::sum);
            }
        }

        List<ItemStack> result = new ArrayList<>();
        List<ItemStack> after = snapshot(player);

        for (ItemStack stack : before)
        {
            int loss = count(before, stack) - count(after, stack) - count(result, stack);
            int count = Math.min(stack.getCount(), Math.min(Math.max(0, loss), Math.max(0, amounts.getOrDefault(stack.getItem(), 0))));

            if (count > 0)
            {
                result.add(stack.copyWithCount(count));
                amounts.merge(stack.getItem(), -count, Integer::sum);
            }
        }

        return result;
    }

    private static int count(List<ItemStack> stacks, ItemStack requested)
    {
        int count = 0;

        for (ItemStack stack : stacks)
        {
            if (Stacks.same(stack, requested))
            {
                count += stack.getCount();
            }
        }

        return count;
    }
}
