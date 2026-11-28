package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.types.item.WorldItemActionClip;

import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;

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
    private final Map<UUID, NbtCompound> previous = new HashMap<>();
    /** Position and velocity of the last clip of each item */
    private final Map<UUID, NbtCompound> motions = new HashMap<>();
    /** World time of the last clip of each item */
    private final Map<UUID, Long> lastFrames = new HashMap<>();

    WorldItemActionClip observe(ItemEntity item)
    {
        if (this.tracked.size() >= MAX_ITEMS || ((RecordedWorldItem) item).bbs$isRecorded())
        {
            return null;
        }
        if (this.tracked.putIfAbsent(item.getUuid(), item) != null)
        {
            return null;
        }
        WorldItemActionClip frame = new WorldItemActionClip();
        frame.capture(item);
        frame.itemStack.set(item.getStack().copy());

        /* This clip is the spawn: the first sample must not make a second one */
        this.remember(item, signature(ActionEntityData.capture(item), item));

        return frame;
    }

    List<WorldItemActionClip> sample(ServerPlayerEntity player)
    {
        for (ItemEntity item : player.getEntityWorld().getEntitiesByClass(ItemEntity.class,
            player.getBoundingBox().expand(RADIUS), entity -> !entity.isRemoved() && !((RecordedWorldItem) entity).bbs$isRecorded()))
        {
            if (this.tracked.size() >= MAX_ITEMS)
            {
                break;
            }
            this.tracked.putIfAbsent(item.getUuid(), item);
        }
        List<WorldItemActionClip> result = new ArrayList<>();
        List<UUID> finished = new ArrayList<>();
        long time = player.getEntityWorld().getTime();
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
            NbtCompound data = ActionEntityData.capture(item);
            NbtCompound signature = signature(data, item);
            boolean changed = !signature.equals(this.previous.get(entry.getKey()));
            if (changed || correction && this.needsCorrection(entry.getKey(), item, data, time, interval))
            {
                WorldItemActionClip clip = new WorldItemActionClip();
                clip.capture(item);
                clip.itemStack.set(item.getStack().copy());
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

    private void remember(ItemEntity item, NbtCompound signature)
    {
        this.previous.put(item.getUuid(), signature);
        this.motions.put(item.getUuid(), motion(ActionEntityData.capture(item)));
        this.lastFrames.put(item.getUuid(), item.getEntityWorld().getTime());
    }

    /** Whether a clip is due to put the playback of a moving item back where it was: every N ticks while it moves, and when it comes to rest. */
    private boolean needsCorrection(UUID id, ItemEntity item, NbtCompound data, long time, int interval)
    {
        NbtCompound last = this.motions.get(id);
        if (last == null || last.equals(motion(data)))
        {
            return false;
        }
        boolean rest = item.isOnGround() && item.getVelocity().lengthSquared() < REST_SPEED * REST_SPEED;
        return rest || time - this.lastFrames.getOrDefault(id, time) >= interval;
    }

    /** What is left of the NBT when the movement and the counters are taken away: the changes that always make a clip. */
    private static NbtCompound signature(NbtCompound data, ItemEntity item)
    {
        NbtCompound signature = data.copy();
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
    private static NbtCompound motion(NbtCompound data)
    {
        NbtCompound motion = new NbtCompound();
        motion.put("Pos", data.get("Pos"));
        motion.put("Motion", data.get("Motion"));
        return motion;
    }
}
