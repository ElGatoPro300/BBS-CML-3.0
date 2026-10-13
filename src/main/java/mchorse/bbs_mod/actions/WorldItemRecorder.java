package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.actions.types.item.WorldItemActionClip;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Bounded nearby capture follows each admitted item until removal. */
final class WorldItemRecorder
{
    private static final int MAX_ITEMS = 256;
    private static final double RADIUS = 16D;
    private final Map<UUID, ItemEntity> tracked = new HashMap<>();
    private final Map<UUID, CompoundTag> previous = new HashMap<>();

    WorldItemActionClip observe(ItemEntity item)
    {
        if (this.tracked.size() >= MAX_ITEMS || ((RecordedWorldItem) item).bbs$isRecorded())
        {
            return null;
        }
        if (this.tracked.putIfAbsent(item.getUUID(), item) != null)
        {
            return null;
        }
        WorldItemActionClip frame = new WorldItemActionClip();
        frame.capture(item);
        frame.itemStack.set(item.getItem().copy());
        return frame;
    }

    List<WorldItemActionClip> sample(ServerPlayer player)
    {
        for (ItemEntity item : player.level().getEntitiesOfClass(ItemEntity.class,
            player.getBoundingBox().inflate(RADIUS), entity -> !entity.isRemoved() && !((RecordedWorldItem) entity).bbs$isRecorded()))
        {
            if (this.tracked.size() >= MAX_ITEMS)
            {
                break;
            }
            this.tracked.putIfAbsent(item.getUUID(), item);
        }
        List<WorldItemActionClip> result = new ArrayList<>();
        List<UUID> finished = new ArrayList<>();
        for (Map.Entry<UUID, ItemEntity> entry : this.tracked.entrySet())
        {
            ItemEntity item = entry.getValue();
            if (item.isRemoved() && (item.getRemovalReason() == Entity.RemovalReason.UNLOADED_TO_CHUNK
                || item.getRemovalReason() == Entity.RemovalReason.UNLOADED_WITH_PLAYER))
            {
                finished.add(entry.getKey());
                continue;
            }
            CompoundTag signature = ActionEntityData.capture(item);
            signature.remove("Age");
            signature.remove("PickupDelay");
            signature.putBoolean("BBSRemoved", item.isRemoved());
            if (!signature.equals(this.previous.get(entry.getKey())))
            {
                WorldItemActionClip clip = new WorldItemActionClip();
                clip.capture(item);
                clip.itemStack.set(item.getItem().copy());
                clip.removed.set(item.isRemoved());
                result.add(clip);
                this.previous.put(entry.getKey(), signature);
            }
            if (item.isRemoved())
            {
                finished.add(entry.getKey());
            }
        }
        for (UUID id : finished)
        {
            this.tracked.remove(id);
            this.previous.remove(id);
        }
        return result;
    }
}
