package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.types.item.WorldItemActionClip;
import mchorse.bbs_mod.platform.EntityData;
import mchorse.bbs_mod.platform.Players;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Bounded nearby capture follows each admitted item until removal.
 *
 * <p>A clip is made when the item appears (its spawn position and velocity: the impulse is recorded once) and whenever something other than its movement
 * changes. Its movement alone makes none, because on playback the item runs the physics of the game between two clips. With the correction on, a moving
 * item also gets one clip every N ticks, and one when it comes to rest, so a playback that diverged is put back where the item was.</p>
 */
final class WorldItemRecorder
{
    private static final int MAX_ITEMS = 256;
    private static final double RADIUS = 16D;
    private static final double REST_SPEED = 1.0E-3D;
    private final Map<UUID, ItemEntity> tracked = new HashMap<>();
    private final Map<UUID, CompoundTag> previous = new HashMap<>();
    /** Position and velocity of the last clip of each item */
    private final Map<UUID, CompoundTag> motions = new HashMap<>();
    /** World time of the last clip of each item */
    private final Map<UUID, Long> lastFrames = new HashMap<>();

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

        /* This clip is the spawn: the first sample must not make a second one */
        this.remember(item, signature(EntityData.save(item), item));

        return frame;
    }

    List<WorldItemActionClip> sample(ServerPlayer player)
    {
        for (ItemEntity item : Players.world(player).getEntitiesOfClass(ItemEntity.class,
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
        long time = Players.world(player).getGameTime();
        boolean correction = BBSSettings.recordingItemPositionCorrection != null && BBSSettings.recordingItemPositionCorrection.get();
        int interval = correction ? BBSSettings.recordingItemPositionCorrectionTicks.get() : 0;
        for (Map.Entry<UUID, ItemEntity> entry : this.tracked.entrySet())
        {
            ItemEntity item = entry.getValue();
            if (item.isRemoved() && (item.getRemovalReason() == Entity.RemovalReason.UNLOADED_TO_CHUNK
                || item.getRemovalReason() == Entity.RemovalReason.UNLOADED_WITH_PLAYER))
            {
                finished.add(entry.getKey());
                continue;
            }
            CompoundTag data = EntityData.save(item);
            CompoundTag signature = signature(data, item);
            boolean changed = !signature.equals(this.previous.get(entry.getKey()));
            if (changed || correction && this.needsCorrection(entry.getKey(), item, data, time, interval))
            {
                WorldItemActionClip clip = new WorldItemActionClip();
                clip.capture(item);
                clip.itemStack.set(item.getItem().copy());
                clip.removed.set(item.isRemoved());
                result.add(clip);
                this.previous.put(entry.getKey(), signature);
                this.motions.put(entry.getKey(), motion(data));
                this.lastFrames.put(entry.getKey(), time);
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
            this.motions.remove(id);
            this.lastFrames.remove(id);
        }
        return result;
    }

    private void remember(ItemEntity item, CompoundTag signature)
    {
        this.previous.put(item.getUUID(), signature);
        this.motions.put(item.getUUID(), motion(EntityData.save(item)));
        this.lastFrames.put(item.getUUID(), item.level().getGameTime());
    }

    /** Whether a clip is due to put the playback of a moving item back where it was: every N ticks while it moves, and when it comes to rest. */
    private boolean needsCorrection(UUID id, ItemEntity item, CompoundTag data, long time, int interval)
    {
        CompoundTag last = this.motions.get(id);
        if (last == null || last.equals(motion(data)))
        {
            return false;
        }
        boolean rest = item.onGround() && item.getDeltaMovement().lengthSqr() < REST_SPEED * REST_SPEED;
        return rest || time - this.lastFrames.getOrDefault(id, time) >= interval;
    }

    /** What is left of the NBT when the movement and the counters are taken away: the changes that always make a clip. */
    private static CompoundTag signature(CompoundTag data, ItemEntity item)
    {
        CompoundTag signature = data.copy();
        signature.remove("Age");
        signature.remove("PickupDelay");
        signature.remove("Pos");
        signature.remove("Motion");
        signature.remove("OnGround");
        signature.remove("FallDistance");
        signature.putBoolean("BBSRemoved", item.isRemoved());
        return signature;
    }

    /** The movement of an item: where it is and where it is going. */
    private static CompoundTag motion(CompoundTag data)
    {
        CompoundTag motion = new CompoundTag();
        motion.put("Pos", data.get("Pos"));
        motion.put("Motion", data.get("Motion"));
        return motion;
    }
}
