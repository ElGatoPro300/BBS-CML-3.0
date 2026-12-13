package mchorse.bbs_mod.items;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.blocks.ModelBlock;

import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.ShovelItem;
import net.minecraft.item.ToolMaterials;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;

/** The tool to select areas of the world; the item itself does nothing, the client does the selecting. */
public class StructurePickerItem extends ShovelItem
{
    public StructurePickerItem(Settings settings)
    {
        /* Without an attack of its own, as the tool of 1.21 that has none */
        super(ToolMaterials.WOOD, 0F, 0F, settings);
    }

    /** Using or attacking a block with the tool must not place, break or open anything, but a model block can still be opened. */
    public static void registerEvents()
    {
        AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) -> holds(player, hand) ? ActionResult.SUCCESS : ActionResult.PASS);
        UseBlockCallback.EVENT.register((player, world, hand, hit) ->
        {
            if (!holds(player, hand))
            {
                return ActionResult.PASS;
            }

            return hit != null && world.getBlockState(hit.getBlockPos()).getBlock() instanceof ModelBlock ? ActionResult.PASS : ActionResult.SUCCESS;
        });
    }

    private static boolean holds(PlayerEntity player, Hand hand)
    {
        return player.getStackInHand(hand).isOf(BBSMod.STRUCTURE_PICKER_ITEM);
    }

    @Override
    public boolean hasGlint(ItemStack stack)
    {
        return true;
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context)
    {
        return ActionResult.SUCCESS;
    }
}
