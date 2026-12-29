import mchorse.bbs_mod.camera.clips.misc.ImageClip;
import mchorse.bbs_mod.camera.clips.misc.SubtitleClip;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.FloatType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.film.converter.domain.FilmDetector;
import mchorse.bbs_mod.film.converter.domain.fs.FsFilmConverter;
import mchorse.bbs_mod.film.converter.domain.fs.FsTrackFlattener;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.ImageSizes;
import mchorse.bbs_mod.forms.forms.utils.ValueMaterials;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.material.MaterialModifier;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Matrix4f;

/** Checks how a film of BBS FS reaches 3.0: ids into positions, the track list into the map of keys, folders into groups. */
public final class FsConversionCheck
{
    private static final String HERO = "aaaaaaa1";
    private static final String GUARD = "bbbbbbb2";
    private static final String ARM = "ccccccc3";
    private static final String HAND = "ddddddd4";
    private static final String GONE = "eeeeeee5";

    private static final ImageSizes SIZES = (link) -> link.equals("assets:a.png") ? new int[] {960, 270} : null;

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
        overlays();
        types();
        constraints();
        materials();
        motion();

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
        expect("a BBS 2 film is BBS2", FilmDetector.detect(other) == FilmDetector.Kind.BBS2);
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
        film.put("markers", markers());
        guard.putString("category", "Crowd/Guards");
        film.getList("replays").add(guard);
        film.getList("replays").add(hero);
        film.put("replay_categories", folders);
        before = film.copy().asMap();

        MapType result = new FsFilmConverter(SIZES).convert(film, context);
        ListType replays = result.getList("replays");
        MapType converted = replays.getMap(3);
        MapType properties = converted.getMap("properties");

        expect("the source is not changed", film.equals(before));
        expect("the markers keep their tick, name and color", result.getList("markers").size() == 1
            && result.getList("markers").getMap(0).getInt("tick") == 40
            && result.getList("markers").getMap(0).getString("name").equals("Chorus")
            && result.getList("markers").getMap(0).getInt("color") == 0x123456);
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

        MapType result = new FsFilmConverter(SIZES).convert(film, context).getList("replays").getMap(0).getMap("properties");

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

        MapType result = new FsFilmConverter(SIZES).convert(film, context);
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
        keyframes.put("item_slot_1", values("item_stack", item("dirt"), item("dirt"), item("dirt"), item("dirt")));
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

    /** Subtitles and images, read back by the clips of 3.0. */
    private static void overlays()
    {
        MapType film = film();
        MapType text = new MapType();
        MapType picture = new MapType();
        MapType placement = new MapType();
        MigrationContext context = new MigrationContext();
        SubtitleClip subtitle = new SubtitleClip();
        ImageClip image = new ImageClip();

        placement.putFloat("offsetX", 100F);
        placement.putFloat("offsetY", -40F);
        placement.putFloat("scaleX", 2F);
        placement.putFloat("scaleY", 2F);
        placement.putFloat("windowY", 1F);
        text.putString("type", "bbs:subtitle");
        text.putString("title", "Hello");
        text.put("placement", placement.copy());
        text.putInt("lineHeight", 0);
        text.putInt("color", 0x80ff0000);
        text.putInt("background", 0xff000000);
        text.putString("font", "assets:fonts/My font.ttf");
        text.putInt("fontSize", 22);
        picture.putString("type", "bbs:image");
        picture.putString("texture", "assets:a.png");
        picture.put("placement", placement.copy());
        picture.putInt("color", 0x8000ff00);
        film.putInt("bbs_version", 2);
        film.getList("camera").add(text);
        film.getList("camera").add(picture);

        ListType camera = new FsFilmConverter(SIZES).convert(film, context).getList("camera");

        subtitle.fromData(camera.getMap(0));
        image.fromData(camera.getMap(1));

        expect("a subtitle keeps its text", subtitle.content.text.value.get().equals("Hello"));
        expect("its place is halved", subtitle.x.get() == 50 && subtitle.y.get() == -20 && subtitle.windowY.get() == 1F);
        expect("its font is the file and its size goes to the scale", subtitle.content.font.value.get().equals("My font") && subtitle.content.size.value.get() == 2D);
        expect("no line height is the one of the font", subtitle.content.lineHeight.value.get() == 6D);
        expect("its alpha fades the background", Math.abs(subtitle.content.background.value.get().a - 0.25F) < 0.01F);
        expect("an image takes the part of the frame its pixels took", image.uniform.width.get() == 100D && image.uniform.height.get() == 50D);
        expect("and its place, color and filter", image.uniform.x.get() == 50D && image.uniform.linear.get() && image.uniform.color.get().getARGBColor() == 0x8000ff00);
        expect("nothing of it is reported", context.getIssues().isEmpty());
    }

    private static void types()
    {
        MapType film = film();
        MapType replay = replay(HERO);
        MapType structure = replay.getMap("form");
        MapType video = form();
        MapType tracks = tracks(track("property", "", "transform"), track("property", ARM, "videoOffset"));
        MapType transform = new MapType();
        Transform before = new Transform();
        MigrationContext context = new MigrationContext();

        before.translate.set(1F, 2F, 3F);
        before.rotate.set(0.5F, 1F, 0F);
        before.scale.set(2F, 1F, 1F);
        before.toData(transform);
        structure.putString("id", "bbs:structure");
        structure.put("origin", vector(4F, 5F, 6F));
        structure.put("transform", transform);
        structure.put("parts", parts(part(ARM, video)));
        video.putString("id", "bbs:video");
        video.putString("video", "assets:video/a.mp4");
        video.putFloat("videoOffset", 1.5F);
        tracks.getList("tracks").getMap(0).put("channel", values("transform", transform.copy()));
        tracks.getList("tracks").getMap(1).put("channel", values("float", new FloatType(2F)));
        replay.put("properties", tracks);
        film.putInt("bbs_version", 2);
        film.getList("replays").add(replay);

        MapType result = new FsFilmConverter(SIZES).convert(film, context).getList("replays").getMap(0);
        MapType plane = result.getMap("form").getList("parts").getMap(0).getMap("form");
        Matrix4f expected = before.createMatrix().translate(-4F, -5F, -6F);

        expect("the origin becomes a pivot", moved(result.getMap("form").getMap("transform"), expected));
        expect("in the tracks too", moved(result.getMap("properties").getMap("transform").getList("keyframes").getMap(0).getMap("value"), expected));
        expect("a video form keeps its file", plane.getString("texture").equals("assets:video/a.mp4"));
        expect("its seconds become ticks", plane.getFloat("video_offset") == 30F);
        expect("in the tracks too", result.getMap("properties").getMap("0/video_offset").getList("keyframes").getMap(0).getFloat("value") == 40F);
    }

    /** Each bone had a track of its own; 3.0 has one for all of them. */
    private static void constraints()
    {
        MapType first = values("bone_constraint", limit(0F), limit(90F));
        MapType same = values("bone_constraint", limit(10F), limit(20F));
        MapType other = values("bone_constraint", limit(10F));
        MapType together = constrained(first, same);
        MapType apart = constrained(first, other);

        expect("equal ticks keep their keyframes", together.getList("keyframes").size() == 2 && maximum(together, 1, "a") == 90D && maximum(together, 1, "b") == 20D);
        expect("other ticks are sampled", apart.getList("keyframes").size() == 11 && maximum(apart, 5, "a") == 45D && maximum(apart, 5, "b") == 10D);
    }

    private static MapType constrained(MapType a, MapType b)
    {
        MapType film = film();
        MapType replay = replay(HERO);
        MapType tracks = tracks(track("bone_constraint", "", "a"), track("bone_constraint", "", "b"), track("ik_controls", "", ""));

        tracks.getList("tracks").getMap(0).put("channel", a);
        tracks.getList("tracks").getMap(1).put("channel", b);
        replay.put("properties", tracks);
        film.putInt("bbs_version", 2);
        film.getList("replays").add(replay);

        MapType properties = new FsFilmConverter(SIZES).convert(film, new MigrationContext()).getList("replays").getMap(0).getMap("properties");

        expect("the track of the solver gets its key", properties.has("ik"));

        return properties.getMap("constraints");
    }

    private static MapType limit(float maximum)
    {
        MapType limit = new MapType();

        limit.putBool("limit_x", true);
        limit.putFloat("max_x", maximum);

        return limit;
    }

    private static double maximum(MapType channel, int key, String bone)
    {
        return channel.getList("keyframes").getMap(key).getMap("value").getMap("constraints").getMap(bone).getDouble("max_x");
    }

    private static boolean moved(MapType data, Matrix4f expected)
    {
        Transform transform = new Transform();

        transform.fromData(data);

        return transform.createMatrix().equals(expected, 0.0001F);
    }

    /** The surfaces and the overlay colors are modifiers in 3.0; the ids of the tracks have to be the ones of the stack. */
    private static void materials()
    {
        MapType film = film();
        MapType replay = replay(HERO);
        MapType form = replay.getMap("form");
        MapType child = form();
        MapType steel = new MapType();
        MapType bone = new MapType();
        MapType bones = new MapType();
        MapType pose = new MapType();
        MapType textures = new MapType();
        MapType properties = tracks(
            track("material_prop", "", "steel"), track("material_texture", "", "steel"),
            track("property", ARM, "color_overlay"), track("bone", "", "head")
        );
        MigrationContext context = new MigrationContext();

        steel.putFloat("metallic", 0.5F);
        steel.putFloat("pixel_emission", 0.25F);
        steel.putInt("culling", 2);
        steel.putBool("visible", false);
        form.put("materials", new MapType());
        form.getMap("materials").put("steel", steel);
        textures.putString("steel", "assets:a.png");
        form.put("material_textures", textures);
        form.put("parts", parts(part(ARM, child)));
        bone.putInt("overlay", 0xff0000ff);
        bones.put("head", bone);
        pose.put("pose", bones);
        form.put("pose", pose);

        ListType list = properties.getList("tracks");

        list.getMap(0).putString("prop", "relief");
        list.getMap(0).put("channel", values("float", new FloatType(0F), new FloatType(1F)));
        list.getMap(1).put("channel", values("link", new StringType("assets:b.png")));
        list.getMap(2).put("channel", values("color", new IntType(0x00ffffff), new IntType(0xffff0000)));
        list.getMap(3).put("channel", values("pose_transform", bone.copy()));
        replay.put("properties", properties);
        film.putInt("bbs_version", 2);
        film.getList("replays").add(replay);

        MapType result = new FsFilmConverter(SIZES).convert(film, context).getList("replays").getMap(0);
        MapType keyed = result.getMap("modifier_keyframes");
        ListType stack = result.getMap("form").getList("modifiers");
        MapType material = modifier(stack, "bbs:material");
        MapType head = modifier(stack, "bbs:color_paint");
        MapType arm = modifier(result.getMap("form").getList("parts").getMap(0).getMap("form").getList("modifiers"), "bbs:color_paint");
        MaterialModifier read = new MaterialModifier();
        String key = ValueMaterials.key("steel");

        read.fromData(material);
        expect("a surface becomes a Material modifier", read.material.get().equals("steel") && read.metallic.get() == 0.5F && read.emission.get() == 0.25F && read.culling.get() == 2F);
        expect("its track goes to the modifier", keyed.getMap(ModifierKeyframePaths.path(read.instanceId.get(), "relief")).getList("keyframes").size() == 2);
        expect("what only a material had is reported", reported(context, "archived_field", "materials.steel.visible"));
        expect("a material keeps its texture", result.getMap("form").getMap("materials").getMap(key).getString("texture").equals("assets:a.png"));
        expect("and the track of it", result.getMap("properties").has("materials/" + key + "/texture"));
        expect("a bone is painted alone", head.getMap("target").getList("targets").getString(0).equals("limb/head") && head.getFloat("color_b") == 1F && head.getFloat("intensity") == 1F);
        expect("the track of a bone paints it too", keyed.has(ModifierKeyframePaths.path(head.getString("instance_id"), "intensity")) && result.getMap("properties").has("pose.bones.head"));

        ListType intensity = keyed.getMap(ModifierKeyframePaths.path(arm.getString("instance_id"), "intensity")).getList("keyframes");

        expect("a track of an overlay makes the modifier of its part", intensity.getMap(0).getFloat("value") == 0F && intensity.getMap(1).getFloat("value") == 1F);
        expect("nothing else is reported", context.getIssues().size() == 1);
    }

    /** What only BBS FS plays has to give the same values from the keyframes of 3.0. */
    private static void motion()
    {
        MapType shifted = values("double", new DoubleType(0D), new DoubleType(100D));
        MapType stepped = values("double", new DoubleType(0D), new DoubleType(100D));
        MapType looped = values("double", new DoubleType(0D), new DoubleType(8D), new DoubleType(100D));
        MapType step = new MapType();
        MapType loop = new MapType();
        ListType arguments = new ListType();
        ListType loops = new ListType();

        shifted.getList("keyframes").getMap(0).putFloat("motion_shift", 0.25F);
        arguments.addDouble(4D);
        step.putString("key", "step_tick");
        step.put("args", arguments);
        stepped.getList("keyframes").getMap(0).put("interp", step);
        looped.getList("keyframes").getMap(1).putFloat("tick", 4F);
        loop.putString("id", "loop");
        loop.putFloat("start", 0F);
        loop.putFloat("source_end", 4F);
        loop.putFloat("end", 10F);
        loops.add(loop);
        looped.put("loops", loops);

        KeyframeChannel<Double> channel = played(shifted);

        expect("the middle of a moved segment is where it was", near(channel, 6F, 100D * 0.6D * 0.25D / 0.45D) && near(channel, 0F, 0D) && near(channel, 10F, 100D));
        channel = played(stepped);
        expect("the steps last as long", near(channel, 3.5F, 0D) && near(channel, 5F, 40D) && near(channel, 9F, 80D));
        channel = played(looped);
        expect("every pass is there, and a meeting tick is of the one that ends", near(channel, 4F, 8D) && near(channel, 5F, 2D) && near(channel, 8F, 8D));
        expect("the loop ends halfway and goes on from there", near(channel, 10F, 4D) && near(channel, 15F, 52D) && near(channel, 20F, 100D));

        for (BaseType key : looped.getList("keyframes"))
        {
            expect("nothing of the work stays in the film", key.asMap().keys().stream().noneMatch((field) -> field.startsWith("fs_") || field.equals("motion_shift")));
        }
    }

    private static KeyframeChannel<Double> played(MapType channel)
    {
        KeyframeChannel<Double> result = new KeyframeChannel<>("", KeyframeFactories.DOUBLE);

        FsTrackFlattener.convert(channel, new MigrationContext());
        result.fromData(channel);

        return result;
    }

    private static boolean near(KeyframeChannel<Double> channel, float tick, double value)
    {
        return Math.abs(channel.interpolate(tick) - value) < 0.02D;
    }

    private static MapType modifier(ListType stack, String type)
    {
        for (BaseType entry : stack)
        {
            if (entry.asMap().getString("type").equals(type))
            {
                return entry.asMap();
            }
        }

        return new MapType();
    }

    private static MapType entity(MapType keyframes, ListType actions, MigrationContext context)
    {
        MapType film = film();
        MapType replay = replay(HERO);

        replay.put("keyframes", keyframes);
        replay.put("actions", actions);
        film.putInt("bbs_version", 2);
        film.getList("replays").add(replay);

        return new FsFilmConverter(SIZES).convert(film, context).getList("replays").getMap(0).getMap("keyframes");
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

    private static ListType markers()
    {
        ListType markers = new ListType();
        MapType marker = new MapType();

        marker.putInt("tick", 40);
        marker.putString("title", "Chorus");
        marker.putInt("color", 0x123456);
        markers.add(marker);

        return markers;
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
