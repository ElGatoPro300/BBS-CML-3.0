package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.actions.types.item.WorldItemActionClip;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.runtime.RecordedFrameIndex;
import mchorse.bbs_mod.network.ServerNetwork;
import mchorse.bbs_mod.utils.clips.Clip;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Uuids;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Recorded items are reversible presentation; they never grant inventory ownership. */
final class FaithfulWorldItems
{
    private final Map<String, ItemEntity> items = new HashMap<>();
    private final Map<String, NbtCompound> originals = new HashMap<>();
    private final Map<String, WorldItemActionClip> applied = new HashMap<>();
    private final Map<String, Integer> ages = new HashMap<>();
    private ServerWorld world;
    private Replay source;
    private long revision = -1L;
    private final RecordedFrameIndex<WorldItemActionClip> index = new RecordedFrameIndex<>();

    void invalidate()
    {
        this.revision = -1L;
        this.applied.clear();
    }

    boolean hasFrames()
    {
        return !this.index.isEmpty();
    }

    private void index(Replay replay)
    {
        if (this.source == replay && this.revision == replay.getActionRevision())
        {
            return;
        }
        this.index.clear();
        this.source = replay;
        this.revision = replay.getActionRevision();
        for (Clip value : replay.actions.getClips(Clip.class))
        {
            if (value instanceof WorldItemActionClip frame && frame.enabled.get())
            {
                this.index.add(frame.recordedIdentity.get(), frame.tick.get(), frame);
            }
        }
        this.applied.clear();
    }

    void sample(SuperFakePlayer player, Replay replay, int tick)
    {
        this.world = player.getEntityWorld();
        if (!replay.faithfulItems.get())
        {
            this.clear();
            return;
        }
        this.index(replay);
        Map<String, WorldItemActionClip> frames = this.index.sample(tick);
        for (String id : new ArrayList<>(this.items.keySet()))
        {
            if (!frames.containsKey(id))
            {
                this.restore(id);
            }
        }
        for (Map.Entry<String, WorldItemActionClip> entry : frames.entrySet())
        {
            String id = entry.getKey();
            WorldItemActionClip frame = entry.getValue();
            ItemEntity item = this.items.get(id);
            if (item != null)
            {
                ((RecordedWorldItem) item).bbs$setRecordedAge(this.ages.getOrDefault(id, 0) + Math.max(0, tick - frame.tick.get()));
            }
            if (id.isEmpty() || this.applied.get(id) == frame && !frame.relative.get())
            {
                /* No new clip on this tick: the item moves by itself, from the position and the velocity that the last clip gave it */
                if (item != null)
                {
                    ((RecordedWorldItem) item).bbs$setSimulating(true);
                }
                continue;
            }
            if (item == null)
            {
                Entity original = null;
                try
                {
                    original = this.world.getEntity(UUID.fromString(id));
                }
                catch (IllegalArgumentException exception)
                {}
                if (original instanceof ItemEntity existing && !((RecordedWorldItem) existing).bbs$isRecorded())
                {
                    item = existing;
                    NbtCompound saved = ActionEntityData.capture(item);
                    saved.putString("id", "minecraft:item");
                    this.originals.put(id, saved);
                    ((RecordedWorldItem) item).bbs$setRestoreData(saved);
                }
                else if (original instanceof RecordedWorldItem recorded && recorded.bbs$isRecorded())
                {
                    continue;
                }
                else
                {
                    item = new ItemEntity(this.world, frame.posX.get(), frame.posY.get(), frame.posZ.get(), frame.itemStack.get().copy());
                    this.world.spawnEntity(item);
                }
                this.items.put(id, item);
                ServerNetwork.sendFilmEntity(this.world, item.getId());
                ((RecordedWorldItem) item).bbs$setRecorded(true);
            }
            if (item != null)
            {
                NbtCompound data = frame.data();
                this.ages.put(id, (int) data.getShort("Age", (short) 0));
                ((RecordedWorldItem) item).bbs$setRecordedAge(data.getShort("Age", (short) 0) + Math.max(0, tick - frame.tick.get()));
                data.put("UUID", Uuids.INT_STREAM_CODEC, item.getUuid());
                ActionEntityData.restore(item, data);
                item.setStack(frame.itemStack.get().copy());
                double x = frame.posX.get();
                double y = frame.posY.get();
                double z = frame.posZ.get();
                if (frame.relative.get())
                {
                    x += replay.keyframes.x.interpolate(tick);
                    y += replay.keyframes.y.interpolate(tick);
                    z += replay.keyframes.z.interpolate(tick);
                }
                item.setPosition(x, y, z);
                item.setVelocity(frame.velocityX.get(), frame.velocityY.get(), frame.velocityZ.get());
                /* On the tick of a clip the item stays where the clip put it, as a recording with one clip per tick always did */
                ((RecordedWorldItem) item).bbs$setSimulating(false);
                item.setInvisible(frame.removed.get());
                player.getRecordedSession().bind(id, item);
            }
            this.applied.put(id, frame);
        }
    }

    private void restore(String id)
    {
        ItemEntity item = this.items.remove(id);
        NbtCompound saved = this.originals.remove(id);
        this.applied.remove(id);
        this.ages.remove(id);
        if (item != null)
        {
            ((RecordedWorldItem) item).bbs$setRecorded(false);
            ((RecordedWorldItem) item).bbs$setRestoreData(null);
            if (saved != null && !item.isRemoved())
            {
                ActionEntityData.restore(item, saved);
            }
            else
            {
                item.discard();
            }
        }
        if (saved != null && (item == null || item.isRemoved()) && this.world.getEntity(saved.get("UUID", Uuids.INT_STREAM_CODEC).orElse(null)) == null)
        {
            Entity entity = EntityType.loadEntityWithPassengers(saved, this.world, SpawnReason.LOAD, value -> value);
            if (entity != null)
            {
                this.world.spawnEntity(entity);
            }
        }
    }

    void clear()
    {
        for (String id : new ArrayList<>(this.items.keySet()))
        {
            this.restore(id);
        }
        this.applied.clear();
        this.source = null;
        this.revision = -1L;
        this.index.clear();
    }
}
