package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.actions.types.item.InventoryActionClip;
import mchorse.bbs_mod.actions.values.InventoryChanges;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.runtime.RecordedFrameIndex;
import mchorse.bbs_mod.network.ServerNetwork;
import mchorse.bbs_mod.utils.clips.Clip;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/** Playback identities and recorded ownership belong to one replay session. */
public final class RecordedActionSession
{
    private final Map<String, Entity> entities = new HashMap<>();
    private final List<ItemStack> inventory = new ArrayList<>();
    private final FaithfulWorldItems worldItems = new FaithfulWorldItems();
    private boolean initialized;
    private int selected;
    private Replay source;
    private long revision = -1L;
    private final List<InventoryActionClip> frames = new ArrayList<>();
    private boolean faithful;
    private boolean faithfulItems;
    private final RecordedFrameIndex<ItemStack> slots = new RecordedFrameIndex<>();
    private final NavigableMap<Integer, Integer> selectedFrames = new TreeMap<>();

    private void index(Replay replay)
    {
        if (this.source == replay && this.revision == replay.getActionRevision())
        {
            return;
        }
        this.source = replay;
        this.revision = replay.getActionRevision();
        this.frames.clear();
        this.slots.clear();
        this.selectedFrames.clear();
        for (Clip value : replay.actions.getClips(Clip.class))
        {
            if (value instanceof InventoryActionClip frame && frame.enabled.get())
            {
                this.frames.add(frame);
                for (InventoryChanges.Slot slot : frame.changes.getList())
                {
                    this.slots.add(String.valueOf(slot.index.get()), frame.tick.get(), slot.after.get());
                }
                if (frame.selectedSlot.get() >= 0)
                {
                    this.selectedFrames.put(frame.tick.get(), frame.selectedSlot.get());
                }
            }
        }
        this.frames.sort(Comparator.comparingInt(frame -> frame.tick.get()));
    }

    public void prepareInventory(Replay replay, LivingEntity actor, int tick)
    {
        this.index(replay);
        this.faithful = replay.faithfulInventory.get();
        if (!this.initialized)
        {
            InventoryActionClip baseline = null;
            for (InventoryActionClip frame : this.frames)
            {
                if (frame.tick.get() <= tick && frame.baseline.get())
                {
                    baseline = frame;
                }
            }
            if (baseline != null)
            {
                this.inventory(baseline, actor, true);
                for (InventoryActionClip frame : this.frames)
                {
                    if (frame.tick.get() >= baseline.tick.get() && frame.tick.get() < tick && !frame.baseline.get())
                    {
                        this.inventory(frame, actor, true);
                    }
                }
            }
        }
    }

    public void finishInventory(Replay replay, LivingEntity actor, int tick)
    {
        if (!this.faithful || !this.initialized)
        {
            return;
        }
        this.inventory.replaceAll(stack -> ItemStack.EMPTY);
        this.slots.sample(tick).forEach((id, stack) -> this.inventory.set(Integer.parseInt(id), stack.copy()));
        Map.Entry<Integer, Integer> selectedFrame = this.selectedFrames.floorEntry(tick);
        if (selectedFrame != null)
        {
            this.selected = selectedFrame.getValue();
        }
        for (int i = 0; i < this.inventory.size(); i++)
        {
            if (actor instanceof PlayerEntity player)
            {
                player.getInventory().setStack(i, this.inventory.get(i).copy());
                this.selectSlot(player);
            }
            else if (actor instanceof ActorEntity entity && entity.isAlive())
            {
                entity.getActorInventory().changeSlot(i, ItemStack.EMPTY, this.inventory.get(i), true);
            }
        }
    }

    /**
     * A real player also has to tell its client about the slot. Writing it only on the
     * server leaves the client on the slot it had before the playback, and the sync of the
     * keyframed slot is skipped because the server already holds the same value.
     */
    private void selectSlot(PlayerEntity player)
    {
        if (player instanceof ServerPlayerEntity serverPlayer)
        {
            ServerNetwork.sendSelectedSlot(serverPlayer, this.selected);
        }
        else
        {
            player.getInventory().selectedSlot = this.selected;
        }
    }

    public void invalidate()
    {
        this.revision = -1L;
        this.worldItems.invalidate();
    }


    public RecordedActionSession()
    {
        for (int i = 0; i < 41; i++)
        {
            this.inventory.add(ItemStack.EMPTY);
        }
    }

    public void worldItems(SuperFakePlayer player, Replay replay, int tick)
    {
        this.worldItems.sample(player, replay, tick);
        this.faithfulItems = replay.faithfulItems.get() && this.worldItems.hasFrames();
    }

    public void clearWorldItems()
    {
        this.worldItems.clear();
        this.faithfulItems = false;
    }

    public boolean isFaithfulItems()
    {
        return this.faithfulItems;
    }

    public Entity find(String id)
    {
        return this.entities.get(id);
    }

    public void bind(String id, Entity entity)
    {
        if (!id.isEmpty())
        {
            this.entities.put(id, entity);
        }
    }

    public void inventory(InventoryActionClip clip, LivingEntity actor, boolean faithful)
    {
        if (clip.baseline.get() && this.initialized)
        {
            return;
        }
        boolean initial = !this.initialized && clip.baseline.get();
        for (InventoryChanges.Slot slot : clip.changes.getList())
        {
            int index = slot.index.get();
            this.inventory.set(index, slot.after.get().copy());
            if (!initial && !faithful && clip.worldTransfer.get()
                && (!ItemStack.areItemsEqual(slot.before.get(), slot.after.get()) || slot.before.get().getCount() != slot.after.get().getCount()))
            {
                continue;
            }
            if (actor instanceof PlayerEntity player && index < player.getInventory().size())
            {
                ItemStack owned = player.getInventory().getStack(index);
                if (initial || faithful || ItemStack.areEqual(owned, slot.before.get()))
                {
                    player.getInventory().setStack(index, slot.after.get().copy());
                }
            }
            else if (actor instanceof ActorEntity entity)
            {
                entity.getActorInventory().changeSlot(index, slot.before.get(), slot.after.get(), initial || faithful);
            }
        }
        if (clip.selectedSlot.get() >= 0)
        {
            this.selected = clip.selectedSlot.get();
            if (actor instanceof PlayerEntity player)
            {
                this.selectSlot(player);
            }
        }
        this.initialized = true;
    }

    public boolean hasInventory()
    {
        return this.initialized;
    }

    public void fillProxy(SuperFakePlayer player)
    {
        if (this.initialized)
        {
            for (int i = 0; i < this.inventory.size(); i++)
            {
                player.getInventory().setStack(i, this.inventory.get(i).copy());
            }
            player.getInventory().selectedSlot = this.selected;
        }
    }

    public void clear()
    {
        this.worldItems.clear();
        this.entities.clear();
        this.initialized = false;
        this.inventory.replaceAll(stack -> ItemStack.EMPTY);
        this.frames.clear();
        this.source = null;
        this.revision = -1L;
    }
}
