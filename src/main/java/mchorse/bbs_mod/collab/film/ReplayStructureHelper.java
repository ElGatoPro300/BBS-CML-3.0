package mchorse.bbs_mod.collab.film;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.factory.IFactory;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/**
 * Pure domain utilities for merging recorded/remote film data, preserving local untouched
 * keyframes and remapping replay indices across structural changes.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class ReplayStructureHelper
{
    public static void mergeFilms(Film stored, Film incoming, UnaryOperator<Form> formCopier)
    {
        mergeFilms(stored, incoming, formCopier, new MapType());
    }

    public static void mergeFilms(Film stored, Film incoming, UnaryOperator<Form> formCopier, MapType povBaseline)
    {
        if (stored == null || incoming == null)
        {
            return;
        }

        List<Replay> storedReplays = stored.replays.getList();
        List<Replay> incomingReplays = incoming.replays.getList();

        for (int i = 0; i < incomingReplays.size(); i++)
        {
            Replay incomingReplay = incomingReplays.get(i);

            if (i >= storedReplays.size())
            {
                stored.replays.add(incomingReplay);

                continue;
            }

            Replay storedReplay = storedReplays.get(i);

            CollabPovMerge.apply(storedReplay.pov, incomingReplay.pov.toData().asMap(), povBaseline.get(String.valueOf(i)));

            for (KeyframeChannel<?> channel : incomingReplay.keyframes.getChannels())
            {
                BaseValue storedVal = storedReplay.keyframes.get(channel.getId());

                if (storedVal instanceof KeyframeChannel<?> storedCh && channel.getKeyframes().size() > storedCh.getKeyframes().size())
                {
                    storedCh.fromData(channel.toData());
                }
            }

            for (Map.Entry<String, KeyframeChannel> entry : incomingReplay.properties.properties.entrySet())
            {
                KeyframeChannel<?> inCh = entry.getValue();
                KeyframeChannel<?> storedCh = storedReplay.properties.properties.get(entry.getKey());

                if (storedCh == null)
                {
                    storedReplay.properties.properties.put(entry.getKey(), inCh);
                    storedReplay.properties.add(inCh);

                    continue;
                }

                if (inCh.getKeyframes().size() > storedCh.getKeyframes().size())
                {
                    storedCh.fromData(inCh.toData());
                }
            }

            if (incomingReplay.form.get() != null && formCopier != null)
            {
                storedReplay.form.set(formCopier.apply(incomingReplay.form.get()));
            }
        }
    }

    public static void mergeReplayData(Replay replay, MapType data, IFactory<Clip, ?> actionFactory, Predicate<Clip> stripPredicate)
    {
        if (replay == null || data == null)
        {
            return;
        }

        if (data.get("pov") instanceof MapType pov)
        {
            CollabPovMerge.apply(replay.pov, pov, data.get(CollabPovMerge.BASE_KEY));
        }

        if (data.has("keyframes"))
        {
            mergeReplayKeyframes(replay.keyframes, data.get("keyframes"));
        }

        if (data.has("properties"))
        {
            mergeFormProperties(replay.properties, data.get("properties"));
        }

        if (data.has("actions") && actionFactory != null)
        {
            mergeActions(replay.actions, data.get("actions"), actionFactory, stripPredicate);
        }
    }

    public static void mergeReplayKeyframes(ReplayKeyframes target, BaseType incomingData)
    {
        if (target == null || incomingData == null || !incomingData.isMap())
        {
            return;
        }

        ReplayKeyframes incoming = new ReplayKeyframes("keyframes");

        incoming.fromData(incomingData);
        target.copyOver(incoming, 0);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void mergeFormProperties(FormProperties target, BaseType incomingData)
    {
        if (target == null || incomingData == null || !incomingData.isMap())
        {
            return;
        }

        FormProperties incoming = new FormProperties("properties");

        incoming.fromData(incomingData);

        for (KeyframeChannel inChannel : incoming.properties.values())
        {
            if (inChannel.isEmpty())
            {
                continue;
            }

            String trackId = inChannel.getId();

            if (trackId == null)
            {
                continue;
            }

            KeyframeChannel existing = target.properties.get(trackId);

            if (existing == null || existing.getFactory() != inChannel.getFactory())
            {
                if (existing != null)
                {
                    target.properties.remove(trackId);
                    target.remove(existing);
                }

                KeyframeChannel created = new KeyframeChannel(trackId, inChannel.getFactory());

                created.copyKeyframes(inChannel);
                target.properties.put(trackId, created);
                target.add(created);

                continue;
            }

            existing.copyOver(inChannel, 0);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void mergeActions(Clips target, BaseType incomingData, IFactory<Clip, ?> actionFactory, Predicate<Clip> stripPredicate)
    {
        if (target == null || incomingData == null || !incomingData.isList() || actionFactory == null)
        {
            return;
        }

        Clips incoming = new Clips("actions", (IFactory) actionFactory);

        incoming.fromData(incomingData);

        if (stripPredicate != null)
        {
            stripClipsMatching(incoming, stripPredicate);
        }

        target.copyOver(incoming, 0);
    }

    public static void stripClipsMatching(Clips clips, Predicate<Clip> predicate)
    {
        if (clips == null || predicate == null)
        {
            return;
        }

        List<Clip> list = clips.get();

        for (int i = list.size() - 1; i >= 0; i--)
        {
            if (predicate.test(list.get(i)))
            {
                clips.remove(list.get(i));
            }
        }
    }

    public static void remapReplaySelections(Film oldFilm, Film newFilm, Map<UUID, Integer> replaySelections)
    {
        if (oldFilm == null || newFilm == null || replaySelections == null || replaySelections.isEmpty())
        {
            return;
        }

        List<Replay> oldList = oldFilm.replays.getList();
        List<Replay> newList = newFilm.replays.getList();

        for (Map.Entry<UUID, Integer> entry : replaySelections.entrySet())
        {
            int oldIdx = entry.getValue();

            if (oldIdx < 0 || oldIdx >= oldList.size())
            {
                continue;
            }

            Replay selected = oldList.get(oldIdx);
            int directIdx = newList.indexOf(selected);

            if (directIdx >= 0)
            {
                entry.setValue(directIdx);

                continue;
            }

            int matched = findMatchingReplayIndex(selected, newList, oldIdx);

            if (matched >= 0)
            {
                entry.setValue(matched);
            }
        }
    }

    public static int findMatchingReplayIndex(Replay candidate, List<Replay> targetList)
    {
        return findMatchingReplayIndex(candidate, targetList, -1);
    }

    /**
     * @param preferredIndex position the candidate had in its own list; it breaks the tie between replays that
     *                       look the same (several unnamed replays share their label and name tag)
     */
    public static int findMatchingReplayIndex(Replay candidate, List<Replay> targetList, int preferredIndex)
    {
        if (candidate == null || targetList == null || targetList.isEmpty())
        {
            return -1;
        }

        String stableId = candidate.stableId.get();

        if (stableId != null && !stableId.isEmpty())
        {
            for (int i = 0; i < targetList.size(); i++)
            {
                if (stableId.equals(targetList.get(i).stableId.get()))
                {
                    return i;
                }
            }
        }

        int identical = identityReplayIndex(candidate, targetList);

        if (identical >= 0)
        {
            return identical;
        }

        int first = -1;

        for (int i = 0; i < targetList.size(); i++)
        {
            Replay other = targetList.get(i);

            if (Objects.equals(candidate.label.get(), other.label.get())
                && Objects.equals(candidate.nameTag.get(), other.nameTag.get()))
            {
                if (i == preferredIndex)
                {
                    return i;
                }

                if (first < 0)
                {
                    first = i;
                }
            }
        }

        return first;
    }

    public static int identityReplayIndex(Replay candidate, List<Replay> list)
    {
        if (candidate == null || list == null)
        {
            return -1;
        }

        for (int i = 0; i < list.size(); i++)
        {
            if (list.get(i) == candidate)
            {
                return i;
            }
        }

        return -1;
    }

    public static MapType collectChangedChannels(ReplayKeyframes keyframes, BaseType baseline)
    {
        MapType changed = new MapType();
        MapType base = baseline != null && baseline.isMap() ? baseline.asMap() : new MapType();

        if (keyframes == null)
        {
            return changed;
        }

        for (KeyframeChannel<?> channel : keyframes.getChannels())
        {
            if (channel.isEmpty())
            {
                continue;
            }

            BaseType currentData = channel.toData();
            BaseType oldData = base.get(channel.getId());

            if (!Objects.equals(currentData, oldData))
            {
                changed.put(channel.getId(), currentData);
            }
        }

        return changed;
    }

    public static MapType collectChangedProperties(FormProperties properties, BaseType baseline)
    {
        MapType changed = new MapType();
        MapType base = baseline != null && baseline.isMap() ? baseline.asMap() : new MapType();

        if (properties == null)
        {
            return changed;
        }

        for (KeyframeChannel<?> channel : properties.properties.values())
        {
            if (channel.isEmpty())
            {
                continue;
            }

            BaseType currentData = channel.toData();
            BaseType oldData = base.get(channel.getId());

            if (!Objects.equals(currentData, oldData))
            {
                changed.put(channel.getId(), currentData);
            }
        }

        return changed;
    }

    private ReplayStructureHelper()
    {}
}
