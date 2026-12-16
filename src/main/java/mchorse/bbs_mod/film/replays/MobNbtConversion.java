package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.capture.MobNbtAliases;
import mchorse.bbs_mod.film.capture.nbt.FlatNbt;
import mchorse.bbs_mod.film.capture.nbt.NbtKeyRules;
import mchorse.bbs_mod.film.capture.nbt.NbtPaste;
import mchorse.bbs_mod.film.capture.nbt.NbtSampleTicks;
import mchorse.bbs_mod.film.capture.nbt.NbtTrackId;
import mchorse.bbs_mod.film.capture.nbt.NbtTrackValue;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.StringNbtReader;

import com.mojang.brigadier.StringReader;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;

/**
 * Turns the tracks of the NBT keys of a mob replay into the single {@code mobNbt} track of the old films and back. Both
 * change the replay as one step, leave the base NBT of the form and the data tracks as they are, and leave the keys of the
 * excluded list alone.
 */
public final class MobNbtConversion
{
    /** The id of the channel of the single NBT of a mob form. */
    public static final String SINGLE = "mobNbt";

    /** The ticks of freezing that make any mob fully frozen. */
    private static final int FREEZE_TICKS = 140;

    private MobNbtConversion()
    {}

    public static int countKeyTracks(Replay replay)
    {
        return keyTracks(replay).size();
    }

    public static boolean hasSingleTrack(Replay replay)
    {
        KeyframeChannel<?> channel = replay.properties.properties.get(SINGLE);

        return channel != null && !channel.isEmpty();
    }

    /** Makes the single track from the tracks of the keys, one keyframe wherever the whole NBT changes. */
    @SuppressWarnings("unchecked")
    public static void toSingle(Replay replay)
    {
        if (!(replay.form.get() instanceof MobForm form))
        {
            return;
        }

        Set<String> excluded = replay.excludedNbtKeys.get();
        List<KeyframeChannel> tracks = keyTracks(replay);
        List<KeyframeChannel> sampled = new ArrayList<>(tracks);

        if (hasSingleTrack(replay))
        {
            sampled.add(replay.properties.properties.get(SINGLE));
        }

        SortedSet<Float> ticks = NbtSampleTicks.of(sampled);

        /* With no track at all the single one starts with the base NBT */
        if (ticks.isEmpty())
        {
            ticks.add(0F);
        }

        Map<Float, String> listings = new LinkedHashMap<>();
        String previous = null;

        for (float tick : ticks)
        {
            NbtCompound compound = MobNbtSnapshot.of(replay, tick, (id) -> !id.equals(SINGLE) && !(NbtTrackId.isTrack(id) && !NbtKeyRules.isExcluded(NbtTrackId.flatKey(id), excluded)));
            String listing = compound.toString();

            if (!listing.equals(previous))
            {
                listings.put(tick, listing);
                previous = listing;
            }
        }

        BaseValue.edit(replay.properties, (properties) ->
        {
            properties.removeChannel(SINGLE);

            KeyframeChannel<String> single = properties.getOrCreate(form, SINGLE);

            if (single == null)
            {
                return;
            }

            listings.forEach((tick, listing) -> step(single, tick, listing));

            for (KeyframeChannel<?> track : tracks)
            {
                properties.removeChannel(track.getId());
            }
        });
    }

    /** Makes a track for each key that changes along the single track, keyframed where it changes, and empties the single track. */
    @SuppressWarnings("unchecked")
    public static void toMultiple(Replay replay)
    {
        if (!(replay.form.get() instanceof MobForm form) || !hasSingleTrack(replay))
        {
            return;
        }

        Set<String> excluded = replay.excludedNbtKeys.get();
        KeyframeChannel<String> single = replay.properties.properties.get(SINGLE);
        List<Keyframe<String>> keyframes = new ArrayList<>(single.getKeyframes());

        BaseValue.edit(replay.properties, (properties) ->
        {
            Map<String, BaseType> previous = flat(form.mobNBT.getOriginalValue());
            boolean first = true;

            for (Keyframe<String> keyframe : keyframes)
            {
                Map<String, BaseType> current = flat(keyframe.getValue());

                if (current == null || previous == null)
                {
                    continue;
                }

                write(properties, form, previous, current, excluded, keyframe.getTick(), first);
                previous = current;
                first = false;
            }

            properties.removeChannel(SINGLE);
        });
    }

    /** Writes what changes from {@code previous} to {@code current}; the first keyframe of the single track holds from the start. */
    private static void write(FormProperties properties, MobForm form, Map<String, BaseType> previous, Map<String, BaseType> current, Set<String> excluded, float tick, boolean first)
    {
        String mobId = form.mobID.get();
        NbtPaste plan = NbtPaste.plan(mobId, previous, current, excluded, false);

        for (Map.Entry<String, BaseType> entry : plan.tracks().entrySet())
        {
            NbtTrackValue value = NbtTrackValue.of(entry.getValue());
            BaseType before = previous.get(entry.getKey());

            MobNbtKeys.write(properties, entry.getKey(), value, tick, first ? null : before == null ? value.with(false) : NbtTrackValue.of(before), true);
        }

        for (Map.Entry<String, BaseType> entry : previous.entrySet())
        {
            if (current.containsKey(entry.getKey()) || NbtKeyRules.classify(mobId, entry.getKey(), excluded).kind() != NbtKeyRules.Kind.TRACK)
            {
                continue;
            }

            NbtTrackValue last = NbtTrackValue.of(entry.getValue());

            MobNbtKeys.write(properties, entry.getKey(), last.with(false), tick, first ? null : last, true);
        }

        for (Map.Entry<String, String> entry : plan.properties().entrySet())
        {
            Object value = MobNbtAliases.value(entry.getValue(), current.get(entry.getKey()), FREEZE_TICKS);
            KeyframeChannel<Object> channel = value == null ? null : properties.getOrCreate(form, entry.getValue());

            if (channel != null)
            {
                step(channel, tick, value);
            }
        }
    }

    private static <T> void step(KeyframeChannel<T> channel, float tick, T value)
    {
        int index = channel.insert(tick, value);

        channel.getKeyframes().get(index).getInterpolation().setInterp(Interpolations.CONST);
    }

    /** The flat keys of an NBT in text form, or {@code null} when it does not parse. */
    private static Map<String, BaseType> flat(String nbt)
    {
        try
        {
            NbtCompound compound = (new StringNbtReader(new StringReader(nbt.isEmpty() ? "{}" : nbt))).parseCompound();

            return DataStorageUtils.fromNbt(compound) instanceof MapType map ? FlatNbt.flatten(map) : null;
        }
        catch (Exception exception)
        {
            return null;
        }
    }

    private static List<KeyframeChannel> keyTracks(Replay replay)
    {
        List<KeyframeChannel> tracks = new ArrayList<>();

        for (Map.Entry<String, KeyframeChannel> entry : replay.properties.properties.entrySet())
        {
            if (NbtTrackId.isTrack(entry.getKey()) && !entry.getValue().isEmpty())
            {
                tracks.add(entry.getValue());
            }
        }

        return tracks;
    }
}
