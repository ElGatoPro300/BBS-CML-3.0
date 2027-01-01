package mchorse.bbs_mod.items;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.blocks.ModelBlock;

import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.context.UseOnContext;

/** The tool to select areas of the world; the item itself does nothing, the client does the selecting. */
public class StructurePickerItem extends ShovelItem
{
    public StructurePickerItem(Properties settings)
    {
        /* Without an attack of its own, as the tool of 1.21 that has none */
        super(Tiers.WOOD, 0F, 0F, settings);
    }

    /** Using or attacking a block with the tool must not place, break or open anything, but a model block can still be opened. */
    public static void registerEvents()
    {
        AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) -> holds(player, hand) ? InteractionResult.SUCCESS : InteractionResult.PASS);
        UseBlockCallback.EVENT.register((player, world, hand, hit) ->
        {
            if (!holds(player, hand))
            {
                return InteractionResult.PASS;
            }

            return hit != null && world.getBlockState(hit.getBlockPos()).getBlock() instanceof ModelBlock ? InteractionResult.PASS : InteractionResult.SUCCESS;
        });
    }

    private static boolean holds(Player player, InteractionHand hand)
    {
        return player.getItemInHand(hand).is(BBSMod.STRUCTURE_PICKER_ITEM);
    }

    @Override
    public boolean isFoil(ItemStack stack)
    {
        return true;
    }

    @Override
    public InteractionResult useOn(UseOnContext context)
    {
        return InteractionResult.SUCCESS;
    }
}
