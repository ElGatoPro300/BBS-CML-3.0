package mchorse.bbs_mod.collab.commits;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Data-level structural diff between two serialized film snapshots ({@link MapType} trees).
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class FilmDiffBuilder
{
    public static final String CAMERA = "camera";
    public static final String REPLAYS = "replays";
    public static final String MARKERS = "markers";
    public static final String CATEGORIES = "replay_categories";
    public static final String ID = "id";
    public static final String KEYFRAMES = "keyframes";
    public static final String TRACKS = "tracks";
    public static final String CHANNEL = "channel";
    public static final String ACTIONS = "actions";
    public static final int MAX_ENTRIES = 4096;

    private final MapType stats = new MapType();
    private final ListType cameras = new ListType();
    private final ListType replays = new ListType();
    private final ListType film = new ListType();
    private final ListType markers = new ListType();
    private final ListType categories = new ListType();

    private int entries;
    private boolean truncated;

    public static MapType diff(MapType before, MapType after)
    {
        FilmDiffBuilder builder = new FilmDiffBuilder();

        builder.run(before == null ? new MapType() : before, after == null ? new MapType() : after);

        return builder.output();
    }

    private static String replayName(MapType replay)
    {
        String label = replay.getString("label", "");

        if (!label.isEmpty())
        {
            return label;
        }

        String form = replay.getMap("form").getString("form", "");

        return form.isEmpty() ? "-" : form;
    }

    private static String trackKey(MapType track)
    {
        return track.getString("kind") + "\u0000" + track.getString("form", "") + "\u0000"
            + track.getString("subject", "") + "\u0000" + track.getString("prop", "");
    }

    private static boolean isStructural(String key)
    {
        return key.equals(CAMERA) || key.equals(REPLAYS) || key.equals(MARKERS) || key.equals(CATEGORIES)
            || key.equals(ACTIONS) || key.equals(TRACKS) || key.equals(ID) || key.equals(KEYFRAMES);
    }

    private static String itemLabel(MapType item)
    {
        String title = item.getString("title", "");

        if (!title.isEmpty())
        {
            return title;
        }

        String name = item.getString("name", "");

        if (!name.isEmpty())
        {
            return name;
        }

        return item.getString("type", "?");
    }

    private FilmDiffBuilder()
    {}

    private void run(MapType before, MapType after)
    {
        this.diffCameras(before.getList(CAMERA), after.getList(CAMERA));
        this.diffReplays(before.getList(REPLAYS), after.getList(REPLAYS));
        this.diffGenericList(MARKERS, before.getList(MARKERS), after.getList(MARKERS), this.markers);
        this.diffGenericList(CATEGORIES, before.getList(CATEGORIES), after.getList(CATEGORIES), this.categories);
        this.diffScalars("", before, after, this.film, 0);
    }

    private MapType output()
    {
        MapType out = new MapType();

        out.putInt("v", 1);
        out.put("stats", this.stats);
        out.put("camera", this.cameras);
        out.put("replays", this.replays);
        out.put("film", this.film);
        out.put("markers", this.markers);
        out.put("categories", this.categories);
        out.putFloat("duration_before", this.stats.getFloat("duration_before", 0F));
        out.putFloat("duration_after", this.stats.getFloat("duration_after", 0F));

        if (this.truncated)
        {
            out.putBool("truncated", true);
        }

        return out;
    }

    private boolean room()
    {
        if (this.entries >= MAX_ENTRIES)
        {
            this.truncated = true;

            return false;
        }

        this.entries += 1;

        return true;
    }

    private void diffCameras(ListType before, ListType after)
    {
        this.stats.putFloat("duration_before", FilmDiffChannels.duration(before));
        this.stats.putFloat("duration_after", FilmDiffChannels.duration(after));

        List<MapType> oldClips = FilmClipMatcher.maps(before);
        List<MapType> newClips = FilmClipMatcher.maps(after);
        List<int[]> pairs = FilmClipMatcher.matchClips(oldClips, newClips);
        boolean[] usedOld = new boolean[oldClips.size()];
        boolean[] usedNew = new boolean[newClips.size()];

        for (int[] pair : pairs)
        {
            usedOld[pair[0]] = true;
            usedNew[pair[1]] = true;
        }

        for (int i = 0; i < oldClips.size(); i++)
        {
            if (!usedOld[i] && this.room())
            {
                this.cameras.add(this.clipEntry(oldClips.get(i), null, true));
                FilmDiffChannels.count(this.stats, "clips", "removed");
            }
        }

        for (int j = 0; j < newClips.size(); j++)
        {
            if (!usedNew[j] && this.room())
            {
                this.cameras.add(this.clipEntry(newClips.get(j), null, false));
                FilmDiffChannels.count(this.stats, "clips", "added");
            }
        }

        for (int[] pair : pairs)
        {
            if (!this.room())
            {
                break;
            }

            MapType entry = this.clipEntry(newClips.get(pair[1]), oldClips.get(pair[0]), false);

            if (entry.has("fields") || entry.has("channels") || entry.has("moved"))
            {
                this.cameras.add(entry);
                FilmDiffChannels.count(this.stats, "clips", "modified");
            }
        }
    }

    private MapType clipEntry(MapType clip, MapType old, boolean removed)
    {
        MapType entry = new MapType();

        entry.putString("op", removed ? "remove" : old == null ? "add" : "modify");
        entry.putString("type", clip.getString("type"));
        entry.putString("title", clip.getString("title"));
        entry.putInt("layer", clip.getInt("layer"));
        entry.putFloat("tick", clip.getFloat("tick"));
        entry.putFloat("duration", clip.getFloat("duration"));

        if (old == null)
        {
            return entry;
        }

        MapType moved = new MapType();

        if (Math.abs(old.getFloat("tick") - clip.getFloat("tick")) > 0.0001F)
        {
            moved.putFloat("tick_before", old.getFloat("tick"));
            moved.putFloat("tick_after", clip.getFloat("tick"));
        }

        if (old.getInt("layer") != clip.getInt("layer"))
        {
            moved.putInt("layer_before", old.getInt("layer"));
            moved.putInt("layer_after", clip.getInt("layer"));
        }

        if (!moved.isEmpty())
        {
            entry.put("moved", moved);
        }

        if (!old.getString("title").equals(clip.getString("title")))
        {
            entry.putString("title_before", old.getString("title"));
        }

        ListType fields = new ListType();
        MapType channels = new MapType();
        MapType keyframes = new MapType();
        int[] counter = new int[4];

        this.diffScalars("", old, clip, fields, 1);
        FilmDiffChannels.diffChannels(old, clip, channels, counter);

        if (!channels.isEmpty())
        {
            entry.put("channels", channels);
        }

        if (counter[0] + counter[1] + counter[2] > 0)
        {
            FilmDiffChannels.putCounter(keyframes, counter);
            entry.put("keyframes", keyframes);
            this.addKeyframeStats(counter);
        }

        if (!fields.isEmpty())
        {
            entry.put("fields", fields);
        }

        return entry;
    }

    private void diffReplays(ListType before, ListType after)
    {
        List<MapType> oldReplays = FilmClipMatcher.maps(before);
        List<MapType> newReplays = FilmClipMatcher.maps(after);
        Map<String, MapType> byId = new LinkedHashMap<>();

        for (MapType replay : newReplays)
        {
            byId.put(replay.getString(ID), replay);
        }

        List<String> seen = new ArrayList<>();

        for (MapType old : oldReplays)
        {
            String id = old.getString(ID);
            seen.add(id);

            MapType now = byId.get(id);

            if (now == null)
            {
                if (this.room())
                {
                    this.replays.add(this.replayEntry(old, null));
                    FilmDiffChannels.count(this.stats, "replays", "removed");
                }
            }
            else if (this.room())
            {
                this.replays.add(this.replayEntry(now, old));
                FilmDiffChannels.count(this.stats, "replays", "modified");
            }
        }

        for (MapType now : newReplays)
        {
            if (!seen.contains(now.getString(ID)) && this.room())
            {
                this.replays.add(this.replayEntry(now, null));
                FilmDiffChannels.count(this.stats, "replays", "added");
            }
        }
    }

    private MapType replayEntry(MapType now, MapType old)
    {
        MapType entry = new MapType();

        entry.putString("id", now.getString(ID));
        entry.putString("op", old == null ? "add" : "modify");
        entry.putString("name", replayName(now));

        MapType form = now.getMap("form");
        String formId = form.getString("id", now.getString("form", ""));

        entry.putString("form", formId);

        if (old == null)
        {
            return entry;
        }

        String oldName = replayName(old);

        if (!oldName.equals(entry.getString("name")))
        {
            entry.putString("name_before", oldName);
        }

        MapType oldForm = old.getMap("form");
        String oldFormId = oldForm.getString("id", old.getString("form", ""));

        if (!oldFormId.equals(formId))
        {
            entry.putString("form_before", oldFormId);
        }

        ListType fields = new ListType();

        this.diffScalars("", old, now, fields, 1);

        if (!fields.isEmpty())
        {
            entry.put("fields", fields);
        }

        MapType channels = new MapType();
        MapType keyframes = new MapType();
        int[] counter = new int[4];

        FilmDiffChannels.diffChannels(old.getMap(KEYFRAMES), now.getMap(KEYFRAMES), channels, counter);

        if (!channels.isEmpty())
        {
            entry.put("keyframe_channels", channels);
            FilmDiffChannels.putCounter(keyframes, counter);
            entry.put("keyframes", keyframes);
            this.addKeyframeStats(counter);
        }

        this.diffTracks(old.getMap("properties").getList(TRACKS), now.getMap("properties").getList(TRACKS), entry);
        this.diffActions(old.getList(ACTIONS), now.getList(ACTIONS), entry);

        return entry;
    }

    private void diffTracks(ListType before, ListType after, MapType replayEntry)
    {
        List<MapType> oldTracks = FilmClipMatcher.maps(before);
        List<MapType> newTracks = FilmClipMatcher.maps(after);
        Map<String, MapType> oldByKey = new LinkedHashMap<>();

        for (MapType track : oldTracks)
        {
            oldByKey.put(trackKey(track), track);
        }

        List<String> seen = new ArrayList<>();
        ListType tracks = new ListType();

        for (MapType track : newTracks)
        {
            String key = trackKey(track);

            seen.add(key);

            MapType old = oldByKey.get(key);
            MapType channels = new MapType();
            MapType keyframes = new MapType();
            int[] counter = new int[4];

            FilmDiffChannels.diffChannels(old == null ? new MapType() : old.getMap(CHANNEL), track.getMap(CHANNEL), channels, counter);

            if (old != null && channels.isEmpty())
            {
                continue;
            }

            MapType entry = new MapType();

            entry.putString("op", old == null ? "add" : "modify");
            entry.putString("kind", track.getString("kind"));
            entry.putString("form", track.getString("form", ""));
            entry.putString("subject", track.getString("subject", ""));
            entry.putString("prop", track.getString("prop", ""));
            FilmDiffChannels.putCounter(keyframes, counter);
            entry.put("keyframes", keyframes);

            if (!channels.isEmpty())
            {
                entry.put("channels", channels);
                entry.putFloat("from", FilmDiffChannels.rangeFrom(track.getMap(CHANNEL)));
                entry.putFloat("to", FilmDiffChannels.rangeTo(track.getMap(CHANNEL)));
            }

            tracks.add(entry);
            FilmDiffChannels.count(this.stats, "tracks", old == null ? "added" : "modified");
            this.addKeyframeStats(counter);
        }

        for (MapType track : oldTracks)
        {
            if (seen.contains(trackKey(track)))
            {
                continue;
            }

            MapType entry = new MapType();

            entry.putString("op", "remove");
            entry.putString("kind", track.getString("kind"));
            entry.putString("form", track.getString("form", ""));
            entry.putString("subject", track.getString("subject", ""));
            entry.putString("prop", track.getString("prop", ""));
            tracks.add(entry);
            FilmDiffChannels.count(this.stats, "tracks", "removed");
        }

        if (!tracks.isEmpty())
        {
            replayEntry.put("tracks", tracks);
        }
    }

    private void diffActions(ListType before, ListType after, MapType replayEntry)
    {
        List<MapType> oldClips = FilmClipMatcher.maps(before);
        List<MapType> newClips = FilmClipMatcher.maps(after);
        List<int[]> pairs = FilmClipMatcher.matchClips(oldClips, newClips);
        ListType actions = new ListType();
        boolean[] usedOld = new boolean[oldClips.size()];
        boolean[] usedNew = new boolean[newClips.size()];

        for (int[] pair : pairs)
        {
            usedOld[pair[0]] = true;
            usedNew[pair[1]] = true;

            MapType entry = this.clipEntry(newClips.get(pair[1]), oldClips.get(pair[0]), false);

            if (entry.has("fields") || entry.has("channels") || entry.has("moved") || entry.has("title_before"))
            {
                actions.add(entry);
            }
        }

        for (int i = 0; i < oldClips.size(); i++)
        {
            if (!usedOld[i])
            {
                actions.add(this.clipEntry(oldClips.get(i), null, true));
                FilmDiffChannels.count(this.stats, "actions", "removed");
            }
        }

        for (int j = 0; j < newClips.size(); j++)
        {
            if (!usedNew[j])
            {
                actions.add(this.clipEntry(newClips.get(j), null, false));
                FilmDiffChannels.count(this.stats, "actions", "added");
            }
        }

        if (!actions.isEmpty())
        {
            replayEntry.put("actions", actions);
        }
    }

    private void diffScalars(String prefix, MapType before, MapType after, ListType out, int depth)
    {
        for (String key : FilmDiffChannels.union(before, after))
        {
            if (isStructural(key))
            {
                continue;
            }

            BaseType a = before.get(key);
            BaseType b = after.get(key);

            if ((a != null && a.isMap() && a.asMap().has(KEYFRAMES)) || (b != null && b.isMap() && b.asMap().has(KEYFRAMES)))
            {
                continue;
            }

            if (a != null && b != null && Objects.equals(a, b))
            {
                continue;
            }

            if (a != null && a.isMap() && b != null && b.isMap() && depth > 0 && out != null)
            {
                this.diffScalars(prefix.isEmpty() ? key : prefix + "." + key, a.asMap(), b.asMap(), out, depth - 1);

                continue;
            }

            if (a != null && a.isList() && b != null && b.isList())
            {
                continue;
            }

            if (out == null || !this.room())
            {
                continue;
            }

            MapType change = new MapType();

            change.putString("k", prefix.isEmpty() ? key : prefix + "." + key);
            change.putString("old", FilmDiffChannels.describe(a));
            change.putString("new", FilmDiffChannels.describe(b));
            out.add(change);
        }
    }

    private void diffGenericList(String field, ListType before, ListType after, ListType out)
    {
        List<MapType> oldItems = FilmClipMatcher.maps(before);
        List<MapType> newItems = FilmClipMatcher.maps(after);

        if (oldItems.isEmpty() && newItems.isEmpty())
        {
            return;
        }

        List<int[]> pairs = FilmClipMatcher.matchClips(oldItems, newItems);
        boolean[] usedOld = new boolean[oldItems.size()];
        boolean[] usedNew = new boolean[newItems.size()];

        for (int[] pair : pairs)
        {
            usedOld[pair[0]] = true;
            usedNew[pair[1]] = true;

            MapType a = oldItems.get(pair[0]);
            MapType b = newItems.get(pair[1]);

            if (!Objects.equals(a, b) && this.room())
            {
                this.addGenericEntry(out, field, "modify", "modified", itemLabel(b));
            }
        }

        for (int i = 0; i < oldItems.size(); i++)
        {
            if (!usedOld[i] && this.room())
            {
                this.addGenericEntry(out, field, "remove", "removed", itemLabel(oldItems.get(i)));
            }
        }

        for (int j = 0; j < newItems.size(); j++)
        {
            if (!usedNew[j] && this.room())
            {
                this.addGenericEntry(out, field, "add", "added", itemLabel(newItems.get(j)));
            }
        }
    }

    private void addGenericEntry(ListType out, String field, String op, String action, String label)
    {
        MapType entry = new MapType();

        entry.putString("op", op);
        entry.putString("label", label);
        out.add(entry);
        FilmDiffChannels.count(this.stats, field, action);
    }

    private void addKeyframeStats(int[] counter)
    {
        this.stats.putInt("kf_added", this.stats.getInt("kf_added") + counter[0]);
        this.stats.putInt("kf_removed", this.stats.getInt("kf_removed") + counter[1]);
        this.stats.putInt("kf_modified", this.stats.getInt("kf_modified") + counter[2]);
    }
}
