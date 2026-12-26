import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.FilmDetector;
import mchorse.bbs_mod.film.converter.domain.fs.FsFilmConverter;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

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
        detection();
        structure();
        oldFormat();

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
