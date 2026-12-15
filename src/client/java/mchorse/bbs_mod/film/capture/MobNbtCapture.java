package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.NumericType;
import mchorse.bbs_mod.film.capture.nbt.FlatNbt;
import mchorse.bbs_mod.film.capture.nbt.FlatNbtDiff;
import mchorse.bbs_mod.film.capture.nbt.NbtKeyRules;
import mchorse.bbs_mod.film.capture.nbt.NbtKeyRules.Kind;
import mchorse.bbs_mod.film.capture.nbt.NbtKeyRules.Verdict;
import mchorse.bbs_mod.film.capture.nbt.NbtTrackId;
import mchorse.bbs_mod.film.capture.nbt.NbtValueKind;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.mixin.client.DataTrackerEntriesAccessor;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import net.minecraft.entity.Entity;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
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
        Object[] tracker = new Object[0];
        /** The tracked keys at the last reading; {@code null} before the first one. */
        Map<String, BaseType> flat;
        /** The last value written to each {@code mob_*} property that covers a key. */
        final Map<String, Object> properties = new HashMap<>();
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
        boolean changed = trackerChanged(state, entity);

        if (state.flat != null && !changed && tick % READ_INTERVAL != 0)
        {
            return;
        }

        MapType compound = read(entity);

        if (compound == null)
        {
            return;
        }

        String mobId = Registries.ENTITY_TYPE.getId(entity.getType()).toString();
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
            writeTracks(replay, state.flat, tracked, tick);
        }

        state.flat = tracked;

        writeProperties(replay, state, entity, covered, properties, tick);
    }

    void clear()
    {
        this.states.clear();
    }

    /** Whether any entry of the data tracker holds another value than at the last reading; keeps the new values. */
    private static boolean trackerChanged(State state, Entity entity)
    {
        DataTracker.Entry<?>[] entries = ((DataTrackerEntriesAccessor) entity.getDataTracker()).bbs$getEntries();
        boolean changed = state.tracker.length != entries.length;

        if (changed)
        {
            state.tracker = new Object[entries.length];
        }

        for (int i = 0; i < entries.length; i++)
        {
            Object value = entries[i] == null ? null : entries[i].get();

            if (!Objects.equals(value, state.tracker[i]))
            {
                state.tracker[i] = value;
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
            BaseType data = DataStorageUtils.fromNbt(entity.writeNbt(new NbtCompound()));

            return data instanceof MapType map ? map : null;
        }
        catch (RuntimeException exception)
        {
            return null;
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void writeTracks(Replay replay, Map<String, BaseType> before, Map<String, BaseType> after, int tick)
    {
        FlatNbtDiff diff = FlatNbtDiff.compare(before, after);

        if (diff.changed().isEmpty())
        {
            return;
        }

        BaseValue.edit(replay.properties, (properties) ->
        {
            for (Map.Entry<String, BaseType> entry : diff.changed().entrySet())
            {
                NbtValueKind kind = NbtValueKind.of(entry.getValue());
                KeyframeChannel<Object> channel = properties.registerChannel(NbtTrackId.of(entry.getKey(), kind), factoryOf(kind));
                BaseType previous = before.get(entry.getKey());

                /* The track holds its first value from the start of the film: it starts with the one the key had */
                if (channel.isEmpty() && previous != null && NbtValueKind.of(previous) == kind && tick > 0)
                {
                    insert(channel, tick - 1, NbtValueKind.toValue(previous), kind);
                }

                insert(channel, tick, NbtValueKind.toValue(entry.getValue()), kind);
            }
        });
    }

    /**
     * A state holds until the next keyframe, so no keyframe blends with another. The numbers that move smoothly
     * (float and double) are lines instead, and a value that goes on at the same step stretches the last line; the
     * integers and bytes are states (a flag, an id, a counter), so they are steps, until a counter that goes on at
     * a step of one becomes a line.
     */
    private static void insert(KeyframeChannel<Object> channel, float tick, Object value, NbtValueKind kind)
    {
        if (kind == NbtValueKind.FLOAT || kind == NbtValueKind.DOUBLE)
        {
            channel.insertLinear(tick, value);

            return;
        }

        /* An integer that goes on at a step of one is a counter: the same line, once the check says it gives back every tick */
        if (channel.canExtendLine(tick, value))
        {
            channel.extendLine(tick, value);

            return;
        }

        int index = channel.insert(tick, value);

        channel.getKeyframes().get(index).getInterpolation().setInterp(Interpolations.CONST);
    }

    private static IKeyframeFactory<?> factoryOf(NbtValueKind kind)
    {
        switch (kind)
        {
            case BYTE:
            case SHORT:
            case INT:
                return KeyframeFactories.INTEGER;
            case LONG:
                return KeyframeFactories.LONG;
            case FLOAT:
                return KeyframeFactories.FLOAT;
            case DOUBLE:
                return KeyframeFactories.DOUBLE;
            default:
                return KeyframeFactories.STRING;
        }
    }

    /** The keys that a property of the form covers go to that property, as the other properties of the capture do. */
    private static void writeProperties(Replay replay, State state, Entity entity, Map<String, BaseType> covered, Map<String, String> names, int tick)
    {
        for (Map.Entry<String, BaseType> entry : covered.entrySet())
        {
            String property = names.get(entry.getKey());
            Object value = propertyValue(property, entry.getValue(), entity);

            if (value == null)
            {
                continue;
            }

            Object before = state.properties.put(property, value);

            if (before == null)
            {
                /* The first reading says nothing when the property already has that value */
                if (!value.equals(propertyDefault(property)))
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

    /** The value of a {@code mob_*} property for the NBT value of the key that covers it, or {@code null}. */
    private static Object propertyValue(String property, BaseType value, Entity entity)
    {
        if (!(value instanceof NumericType number))
        {
            return null;
        }

        switch (property)
        {
            case "mob_charged":
                return number.boolValue();
            case "mob_hurt":
                return number.intValue() > 0;
            case "mob_frozen":
                return MathUtils.clamp(number.floatValue() / Math.max(1, entity.getMinFreezeDamageTicks()), 0F, 1F);
            case "mob_dye_color":
                return number.intValue() >= 0 && number.intValue() <= 15 ? number.intValue() : -1;
            default:
                return null;
        }
    }

    private static Object propertyDefault(String property)
    {
        switch (property)
        {
            case "mob_frozen":
                return 0F;
            case "mob_dye_color":
                return -1;
            default:
                return Boolean.FALSE;
        }
    }
}
