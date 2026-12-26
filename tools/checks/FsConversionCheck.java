import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.FilmDetector;
import mchorse.bbs_mod.film.converter.domain.fs.FsFilmConverter;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Transform;

/** Checks how a film of BBS FS reaches 3.0: ids into positions, the track list into the map of keys, folders into groups. */
public final class FsConversionCheck
{
    private static final String HERO = "aaaaaaa1";
    private static final String GUARD = "bbbbbbb2";
    private static final String ARM = "ccccccc3";
    private static final String HAND = "ddddddd4";
    private static final String GONE = "eeeeeee5";

    private static int failures;

    public static void main(String[] args)
    {
        KeyframeFactories.setup();
        detection();
        structure();
        oldFormat();
        targets();
        hotbar();
        states();

        if (failures > 0)
        {
            throw new IllegalStateException(failures + " check(s) failed");
        }

        System.out.println("FsConversionCheck passed");
    }

    private static void detection()
    {
        MapType versioned = film();
        MapType ids = film();
        MapType other = film();

        versioned.putInt("bbs_version", 2);
        ids.getList("replays").add(replay(HERO));
        other.putInt("bbs_format", 1);

        expect("a versioned film is FS", FilmDetector.detect(versioned) == FilmDetector.Kind.FS);
        expect("a film with ids is FS", FilmDetector.detect(ids) == FilmDetector.Kind.FS);
        expect("a BBS 2 film is not", FilmDetector.detect(other) == FilmDetector.Kind.INVALID);
        expect("a film with no marks is not", FilmDetector.detect(film()) == FilmDetector.Kind.AMBIGUOUS);
    }

    private static void structure()
    {
        MapType film = film();
        MapType guard = replay(GUARD);
        MapType hero = hero();
        MapType before;
        ListType folders = new ListType();
        MigrationContext context = new MigrationContext();

        film.putInt("bbs_version", 2);
        folders.addString("Empty");
        guard.putString("category", "Crowd/Guards");
        film.getList("replays").add(guard);
        film.getList("replays").add(hero);
        film.put("replay_categories", folders);
        before = film.copy().asMap();

        MapType result = new FsFilmConverter().convert(film, context);
        ListType replays = result.getList("replays");
        MapType converted = replays.getMap(3);
        MapType properties = converted.getMap("properties");

        expect("the source is not changed", film.equals(before));
        expect("the result is a film of 3.0", FilmDetector.detect(result) == FilmDetector.Kind.MODERN);
        expect("folders become groups before their first replay", replays.size() == 5 && replays.getMap(0).getBool("is_group") && replays.getMap(1).getString("label").equals("Guards"));
        expect("a nested folder keeps its parent", replays.getMap(1).getString("group").equals(replays.getMap(0).getString("uid")));
        expect("a member holds the path of its groups", replays.getMap(2).getString("group").equals(replays.getMap(0).getString("uid") + "/" + replays.getMap(1).getString("uid")));
        expect("an empty folder is kept", replays.getMap(4).getString("label").equals("Empty"));
        expect("the id becomes the uid", converted.getString("uid").equals(HERO) && !converted.has("id"));
        expect("a property track keeps its name", properties.has("pose"));
        expect("a bone track gets its key", properties.has("pose.bones.head"));
        expect("a track of a nested part goes by position", properties.has("1/0/pose.bones.finger"));
        expect("a track of a missing part is reported", properties.size() == 3 && reported(context, "missing_target"));
        expect("an unknown track is reported", reported(context, "unsupported_type"));
        expect("a bone path goes by position", converted.getString("axes_preview_bone").equals("1/0/finger"));
        expect("the id of a part becomes its uid", converted.getMap("form").getList("parts").getMap(1).getString("uid").equals(ARM));
        expect("the tracks of a state go by position", converted.getMap("form").getList("states").getMap(0).getMap("properties").has("1/visible"));
        expect("a neutral field is not reported", !reported(context, "archived_field", "pickable"));
        expect("a changed one is", reported(context, "archived_field", "render_last"));
    }

    /** The first versions addressed by position and wrote the tracks as a map. */
    private static void oldFormat()
    {
        MapType film = film();
        MapType replay = replay("");
        MapType properties = new MapType();
        MigrationContext context = new MigrationContext();

        film.putInt("bbs_version", 1);
        properties.put("pose.bones.head", channel("pose_transform"));
        properties.put("0/pose.bones.a.b", channel("pose_transform"));
        replay.getMap("form").put("parts", parts(part("", form())));
        replay.put("properties", properties);
        film.getList("replays").add(replay);

        MapType result = new FsFilmConverter().convert(film, context).getList("replays").getMap(0).getMap("properties");

        expect("the keys of the old map stay", result.size() == 2 && result.has("pose.bones.head") && result.has("0/pose.bones.a.b"));
        expect("nothing is reported", context.getIssues().isEmpty());
    }

    /** Anchors and camera clips point at a replay by id, and an anchor chooses what it inherits. */
    private static void targets()
    {
        MapType film = film();
        MapType hero = replay(HERO);
        MapType guard = replay(GUARD);
        MapType anchors = channel("anchor");
        MapType tracks = tracks(track("property", "", "anchor"));
        MapType clip = new MapType();
        MapType lost = new MapType();
        MigrationContext context = new MigrationContext();

        hero.getMap("form").put("parts", parts(part(ARM, form())));
        anchors.put("keyframes", keys(anchor(HERO, true, true, true), anchor(HERO, true, true, false), anchor(HERO, true, false, false),
            anchor(HERO, false, false, false), anchor("", true, true, true)));
        tracks.getList("tracks").getMap(0).put("channel", anchors);
        guard.put("properties", tracks);
        clip.putString("type", "bbs:tracker");
        clip.putString("selector", GUARD);
        clip.putString("group", "head");
        lost.putString("type", "bbs:look");
        lost.putString("selector", GONE);
        film.putInt("bbs_version", 2);
        film.getList("camera").add(clip);
        film.getList("camera").add(lost);
        film.getList("replays").add(hero);
        film.getList("replays").add(guard);

        MapType result = new FsFilmConverter().convert(film, context);
        ListType keys = result.getList("replays").getMap(1).getMap("properties").getMap("anchor").getList("keyframes");

        expect("an anchor goes by position", keys.getMap(0).getMap("value").getInt("actor") == 0);
        expect("the bone of a part goes by position", keys.getMap(0).getMap("value").getString("attachment").equals("0/hand"));
        expect("everything is inherited", follows(keys, 0, false, false));
        expect("all but the scale", follows(keys, 1, false, true));
        expect("only the position", follows(keys, 2, true, false));
        expect("nothing inherited is not anchored", keys.getMap(3).getMap("value").getInt("actor") == -1);
        expect("no target is no target", keys.getMap(4).getMap("value").getInt("actor") == -1);
        expect("the transform becomes the offset", keys.getMap(0).getMap("value").getList("offset").getFloat(12) == 2F);
        expect("a clip follows by position", result.getList("camera").getMap(0).getInt("selector") == 1);
        expect("and keeps the bone", result.getList("camera").getMap(0).getString("group").equals("head"));
        expect("a missing replay is reported", result.getList("camera").getMap(1).getInt("selector") == -1 && reported(context, "missing_target", "selector"));
        expect("an exact anchor is not", !reported(context, "approximation"));
    }

    private static void hotbar()
    {
        MapType keyframes = new MapType();
        MigrationContext context = new MigrationContext();

        keyframes.put("item_slot_0", values("item_stack", item("stone")));
        keyframes.put("item_slot_1", values("item_stack", item("dirt")));
        keyframes.put("item_slot_2", values("item_stack", item("torch")));
        keyframes.put("selected_slot", values("integer", new IntType(0), new IntType(1), new IntType(5)));

        MapType result = entity(keyframes, new ListType(), context);
        ListType hand = result.getMap("item_main_hand").getList("keyframes");

        expect("the hand changes with the slot", hand.size() == 3 && hand.getMap(0).getMap("value").equals(item("stone")) && hand.getMap(1).getMap("value").equals(item("dirt")));
        expect("at the tick of the change", hand.getMap(1).getFloat("tick") == 10F);
        expect("an empty slot empties it", hand.getMap(2).getMap("value").isEmpty());
        expect("the slots are gone and the selection stays", !result.has("item_slot_0") && result.has("selected_slot"));
        expect("an item that is never held is reported", reported(context, "archived_field", "item_slot_2") && !reported(context, "archived_field", "item_slot_1"));
    }

    private static void states()
    {
        MapType still = new MapType();
        MapType keyframes = new MapType();
        MapType swipe = new MapType();
        ListType actions = new ListType();
        MigrationContext context = new MigrationContext();

        still.put("swimming", values("double", new DoubleType(0D)));
        expect("a replay without states gets no tracks", entity(still, actions, context).isEmpty());

        swipe.putString("type", "bbs:swipe");
        swipe.putInt("tick", 3);
        actions.add(swipe);
        keyframes.put("gliding", values("double", new DoubleType(0D), new DoubleType(1D)));
        keyframes.put("roll", values("double", new DoubleType(0D), new DoubleType(12D)));

        MapType result = entity(keyframes, actions, context);
        ListType pose = result.getMap("player_pose").getList("keyframes");

        expect("gliding becomes the pose of the elytra", pose.getMap(pose.size() - 1).getString("value").equals("FALL_FLYING"));
        expect("with its ticks", result.getMap("player_flight_ticks").getList("keyframes").getMap(result.getMap("player_flight_ticks").getList("keyframes").size() - 1).getInt("value") == 12);
        expect("and its own track", result.has("action_elytra") && result.has("action_riding"));
        expect("the swings go to their track", result.getMap("action_attack").getList("keyframes").size() == 3);
        expect("the old channels are gone", !result.has("gliding") && !result.has("roll"));
        expect("nothing of it is reported", context.getIssues().isEmpty());
    }

    private static MapType entity(MapType keyframes, ListType actions, MigrationContext context)
    {
        MapType film = film();
        MapType replay = replay(HERO);

        replay.put("keyframes", keyframes);
        replay.put("actions", actions);
        film.putInt("bbs_version", 2);
        film.getList("replays").add(replay);

        return new FsFilmConverter().convert(film, context).getList("replays").getMap(0).getMap("keyframes");
    }

    private static MapType anchor(String actor, boolean position, boolean rotation, boolean scale)
    {
        MapType anchor = new MapType();
        MapType transform = new MapType();

        new Transform().toData(transform);
        transform.put("t", vector(2F, 0F, 0F));
        anchor.putString("actor", actor);
        anchor.putString("attachment", actor.isEmpty() ? "" : ARM + "/hand");
        anchor.putBool("inheritPosition", position);
        anchor.putBool("inheritRotation", rotation);
        anchor.putBool("inheritScale", scale);
        anchor.put("transform", transform);

        return anchor;
    }

    private static ListType vector(float x, float y, float z)
    {
        ListType list = new ListType();

        list.addFloat(x);
        list.addFloat(y);
        list.addFloat(z);

        return list;
    }

    private static boolean follows(ListType keys, int index, boolean translate, boolean scale)
    {
        MapType anchor = keys.getMap(index).getMap("value");

        return anchor.getInt("actor") == 0 && anchor.getBool("translate") == translate && anchor.getBool("scale") == scale;
    }

    private static MapType item(String id)
    {
        MapType item = new MapType();

        item.putString("id", "minecraft:" + id);
        item.putInt("count", 1);

        return item;
    }

    private static MapType values(String type, BaseType... values)
    {
        MapType channel = channel(type);

        channel.put("keyframes", keys(values));

        return channel;
    }

    /** A keyframe every ten ticks. */
    private static ListType keys(BaseType... values)
    {
        ListType keys = new ListType();

        for (int i = 0; i < values.length; i++)
        {
            MapType key = new MapType();

            key.putFloat("tick", i * 10F);
            key.put("value", values[i]);
            keys.add(key);
        }

        return keys;
    }

    private static MapType hero()
    {
        MapType replay = replay(HERO);
        MapType form = replay.getMap("form");
        MapType arm = form();
        MapType state = new MapType();
        ListType tracks = new ListType();
        ListType states = new ListType();

        arm.put("parts", parts(part(HAND, form())));
        form.put("parts", parts(part(GUARD, form()), part(ARM, arm)));
        form.putBool("pickable", true);
        form.putBool("render_last", true);
        state.put("properties", tracks(track("property", ARM, "visible")));
        states.add(state);
        form.put("states", states);

        tracks.add(track("property", "", "pose"));
        tracks.add(track("bone", "", "head"));
        tracks.add(track("bone", ARM + "/" + HAND, "finger"));
        tracks.add(track("bone", ARM + "/" + GONE, "finger"));
        tracks.add(track("addon_kind", "", "thing"));
        replay.put("properties", tracks(tracks.elements.toArray(new BaseType[0])));
        replay.putString("axes_preview_bone", ARM + "/" + HAND + "/finger");

        return replay;
    }

    private static MapType film()
    {
        MapType film = new MapType();

        film.put("camera", new ListType());
        film.put("replays", new ListType());

        return film;
    }

    private static MapType replay(String id)
    {
        MapType replay = new MapType();

        if (!id.isEmpty())
        {
            replay.putString("id", id);
        }

        replay.put("form", form());

        return replay;
    }

    private static MapType form()
    {
        MapType form = new MapType();

        form.putString("id", "bbs:model");

        return form;
    }

    private static MapType part(String id, MapType form)
    {
        MapType part = new MapType();

        if (!id.isEmpty())
        {
            part.putString("id", id);
        }

        part.put("form", form);

        return part;
    }

    private static ListType parts(MapType... parts)
    {
        ListType list = new ListType();

        for (MapType part : parts)
        {
            list.add(part);
        }

        return list;
    }

    private static MapType tracks(BaseType... tracks)
    {
        MapType properties = new MapType();
        ListType list = new ListType();

        for (BaseType track : tracks)
        {
            list.add(track);
        }

        properties.put("tracks", list);

        return properties;
    }

    private static MapType track(String kind, String form, String subject)
    {
        MapType track = new MapType();

        track.putString("kind", kind);
        track.putString("form", form);
        track.putString("subject", subject);
        track.put("channel", channel("pose_transform"));

        return track;
    }

    private static MapType channel(String type)
    {
        MapType channel = new MapType();
        MapType key = new MapType();
        ListType keys = new ListType();

        key.putFloat("tick", 0F);
        key.put("value", new MapType());
        keys.add(key);
        channel.putString("type", type);
        channel.put("keyframes", keys);

        return channel;
    }

    private static boolean reported(MigrationContext context, String code)
    {
        return context.getIssues().stream().anyMatch((issue) -> issue.code().equals(code));
    }

    private static boolean reported(MigrationContext context, String code, String detail)
    {
        return context.getIssues().stream().anyMatch((issue) -> issue.code().equals(code) && issue.detail().equals(detail));
    }

    private static void expect(String name, boolean condition)
    {
        if (!condition)
        {
            failures += 1;
            System.err.println("FAILED: " + name);
        }
    }
}
