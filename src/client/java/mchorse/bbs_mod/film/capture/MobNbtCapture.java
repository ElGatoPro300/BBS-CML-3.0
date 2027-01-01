package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.LongType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.NumericType;
import mchorse.bbs_mod.film.capture.nbt.FlatNbt;
import mchorse.bbs_mod.film.capture.nbt.FlatNbtDiff;
import mchorse.bbs_mod.film.capture.nbt.NbtKeyRules;
import mchorse.bbs_mod.film.capture.nbt.NbtKeyRules.Kind;
import mchorse.bbs_mod.film.capture.nbt.NbtKeyRules.Verdict;
import mchorse.bbs_mod.film.capture.nbt.NbtTrackId;
import mchorse.bbs_mod.film.capture.nbt.NbtTrackValue;
import mchorse.bbs_mod.film.capture.nbt.WorldTimeTrack;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.mob.MobDataEntries;
import mchorse.bbs_mod.forms.renderers.mob.MobSaddle;
import mchorse.bbs_mod.mixin.client.DataTrackerEntriesAccessor;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.ItemStack;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Follows the NBT of the captured mobs and writes what changes into the replay: one track per NBT key
 * ({@code mob_nbt/<path>}), with a keyframe only for the keys that changed, never the whole NBT. The NBT is read
 * when the data tracker of the entity changed (a few values compared each tick), and every
 * {@link #READ_INTERVAL} ticks for what the tracker does not hold. A key gets its track the first time it
 * changes, with the value it had before, so a mob that never changes has no tracks.
 *
 * <p>The keys that a {@code mob_*} property of the form covers are written to that property instead (see
 * {@link NbtKeyRules}); the keys of the list the user left out, and the ones that are never tracks, are not
 * written at all.</p>
 */
final class MobNbtCapture
{
    /** How many ticks pass between two readings of the NBT that are not caused by a change of the tracker. */
    private static final int READ_INTERVAL = 20;

    private final Map<CaptureSession, State> states = new IdentityHashMap<>();

    /** What was seen of one captured mob at its last reading. */
    private static final class State
    {
        final Map<Integer, Object> tracker = new HashMap<>();
        /** The tracked keys at the last reading; {@code null} before the first one. */
        Map<String, BaseType> flat;
        /** The last value written to each {@code mob_*} property that covers a key. */
        final Map<String, Object> properties = new HashMap<>();
        /** The entries of the data tracker that are recorded, as they were at the last tick; {@code null} before the first. */
        Map<String, Object> data;
        /** The armor of the horse at the last tick, which the data tracker does not hold. */
        ItemStack bodyArmor = ItemStack.EMPTY;
    }

    /**
     * Reads the mob at the tick when it is time to, and writes the changes.
     *
     * @param excluded the keys that do not become tracks
     */
    void record(Replay replay, CaptureSession session, Entity entity, int tick, Set<String> excluded)
    {
        if (!(replay.form.get() instanceof MobForm))
        {
            return;
        }

        State state = this.states.computeIfAbsent(session, (key) -> new State());
        List<MobDataEntries.Entry> entries = MobDataEntries.of(entity);
        Map<String, Object> data = entries.isEmpty() ? null : MobDataCapture.read(entity, entries);
        List<String> dataChanged = data == null ? List.of() : MobDataCapture.changed(state.data, data);
        boolean changed = trackerChanged(state, entity) || !dataChanged.isEmpty();

        if (entity instanceof Horse horse && !ItemStack.matches(state.bodyArmor, horse.getArmor()))
        {
            state.bodyArmor = horse.getArmor().copy();
            changed = true;
        }

        if (state.flat != null && !changed && tick % READ_INTERVAL != 0)
        {
            return;
        }

        MapType compound = read(entity);

        if (compound == null)
        {
            return;
        }

        String mobId = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
        Map<String, BaseType> tracked = new LinkedHashMap<>();
        Map<String, BaseType> covered = new LinkedHashMap<>();
        Map<String, String> properties = new HashMap<>();

        for (Map.Entry<String, BaseType> entry : FlatNbt.flatten(compound).entrySet())
        {
            Verdict verdict = NbtKeyRules.classify(mobId, entry.getKey(), excluded);

            if (verdict.kind() == Kind.TRACK)
            {
                tracked.put(entry.getKey(), entry.getValue());
            }
            else if (verdict.kind() == Kind.ALIAS && !verdict.recordedElsewhere())
            {
                covered.put(entry.getKey(), entry.getValue());
                properties.put(entry.getKey(), verdict.property());
            }
        }

        if (state.flat != null)
        {
            boolean explained = writeTracks(replay, state.flat, tracked, tick, entity.level().getGameTime());

            /* An entry that changes while no key of the NBT does is something the NBT does not say */
            if (!dataChanged.isEmpty() && !explained)
            {
                MobDataCapture.write(replay, entries, state.data, data, dataChanged, tick, excluded, entity.level().getGameTime());
            }
        }

        if (state.data == null && data != null)
        {
            MobDataCapture.writeInitial(replay, entries, data, tick, excluded);
        }

        state.flat = tracked;
        state.data = data;

        writeProperties(replay, state, entity, covered, properties, tick);
    }

    void clear()
    {
        this.states.clear();
    }

    /** Whether any entry of the data tracker holds another value than at the last reading; keeps the new values. */
    private static boolean trackerChanged(State state, Entity entity)
    {
        Int2ObjectMap<SynchedEntityData.DataItem<?>> entries = ((DataTrackerEntriesAccessor) entity.getEntityData()).bbs$getEntries();
        boolean changed = state.tracker.size() != entries.size();

        for (Int2ObjectMap.Entry<SynchedEntityData.DataItem<?>> pair : entries.int2ObjectEntrySet())
        {
            int id = pair.getIntKey();
            SynchedEntityData.DataItem<?> entry = pair.getValue();
            Object value = entry == null ? null : entry.getValue();

            if (!state.tracker.containsKey(id) || !Objects.equals(value, state.tracker.get(id)))
            {
                state.tracker.put(id, value);
                changed = true;
            }
        }

        return changed;
    }

    /** The NBT of the entity as the game writes it, or {@code null} when a mob cannot write it. */
    private static MapType read(Entity entity)
    {
        try
        {
            CompoundTag compound = entity.saveWithoutId(new CompoundTag());

            MobSaddle.write(entity, compound);

            BaseType data = DataStorageUtils.fromNbt(compound);

            return data instanceof MapType map ? map : null;
        }
        catch (RuntimeException exception)
        {
            return null;
        }
    }

    /**
     * Writes the keys that changed and the keys that are gone; true when there was one. A key that is gone gets a
     * keyframe that says it is absent (it keeps the last value); a key that shows up for the first time gets, at the
     * tick before, a keyframe that says it was absent, so it is not there from the start of the film.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static boolean writeTracks(Replay replay, Map<String, BaseType> before, Map<String, BaseType> after, int tick, long worldTime)
    {
        FlatNbtDiff diff = FlatNbtDiff.compare(before, after);

        if (diff.isEmpty())
        {
            return false;
        }

        for (Map.Entry<String, BaseType> entry : diff.changed().entrySet())
        {
            BaseType value = entry.getValue();

            if (value instanceof IntType || value instanceof LongType)
            {
                long previous = before.get(entry.getKey()) instanceof NumericType number ? number.longValue() : 0L;

                if (WorldTimeTrack.looksLikeOne(previous, ((NumericType) value).longValue(), worldTime))
                {
                    replay.markWorldTime(NbtTrackId.of(entry.getKey()));
                }
            }
        }

        BaseValue.edit(replay.properties, (properties) ->
        {
            for (Map.Entry<String, BaseType> entry : diff.changed().entrySet())
            {
                KeyframeChannel<Object> channel = properties.registerChannel(NbtTrackId.of(entry.getKey()), KeyframeFactories.NBT_VALUE);
                BaseType previous = before.get(entry.getKey());
                NbtTrackValue now = NbtTrackValue.of(entry.getValue());

                /* The track holds its first value from the start of the film: it starts with the one the key had, or with the key absent */
                if (channel.isEmpty() && tick > 0)
                {
                    TrackKeyframes.insert(channel, tick - 1, previous == null ? now.with(false) : NbtTrackValue.of(previous));
                }

                TrackKeyframes.insert(channel, tick, now);
            }

            for (String key : diff.removed())
            {
                KeyframeChannel<Object> channel = properties.registerChannel(NbtTrackId.of(key), KeyframeFactories.NBT_VALUE);
                NbtTrackValue last = NbtTrackValue.of(before.get(key));

                if (channel.isEmpty() && tick > 0)
                {
                    TrackKeyframes.insert(channel, tick - 1, last);
                }

                TrackKeyframes.insert(channel, tick, last.with(false));
            }
        });

        return true;
    }

    /** The keys that a property of the form covers go to that property, as the other properties of the capture do. */
    private static void writeProperties(Replay replay, State state, Entity entity, Map<String, BaseType> covered, Map<String, String> names, int tick)
    {
        for (Map.Entry<String, BaseType> entry : covered.entrySet())
        {
            String property = names.get(entry.getKey());
            Object value = MobNbtAliases.value(property, entry.getValue(), entity.getTicksRequiredToFreeze());

            if (value == null)
            {
                continue;
            }

            Object before = state.properties.put(property, value);

            if (before == null)
            {
                /* The first reading says nothing when the property already has that value */
                if (!value.equals(MobNbtAliases.defaultValue(property)))
                {
                    ReplayPropertyWriter.insert(replay, property, tick, value);
                }
            }
            else if (!before.equals(value))
            {
                ReplayPropertyWriter.insertBaseline(replay, property, tick, before);
                ReplayPropertyWriter.insert(replay, property, tick, value);
            }
        }
    }
}
