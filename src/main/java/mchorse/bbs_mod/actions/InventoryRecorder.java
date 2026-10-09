package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.actions.types.item.InventoryActionClip;
import mchorse.bbs_mod.actions.values.InventoryChanges;

import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.List;

/** Server snapshots are compared once per recording tick, not once per UI update. */
final class InventoryRecorder
{
    private List<ItemStack> previous;
    private int selected = -1;

    InventoryActionClip sample(ServerPlayerEntity player)
    {
        List<ItemStack> current = ActionInventoryCapture.snapshot(player);
        InventoryActionClip clip = new InventoryActionClip();
        clip.baseline.set(this.previous == null);
        for (int i = 0; i < current.size(); i++)
        {
            ItemStack before = this.previous == null ? ItemStack.EMPTY : this.previous.get(i);
            ItemStack after = current.get(i);
            if (this.previous == null || !ItemStack.areEqual(before, after))
            {
                InventoryChanges.Slot slot = new InventoryChanges.Slot(String.valueOf(clip.changes.getList().size()));
                slot.index.set(i);
                slot.before.set(before.copy());
                slot.after.set(after.copy());
                clip.changes.add(slot);
            }
        }
        int selected = player.getInventory().selectedSlot;
        if (this.selected != selected)
        {
            clip.selectedSlot.set(selected);
        }
        this.previous = current;
        this.selected = selected;
        return clip.changes.getList().isEmpty() && clip.selectedSlot.get() < 0 ? null : clip;
    }
}
