import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.FilmDetector;
import mchorse.bbs_mod.film.converter.domain.bbs2.Bbs2FilmConverter;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsChannels;
import mchorse.bbs_mod.forms.forms.utils.ValueMaterials;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/** Checks the conversion of BBS 2 films with data in the shapes BBS 2 saves. */
public final class Bbs2ConversionCheck
{
    private static final double EPSILON = 1.0E-3D;

    private static int failures;

    private final MapType film;
    private final MigrationContext context = new MigrationContext();

    public static void main(String[] args)
    {
        KeyframeFactories.setup();
        detection();
        props();
        shadow();
        forms();
        tracks();
        references();
        relativeCoordinates();
        sections();
        layers();
        visibility();
        movement();
        cameraClips();
        dollyZoom();
        overlays();
        filters();
        solvers();

        if (failures > 0)
        {
            throw new IllegalStateException(failures + " check(s) failed");
        }

        System.out.println("Bbs2ConversionCheck passed");
    }

    private static void detection()
    {
        expect("bbs_format is BBS 2", FilmDetector.detect(data("{bbs_format:3,camera:[],replays:[]}")) == FilmDetector.Kind.BBS2);
        expect("props are BBS 2", FilmDetector.detect(data("{camera:[],replays:[{props:{}}]}")) == FilmDetector.Kind.BBS2);
        expect("the movement clip is BBS 2", FilmDetector.detect(data("{camera:[{type:\"bbs:movement\"}],replays:[]}")) == FilmDetector.Kind.BBS2);
        expect("an empty film is ambiguous", FilmDetector.detect(data("{camera:[],replays:[]}")) == FilmDetector.Kind.AMBIGUOUS);

        MapType film = data("{bbs_format:4,camera:[],replays:[{props:{x:5.0d}}]}");
        MapType before = film.copy().asMap();
        MigrationContext context = new MigrationContext();
        MapType result = new Bbs2FilmConverter().convert(film, context);

        expect("the source does not change", film.equals(before));
        expect("the result is modern", FilmDetector.detect(result) == FilmDetector.Kind.MODERN);
        expect("a newer format is reported", reported(context, "bbs_format.4"));
    }

    private static void props()
    {
        Bbs2ConversionCheck check = replay("uuid:\"abc\",props:{x:5.0d,living_vehicle:1.0d,headYaw:"
            + anim("10.0d", "double", "{tick:0.0f,value:10.0d},{tick:20.0f,value:250.0d}")
            + ",fall_flying:" + anim("0.0d", "double", "{tick:0.0f,value:0.0d},{tick:10.0f,value:1.0d}") + "}");
        MapType replay = check.replay(0);
        MapType keyframes = replay.getMap("keyframes");

        expect("the identity is kept", replay.getString("uid").equals("abc"));
        expect("a still prop is a keyframe", number(keyframes, "x", 50F) == 5D);
        expect("the yaw follows the head", number(keyframes, "yaw", 10F) == 130D);
        expect("a jump of the rotation is reported", check.reported("rotation.jump.headYaw"));
        expect("gliding is a pose of the player", keyframes.has("player_pose") && !keyframes.has("fall_flying") && !keyframes.has("gliding"));
        expect("a prop without a place is reported", !keyframes.has("living_vehicle") && check.reported("living_vehicle"));

        check = replay("name_tag:" + anim("\"One\"", "string", "{tick:0.0f,value:\"One\"},{tick:9.0f,value:\"Two\"}"));

        expect("the tag stays as it starts", check.replay(0).getString("name_tag").equals("One") && check.reported("name_tag.animation"));
    }

    private static void shadow()
    {
        Bbs2ConversionCheck check = replay("shadow:" + anim("1b", "boolean", "{tick:0.0f,value:1b},{tick:5.0f,value:0b}")
            + ",shadow_size:" + anim("0.5f", "float", "{tick:0.0f,value:0.5f},{tick:10.0f,value:1.5f}")
            + ",shadow_follow:1b,shadow_offset:{x:2.0f,y:0.0f,z:0.0f}");
        MapType replay = check.replay(0);
        MapType keyframes = replay.getMap("keyframes");

        expect("the size of the shadow", number(keyframes, "shadow_size", 5F) == 1D && number(keyframes, "shadow_size_z", 5F) == 1D);
        expect("the shadow turns off", number(keyframes, "shadow_opacity", 4F) == 1D && number(keyframes, "shadow_opacity", 5F) == 0D);
        expect("the shadow moves aside", replay.getFloat("shadow_offset_x") == 2F && !replay.has("shadow_offset"));
    }

    private static void forms()
    {
        Bbs2ConversionCheck check = replay("form:{id:\"bbs:model\",pickable:0b,additive_color:1b,shader_shadow:0b,"
            + "pose:{pose:{body:{t:[0.0f,1.0f,0.0f],children:{head:{r:[0.5f,0.0f,0.0f]}}}}},"
            + "material_textures:{body:\"assets:a.png\"},"
            + "states:[{properties:{\"pose/head\":" + channel("pose_transform", "{tick:0.0f,value:{}}") + ",sections:[]}}],"
            + "parts:[{form:{id:\"bbs:video\",video:\"assets:clip.mp4\",videoOffset:2.5f}},"
            + "{form:{id:\"bbs:structure\",center_x:2.0f,center_y:0.0f,center_z:0.0f}}]}");
        MapType form = check.replay(0).getMap("form");
        MapType pose = form.getMap("pose").getMap("pose");
        MapType video = form.getList("parts").getMap(0).getMap("form");
        MapType structure = form.getList("parts").getMap(1).getMap("form");

        expect("the bones are flat", pose.has("body") && pose.has("head") && !pose.getMap("body").has("children"));
        expect("the shadow of the shaders", form.has("shaderShadow") && !form.getBool("shaderShadow", true));
        expect("what 3.0 lacks is reported", check.reported("pickable") && check.reported("additive_color"));
        expect("the textures of the materials", form.getMap("materials").getMap(ValueMaterials.key("body")).getString("texture").equals("assets:a.png"));
        expect("the tracks of a state", form.getList("states").getMap(0).getMap("properties").has("pose.bones.head"));
        expect("the video", video.getString("texture").equals("assets:clip.mp4") && video.getFloat("video_offset") == 50F);
        expect("the center of a structure", structure.getMap("transform").getList("t").getFloat(0) == -2F && !structure.has("center_x"));
    }

    private static void tracks()
    {
        Bbs2ConversionCheck check = replay("form:{id:\"bbs:model\",parts:[{form:{id:\"bbs:model\"}}]},animation:{"
            + "\"pose/head\":" + channel("pose_transform", "{tick:0.0f,value:{}},{tick:10.0f,value:{r:[4.0f,0.0f,0.0f]}}")
            + ",\"0/shader_shadow\":" + channel("boolean", "{tick:0.0f,value:1b}")
            + ",\"0/material_textures/body\":" + channel("link", "{tick:0.0f,value:\"assets:a.png\"}")
            + ",\"ik_targets/leg\":" + channel("transform", "{tick:0.0f,value:{}}") + "}");
        MapType properties = check.replay(0).getMap("properties");

        expect("the track of a bone", properties.has("pose.bones.head"));
        expect("the track of a body part", properties.elements.keySet().stream().anyMatch((key) -> key.endsWith("shaderShadow") && key.startsWith("0")));
        expect("the track of a texture", properties.elements.keySet().stream().anyMatch((key) -> key.contains("materials") && key.startsWith("0")));
        expect("a track without a place is reported", check.reported("ik_targets/leg"));
    }

    private static void references()
    {
        Bbs2ConversionCheck check = new Bbs2ConversionCheck("bbs_format:3,replay_categories:[\"Crowd\"],replays:[{category:\"Crowd\",label:\"A\"},"
            + "{label:\"B\",form:{id:\"bbs:model\"},anchor:{actor:0,attachment:\"head\",translate:1b}}],"
            + "camera:[{type:\"bbs:look\",tick:0,duration:10,layer:0,selector:1,x:1.0d}]");
        ListType replays = check.film.getList("replays");
        MapType b = null;
        int a = -1;

        for (int i = 0; i < replays.size(); i++)
        {
            MapType replay = replays.getMap(i);

            a = replay.getString("label").equals("A") ? i : a;
            b = replay.getString("label").equals("B") ? replay : b;
        }

        expect("a folder is a group", replays.size() == 3 && b != null && a >= 0);
        expect("the anchor follows its replay", b != null && find(b, "actor", a));
        expect("the camera follows its replay", b != null && replays.getMap(check.camera(0).getInt("selector")) == b);
    }

    private static void relativeCoordinates()
    {
        Bbs2ConversionCheck check = new Bbs2ConversionCheck("bbs_format:3,relative_coordinates:{x:10.0d,y:0.0d,z:-5.0d},replays:[{props:{x:"
            + anim("1.0d", "double", "{tick:0.0f,value:1.0d},{tick:10.0f,value:3.0d}") + "},actions:[{type:\"bbs:break_block\",tick:0,duration:1,x:1,y:2,z:3}]}],camera:["
            + clip("path", ",points:[{$anim:{v:{point:{x:1.0d,y:0.0d,z:0.0d},angle:{yaw:0.0f}}}}]") + "," + clip("look", ",x:1.0d,y:2.0d,z:3.0d") + "]");
        MapType keyframes = check.replay(0).getMap("keyframes");

        expect("the replays are moved", number(keyframes, "x", 10F) == 13D && number(keyframes, "z", 0F) == -5D);
        expect("the actions are moved", check.replay(0).getList("actions").getMap(0).getInt("x") == 11);
        expect("the paths are moved", check.camera(0).getList("points").getMap(0).getMap("point").getDouble("x") == 11D);
        expect("the places to look at are moved", check.camera(1).getMap("block").getDouble("z") == -2D);
        expect("the point is gone", !check.film.has("relative_coordinates"));
    }

    private static void sections()
    {
        String track = channel("double", "{tick:0.0f,value:0.0d},{tick:10.0f,value:4.0d}");
        String section = "{start:0.0f,duration:10.0f,repeats:3,accumulate:%s,channels:[\"x\"]}";
        MapType adding = replay("sections:[" + section.formatted("1b") + "],props:{x:{$anim:{v:0.0d,track:" + track + "}}}").replay(0).getMap("keyframes");
        MapType again = replay("sections:[" + section.formatted("0b") + "],props:{x:{$anim:{v:0.0d,track:" + track + "}}}").replay(0).getMap("keyframes");

        expect("a repeat goes on from the last", number(adding, "x", 15F) == 6D && number(adding, "x", 30F) == 12D);
        expect("a repeat starts over", near(number(again, "x", 15F), 2D) && near(number(again, "x", 10F), 0D) && near(number(again, "x", 9F), 3.6D));

        /* The curve that arrives at the section sees the keyframe after its start */
        String curve = "{tick:0.0f,value:0.0d,interp:\"cubic\"},{tick:10.0f,value:10.0d,interp:\"cubic\"},{tick:20.0f,value:0.0d}";
        String before = "sections:[%s],props:{x:" + anim("0.0d", "double", curve) + "}";
        MapType plain = replay(before.formatted("")).replay(0).getMap("keyframes");
        MapType repeated = replay(before.formatted("{start:10.0f,duration:10.0f,repeats:2,accumulate:1b,channels:[\"x\"]}")).replay(0).getMap("keyframes");

        for (float tick = 0F; tick < 10F; tick++)
        {
            expect("the curve before a section at " + tick, near(number(plain, "x", tick), number(repeated, "x", tick)));
        }

        /* The tracks of the form have sections of their own */
        MapType form = replay("form:{id:\"bbs:model\"},animation:{lighting:" + channel("float", "{tick:0.0f,value:0.0f},{tick:4.0f,value:1.0f}")
            + ",sections:[{start:0.0f,duration:4.0f,repeats:2,accumulate:0b,channels:[\"lighting\"]}]}").replay(0).getMap("properties");

        expect("the repeats of a form", near(number(form, "lighting", 6F), 0.5D));
    }

    private static void layers()
    {
        String base = "form:{id:\"bbs:model\"},animation:{transform:" + channel("transform", "{tick:0.0f,value:{t:[1.0f,0.0f,0.0f]}}") + "},layers:[{name:\"L\",weight:%s,mute:%s,"
            + "override:%s,keyframes:{transform:" + channel("transform", "{tick:0.0f,value:{t:[4.0f,0.0f,0.0f]}}") + "}}]";
        MapType added = replay(base.formatted("0.5f", "0b", "0b")).replay(0).getMap("properties");
        MapType over = replay(base.formatted("1.0f", "0b", "1b")).replay(0).getMap("properties");
        Bbs2ConversionCheck muted = replay(base.formatted("1.0f", "1b", "0b"));

        expect("a layer goes over the form", x(added, "transform_overlay") == 2F && x(added, "transform") == 1F);
        expect("a layer replaces the form", x(over, "transform") == 4F && !over.has("transform_overlay"));
        expect("a muted layer is reported", !muted.replay(0).getMap("properties").has("transform_overlay") && muted.reported("layer.muted"));
    }

    private static void visibility()
    {
        MapType range = replay("form:{id:\"bbs:model\"},enabled:1b,enabled_start:5,enabled_end:15,"
            + "actions:[{type:\"bbs:chat\",tick:2,duration:1},{type:\"bbs:chat\",tick:8,duration:1}]").replay(0);
        MapType visible = range.getMap("properties").getMap("visible");
        MapType camera = new Bbs2ConversionCheck("bbs_format:3,camera:[{type:\"bbs:drag\",uuid:\"c\",tick:20,duration:10,layer:0}],"
            + "replays:[{form:{id:\"bbs:model\"},enabled:1b,camera_clips:[\"c\"]}]").replay(0);

        expect("visible in its range", !visible(visible, 0F) && visible(visible, 5F) && visible(visible, 14F) && !visible(visible, 15F));
        expect("the actions outside are out", range.getList("actions").size() == 1);
        visible = camera.getMap("properties").getMap("visible");
        expect("visible during its clips", !visible(visible, 19F) && visible(visible, 20F) && !visible(visible, 30F));
        expect("never in the film", !replay("form:{id:\"bbs:model\"},enabled:1b,enabled_start:9,enabled_end:4").replay(0).getBool("enabled", true));
    }

    private static void movement()
    {
        Bbs2ConversionCheck check = camera("{type:\"bbs:movement\",uuid:\"m\",title:\"T\",tick:0,duration:20,layer:0,x:"
            + anim("1.0d", "double", "{tick:0.0f,value:1.0d},{tick:20.0f,value:3.0d}") + ",y:2.0d,z:0.0d,yaw:90.0d,pitch:0.0d,roll:0.0d,fov:70.0d}");
        MapType clip = check.camera(0);

        expect("a movement is keyframes", clip.getString("type").equals("bbs:keyframe") && clip.getString("uid").equals("m"));
        expect("a movement moves", number(clip, "x", 10F) == 2D && number(clip, "y", 10F) == 2D && number(clip, "yaw", 0F) == 90D);
    }

    private static void cameraClips()
    {
        Bbs2ConversionCheck check = camera("{type:\"bbs:path\",tick:0,duration:20,layer:0,points:[{$anim:{v:{point:{x:1.0d,y:0.0d,z:0.0d},"
            + "angle:{yaw:0.0f,pitch:0.0f,roll:0.0f,fov:70.0f}}}}]}");
        MapType path = check.camera(0);

        expect("the points of a path", path.getList("points").getMap(0).has("point") && path.getString("interpPoint").equals("hermite"));

        for (String type : new String[] {"drag", "math", "audio"})
        {
            expect("the clip stays: " + type, camera(clip(type, "")).camera(0).getString("type").equals("bbs:" + type));
        }

        MapType look = camera(clip("look", ",x:1.0d,y:2.0d,z:3.0d")).camera(0);
        MapType forward = camera(clip("forward", "")).camera(0);
        MapType remapper = camera(clip("remapper", ",factor:" + anim("0.0d", "double", "{tick:0.0f,value:0.0d},{tick:10.0f,value:1.0d}"))).camera(0);
        MapType curve = camera(clip("curve", ",curves:{sun_rotation:" + anim("0.0d", "double", "{tick:0.0f,value:5.0d}") + "}")).camera(0);
        MapType tracker = camera(clip("tracker", ",x:1.0d,yaw:20.0d")).camera(0);
        MapType orbit = camera(clip("orbit", ",x:1.0d,yaw:20.0d,distance:5.0d")).camera(0);
        Bbs2ConversionCheck turning = camera(clip("orbit", ",yaw:" + anim("0.0d", "double", "{tick:0.0f,value:0.0d},{tick:10.0f,value:90.0d}") + ",distance:5.0d"));

        expect("look at a point", look.getBool("atBlock") && look.getMap("block").getDouble("y") == 2D);
        expect("look forward", forward.getString("type").equals("bbs:look") && forward.getBool("forward"));
        expect("the time remapper", number(remapper, "channel", 5F) == 0.5D);
        expect("the curves", curve.getMap("channels").has("sun_rotation"));
        expect("the tracker", tracker.getMap("offset").getDouble("x") == 1D && tracker.getMap("angle").getDouble("y") == 20D);
        expect("a still orbit", orbit.getMap("offset").getDouble("x") == 1D && orbit.getDouble("distance") == 5D);
        expect("an animated orbit", turning.film.getList("camera").size() == 2 && turning.camera(1).getBool("absolute")
            && number(turning.camera(0), "yaw", 5F) == 45D && number(turning.camera(0), "z", 5F) == 5D);
        expect("a disabled type is reported", camera(clip("nothing", "")).reported("nothing"));

        Bbs2ConversionCheck shake = camera(clip("shake", ",active:24,shake:5.0f,shakeAmount:"
            + anim("0.0f", "float", "{tick:0.0f,value:0.0f},{tick:10.0f,value:1.0f}")));

        expect("a still shake", camera(clip("shake", ",active:24,shake:5.0f,shakeAmount:1.0f")).camera(0).getString("type").equals("bbs:shake"));
        expect("a shake that changes", shake.camera(0).getString("type").equals("bbs:keyframe") && shake.reported("shake.animation"));
    }

    private static void dollyZoom()
    {
        String base = "{type:\"bbs:movement\",tick:0,duration:10,layer:0,x:0.0d,y:0.0d,z:0.0d,yaw:0.0d,pitch:0.0d,roll:0.0d,fov:%s},"
            + "{type:\"bbs:dolly_zoom\",tick:0,duration:10,layer:1,focus:5.0f,fov:" + anim("0.0d", "double", "{tick:0.0f,value:10.0d},{tick:10.0f,value:30.0d}") + "}";
        Bbs2ConversionCheck still = camera(base.formatted("70.0d"));
        Bbs2ConversionCheck moving = camera(base.formatted(anim("70.0d", "double", "{tick:0.0f,value:70.0d},{tick:10.0f,value:90.0d}")));

        expect("the zoom keeps its clip", still.film.getList("camera").elements.stream().anyMatch((clip) -> clip.asMap().getString("type").equals("bbs:dolly_zoom")));
        expect("the zoom over a still field of view", !still.reported("dolly_zoom") && moving.reported("dolly_zoom"));
    }

    private static void overlays()
    {
        MapType subtitle = camera(clip("subtitle", ",title:\"Hello\",text:\"Hello\"")).camera(0);
        Bbs2ConversionCheck image = camera(clip("image", ",image:\"assets:a.png\",opacity:"
            + anim("1.0f", "float", "{tick:0.0f,value:0.0f},{tick:10.0f,value:1.0f}")));
        MapType video = camera(clip("video", ",video:\"assets:a.mp4\"")).camera(0);

        expect("the subtitle has a layout", subtitle.getString("type").equals("bbs:subtitle") && subtitle.has("layout"));
        expect("the image is an overlay", image.film.getList("camera").size() == 1 && image.camera(0).getString("type").startsWith("bbs:"));
        expect("the video is an overlay", video.getString("type").startsWith("bbs:"));
    }

    private static void filters()
    {
        Bbs2ConversionCheck check = camera(clip("filter", ",strength:0.5f,filters:["
            + "{type:\"exposure\",enabled:1b,strength:1.0f,settings:{exposure:2.0f}},"
            + "{type:\"brightness_contrast\",enabled:1b,strength:1.0f,settings:{brightness:0.0f,contrast:2.0f}},"
            + "{type:\"pixelize\",enabled:1b,strength:1.0f,settings:{resolution:"
            + anim("4.0f", "float", "{tick:0.0f,value:4.0f},{tick:10.0f,value:8.0f}") + "}},"
            + "{type:\"vibrance\",enabled:0b,strength:1.0f,settings:{vibrance:1.0f}},"
            + "{type:\"nothing\",enabled:1b,settings:{}}]"));
        MapType clip = check.camera(0);
        MapType channels = clip.getMap("channels");

        expect("the filters are effects", clip.getString("type").equals("bbs:effects") && clip.getBool("animated"));
        expect("a filter is as strong as its clip", near(number(channels, "grade.exposure", 5F), 1D) && near(number(channels, "grade.contrast", 5F), 0.5D));
        expect("an animated filter", near(number(channels, "pixelate.size", 5F), 6D));
        expect("a filter that is off", !channels.has("grade.vibrance") && check.reported("filter.vibrance"));
        expect("an unknown filter", check.reported("filter.nothing"));

        for (String type : new String[] {"bloom", "vignette", "chromatic_aberration", "fish_eye"})
        {
            check = camera(clip("filter", ",filters:[{type:\"" + type + "\",enabled:1b,strength:1.0f,settings:{}}]"));
            expect("the filter is near: " + type, !check.camera(0).getMap("channels").isEmpty() && check.reported("filter." + type));
        }
    }

    private static void solvers()
    {
        Bbs2ConversionCheck check = replay("form:{id:\"bbs:model\",ik:{hand:{target:\"goal\",chain_length:2,depenetrate:1b,color:255},arm:{target:\"goal\",chain_length:3,depenetrate:1b},hip:{controller:1b,color:65280}}}");
        MapType form = check.replay(0).getMap("form");

        expect("the chain is in its bone", form.getMap("bones").has("hand") && !form.has("ik"));
        expect("depenetrate is squash", form.getMap("bones").getMap("hand").getBool("ik_squash") && !check.reported("ik.hand.depenetrate"));
        expect("with more bones it is near", form.getMap("bones").getMap("arm").getBool("ik_squash") && check.reported("ik.arm.depenetrate"));
        expect("the color of the target stays", form.getMap("bones").getMap("hand").getInt("ik_target_color") == 255);
        expect("the controller stays", form.getMap("bones").getMap("hip").getBool("bone_controller") && form.getMap("bones").getMap("hip").getInt("bone_controller_color") == 65280);
    }

    private static Bbs2ConversionCheck replay(String fields)
    {
        return new Bbs2ConversionCheck("bbs_format:3,camera:[],replays:[{" + fields + "}]");
    }

    private static Bbs2ConversionCheck camera(String clips)
    {
        return new Bbs2ConversionCheck("bbs_format:3,replays:[],camera:[" + clips + "]");
    }

    private static String clip(String type, String fields)
    {
        return "{type:\"bbs:" + type + "\",tick:0,duration:10,layer:0" + fields + "}";
    }

    /** A value of BBS 2 that has a track. */
    private static String anim(String value, String type, String keys)
    {
        return "{$anim:{v:" + value + ",track:" + channel(type, keys) + "}}";
    }

    private static String channel(String type, String keys)
    {
        return "{type:\"" + type + "\",keyframes:[" + keys + "]}";
    }

    private static MapType data(String string)
    {
        MapType data = DataToString.mapFromString(string);

        if (data == null)
        {
            throw new IllegalArgumentException(string);
        }

        return data;
    }

    private static double number(MapType channels, String id, float tick)
    {
        MapType channel = channels.getMap(id).copy().asMap();

        channel.putString("type", "double");

        return FsChannels.numbers(channel).interpolate(tick, Double.NaN);
    }

    private static boolean visible(MapType channel, float tick)
    {
        return FsChannels.read(channel, KeyframeFactories.BOOLEAN).interpolate(tick, true);
    }

    private static float x(MapType properties, String id)
    {
        return properties.getMap(id).getList("keyframes").getMap(0).getMap("value").getList("t").getFloat(0);
    }

    /** Whether something inside has a number in a field. */
    private static boolean find(BaseType data, String field, int value)
    {
        if (data instanceof ListType list)
        {
            return list.elements.stream().anyMatch((entry) -> find(entry, field, value));
        }

        return data instanceof MapType map
            && (map.has(field) && map.getInt(field) == value || map.elements.values().stream().anyMatch((entry) -> find(entry, field, value)));
    }

    private static boolean near(double a, double b)
    {
        return Math.abs(a - b) < EPSILON;
    }

    private static boolean reported(MigrationContext context, String detail)
    {
        return context.getIssues().stream().anyMatch((issue) -> issue.detail().equals(detail));
    }

    private static void expect(String label, boolean condition)
    {
        if (!condition)
        {
            System.err.println("FAIL: " + label);
            failures++;
        }
    }

    private Bbs2ConversionCheck(String film)
    {
        this.film = new Bbs2FilmConverter().convert(data("{" + film + "}"), this.context);
    }

    private MapType replay(int index)
    {
        return this.film.getList("replays").getMap(index);
    }

    private MapType camera(int index)
    {
        return this.film.getList("camera").getMap(index);
    }

    private boolean reported(String detail)
    {
        return reported(this.context, detail);
    }
}
