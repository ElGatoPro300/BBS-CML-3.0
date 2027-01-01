package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.film.capture.nbt.NbtTrackId;
import mchorse.bbs_mod.film.capture.nbt.WorldTimeTrack;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.MobFormRenderer;
import mchorse.bbs_mod.forms.renderers.mob.MobDataEntries;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Records the entries of the data tracker of a mob that its NBT does not say: a mob of a mod that shows a chest by a
 * boolean that it never writes to its NBT. An entry becomes a track ({@code mob_data/<name>}) only when it changes
 * on a tick where no track of the NBT changed, so what an NBT key already holds is not recorded twice. As with the
 * NBT tracks, an entry gets its track the first time it changes, holding the value it had before.
 */
final class MobDataCapture
{
    private MobDataCapture()
    {}

    /** The value of each entry of the mob at this tick, by the name of its track. */
    static Map<String, Object> read(Entity entity, List<MobDataEntries.Entry> entries)
    {
        Map<String, Object> values = new HashMap<>();

        for (MobDataEntries.Entry entry : entries)
        {
            Object value = entry.read(entity.getEntityData());

            if (value != null)
            {
                values.put(entry.name(), value);
            }
        }

        return values;
    }

    /**
     * At the first reading, writes the entries that do not hold what a new mob with the look of the form holds (a chest
     * that was on a mob before the take): the NBT of the look does not say them, so the playback would show them off.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static void writeInitial(Replay replay, List<MobDataEntries.Entry> entries, Map<String, Object> now, int tick, Set<String> excluded)
    {
        if (!(replay.form.get() instanceof MobForm form))
        {
            return;
        }

        MobForm probe = new MobForm();

        probe.mobID.set(form.mobID.get());
        probe.mobNBT.set(form.mobNBT.getOriginalValue());

        Entity fresh = MobFormRenderer.createEntity(probe);

        if (fresh == null)
        {
            return;
        }

        Map<String, Object> defaults = read(fresh, entries);

        BaseValue.edit(replay.properties, (properties) ->
        {
            for (MobDataEntries.Entry entry : entries)
            {
                String id = NbtTrackId.ofData(entry.name());
                Object value = now.get(entry.name());

                if (value == null || excluded.contains(id) || MobDataEntries.same(defaults.get(entry.name()), value))
                {
                    continue;
                }

                TrackKeyframes.insert(properties.registerChannel(id, entry.factory()), tick, copy(value));
            }
        });
    }

    /** The names of the entries that hold another value than before; nothing when there was no reading before. */
    static List<String> changed(Map<String, Object> before, Map<String, Object> now)
    {
        List<String> names = new ArrayList<>();

        if (before != null)
        {
            for (Map.Entry<String, Object> entry : now.entrySet())
            {
                if (before.containsKey(entry.getKey()) && !MobDataEntries.same(before.get(entry.getKey()), entry.getValue()))
                {
                    names.add(entry.getKey());
                }
            }
        }

        return names;
    }

    /** Writes the entries that changed; the ones on the excluded list ({@code mob_data/<name>}) are left out. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static void write(Replay replay, List<MobDataEntries.Entry> entries, Map<String, Object> before, Map<String, Object> now, List<String> names, int tick, Set<String> excluded, long worldTime)
    {
        for (String name : names)
        {
            Object value = now.get(name);

            if ((value instanceof Integer || value instanceof Long) && !excluded.contains(NbtTrackId.ofData(name))
                && WorldTimeTrack.looksLikeOne(((Number) before.get(name)).longValue(), ((Number) value).longValue(), worldTime))
            {
                replay.markWorldTime(NbtTrackId.ofData(name));
            }
        }

        BaseValue.edit(replay.properties, (properties) ->
        {
            for (MobDataEntries.Entry entry : entries)
            {
                String id = NbtTrackId.ofData(entry.name());

                if (!names.contains(entry.name()) || excluded.contains(id))
                {
                    continue;
                }

                KeyframeChannel<Object> channel = properties.registerChannel(id, entry.factory());
                Object previous = before.get(entry.name());

                /* The track holds its first value from the start of the film: it starts with the one the entry had */
                if (channel.isEmpty() && previous != null && tick > 0)
                {
                    TrackKeyframes.insert(channel, tick - 1, copy(previous));
                }

                TrackKeyframes.insert(channel, tick, copy(now.get(entry.name())));
            }
        });
    }

    private static Object copy(Object value)
    {
        return value instanceof ItemStack stack ? stack.copy() : value;
    }
}
