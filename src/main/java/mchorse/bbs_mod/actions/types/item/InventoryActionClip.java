package mchorse.bbs_mod.actions.types.item;

import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.actions.types.ActionClip;
import mchorse.bbs_mod.actions.values.InventoryChanges;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.clips.Clip;

import net.minecraft.world.entity.LivingEntity;

/** A baseline or sparse inventory mutation, committed after its world actions. */
public final class InventoryActionClip extends ActionClip
{
    public final ValueBoolean worldTransfer = new ValueBoolean("world_transfer", false);
    public final ValueBoolean baseline = new ValueBoolean("baseline", false);
    public final ValueInt selectedSlot = new ValueInt("selected_slot", -1, -1, 8);
    public final InventoryChanges changes = new InventoryChanges("changes");

    public InventoryActionClip()
    {
        this.add(this.worldTransfer);
        this.add(this.baseline);
        this.add(this.selectedSlot);
        this.add(this.changes);
    }

    @Override
    public boolean canApplyOnSeek()
    {
        return false;
    }

    @Override
    public void applyAction(LivingEntity actor, SuperFakePlayer player, Film film, Replay replay, int tick)
    {
        player.getRecordedSession().inventory(this, actor, replay.faithfulInventory.get());
    }

    @Override
    protected Clip create()
    {
        return new InventoryActionClip();
    }
}
