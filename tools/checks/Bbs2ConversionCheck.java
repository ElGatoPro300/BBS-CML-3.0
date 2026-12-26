import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ByteType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.FloatType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.film.converter.domain.FilmDetector;
import mchorse.bbs_mod.film.converter.domain.bbs2.Bbs2FilmConverter;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.forms.forms.utils.ValueMaterials;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/** Checks Phase B1 of BBS 2 film conversion: detection, $anim props, tracks, poses, forms, anchor and reporting. */
public final class Bbs2ConversionCheck
{
    private static int failures;

    public static void main(String[] args)
    {
        KeyframeFactories.setup();
        detection();
        propsAndStates();
        tracksPosesFormsAndAnchor();
        shadowNameTagAndDeferred();

        if (failures > 0)
        {
            throw new IllegalStateException(failures + " check(s) failed");
        }

        System.out.println("Bbs2ConversionCheck passed");
    }

    private static void detection()
    {
        MapType byFormat = film();
        MapType byProps = film();
        MapType byMovement = film();
        MapType replay = new MapType();
        MapType movement = new MapType();

        byFormat.putInt("bbs_format", 3);
        replay.put("props", new MapType());
        byProps.getList("replays").add(replay);
        movement.putString("type", "bbs:movement");
        byMovement.getList("camera").add(movement);

        expect("bbs_format is detected as BBS2", FilmDetector.detect(byFormat) == FilmDetector.Kind.BBS2);
        expect("replay.props is detected as BBS2", FilmDetector.detect(byProps) == FilmDetector.Kind.BBS2);
        expect("bbs:movement is detected as BBS2", FilmDetector.detect(byMovement) == FilmDetector.Kind.BBS2);
        expect("plain empty film stays AMBIGUOUS", FilmDetector.detect(film()) == FilmDetector.Kind.AMBIGUOUS);
    }

    private static void propsAndStates()
    {
        MapType film = film();
        MapType replay = new MapType();
        MapType props = new MapType();
        MapType headYawTrack = channel("double", key(0F, new DoubleType(10D)), key(20F, new DoubleType(250D)));
        MapType fallFlyingTrack = channel("double", key(0F, new DoubleType(0D)), key(10F, new DoubleType(1D)));

        film.putInt("bbs_format", 4);
        props.putDouble("x", 5D);
        props.put("headYaw", anim(new DoubleType(10D), headYawTrack));
        props.put("fall_flying", anim(new DoubleType(0D), fallFlyingTrack));
        props.putDouble("living_vehicle", 1D);
        replay.put("props", props);
        replay.put("form", form("bbs:model"));
        film.getList("replays").add(replay);

        MapType before = film.copy().asMap();
        MigrationContext context = new MigrationContext();
        MapType result = new Bbs2FilmConverter().convert(film, context);
        MapType outReplay = result.getList("replays").getMap(0);
        MapType keyframes = outReplay.getMap("keyframes");

        expect("source film is not mutated", film.equals(before));
        expect("converted film is MODERN", FilmDetector.detect(result) == FilmDetector.Kind.MODERN);
        expect("bbs_format > 3 is reported", reported(context, "approximation", "bbs_format.4"));
        expect("static prop becomes 1 keyframe", keyframes.getMap("x").getList("keyframes").size() == 1
            && keyframes.getMap("x").getList("keyframes").getMap(0).getDouble("value") == 5D);
        expect("yaw is copied from headYaw", keyframes.has("yaw") && keyframes.getMap("yaw").equals(keyframes.getMap("headYaw")));
        expect("rotation jump > 180 deg is reported", reported(context, "approximation", "rotation.jump.headYaw"));
        expect("fall_flying migrates to player animation tracks", keyframes.has("action_elytra") && keyframes.has("player_pose")
            && !keyframes.has("fall_flying") && !keyframes.has("gliding"));
        expect("living_vehicle is dropped and reported", !keyframes.has("living_vehicle") && reported(context, "archived_field", "living_vehicle"));
    }

    private static void tracksPosesFormsAndAnchor()
    {
        MapType film = film();
        MapType replay = new MapType();
        MapType rootForm = form("bbs:model");
        MapType poseTree = new MapType();
        MapType body = new MapType();
        MapType children = new MapType();
        MapType head = new MapType();
        MapType part = new MapType();
        MapType videoForm = form("bbs:video");
        MapType structurePart = new MapType();
        MapType structureForm = form("bbs:structure");
        MapType animation = new MapType();
        MapType anchorStatic = new MapType();
        MapType anchorTransform = new MapType();
        MapType anchorKey0 = new MapType();
        MapType anchorKey1 = new MapType();

        film.putInt("bbs_format", 3);
        body.put("t", vec3(0F, 1F, 0F));
        head.put("r", vec3(0.5F, 0F, 0F));
        children.put("head", anim(head, null));
        body.put("children", children);
        poseTree.put("body", body);
        rootForm.put("pose", poseTree);
        rootForm.putBool("shader_shadow", false);
        rootForm.putBool("pickable", true);
        rootForm.putBool("additive_color", true);

        videoForm.putString("video", "assets:clip.mp4");
        videoForm.putFloat("videoOffset", 2.5F);
        part.put("form", videoForm);

        structureForm.putFloat("center_x", 2F);
        structureForm.putFloat("center_y", 0F);
        structureForm.putFloat("center_z", 0F);
        structurePart.put("form", structureForm);

        ListType parts = new ListType();

        parts.add(part);
        parts.add(structurePart);
        rootForm.put("parts", parts);

        animation.put("pose/head", channel("pose_transform", key(0F, rotTransform(0F)), key(10F, rotTransform(4F))));
        animation.put("0/videoOffset", channel("float", key(0F, new FloatType(1.5F))));
        animation.put("material_textures/body", channel("string", key(0F, new StringType("assets:tex.png"))));
        animation.put("ik_controls", channel("boolean", key(0F, new ByteType((byte) 1))));
        animation.put("ik_targets/hand", channel("transform", key(0F, rotTransform(0F))));

        anchorTransform.put("t", vec3(1F, 2F, 3F));
        anchorStatic.putInt("actor", 0);
        anchorStatic.putString("attachment", "head");
        anchorStatic.put("transform", anchorTransform.copy());

        anchorKey0.putInt("actor", 0);
        anchorKey0.putString("attachment", "head");
        anchorKey0.put("transform", anchorTransform.copy());
        anchorKey1.putInt("actor", 0);
        anchorKey1.putString("attachment", "head");
        anchorKey1.put("transform", rotTransform(0.2F));

        replay.put("form", rootForm);
        replay.put("animation", animation);
        replay.put("anchor", anim(anchorStatic, channel("anchor", key(0F, anchorKey0), key(10F, anchorKey1))));
        film.getList("replays").add(replay);

        MigrationContext context = new MigrationContext();
        MapType result = new Bbs2FilmConverter().convert(film, context);
        MapType outReplay = result.getList("replays").getMap(0);
        MapType outForm = outReplay.getMap("form");
        MapType props = outReplay.getMap("properties");
        MapType outPose = outForm.getMap("pose").getMap("pose");
        MapType outVideo = outForm.getList("parts").getMap(0).getMap("form");
        MapType outStructure = outForm.getList("parts").getMap(1).getMap("form");

        expect("pose bone tree is flattened", outPose.has("body") && outPose.has("head") && !outPose.getMap("body").has("children"));
        expect("shader_shadow renamed to shaderShadow", outForm.has("shaderShadow") && !outForm.has("shader_shadow"));
        expect("neutral pickable is not reported", !reported(context, "archived_field", "pickable"));
        expect("non-neutral additive_color is reported", reported(context, "archived_field", "additive_color"));
        expect("video form fields renamed and scaled", outVideo.getString("texture").equals("assets:clip.mp4")
            && Math.abs(outVideo.getFloat("video_offset") - 50F) < 1.0E-4F);
        expect("structure center moved into transform pivot", Math.abs(outStructure.getMap("transform").getList("p").getFloat(0) - 2F) < 1.0E-4F);
        expect("pose/<bone> maps to pose.bones.<bone>", props.has("pose.bones.head"));
        expect("bone rotation jump > pi is reported", reported(context, "approximation", "rotation.jump.pose.bones.head"));
        expect("part videoOffset track renamed and scaled", props.has("0/video_offset")
            && Math.abs(props.getMap("0/video_offset").getList("keyframes").getMap(0).getFloat("value") - 30F) < 1.0E-4F);
        expect("material_textures/<m> maps to materials/<key>/texture", props.has("materials/" + ValueMaterials.key("body") + "/texture"));
        expect("ik_controls renames to ik", props.has("ik"));
        expect("ik_targets reported as unsupported", reported(context, "unsupported_type", "ik_targets/hand"));
        expect("anchor moved to form with offset matrix", outForm.getMap("anchor").has("offset") && !outForm.getMap("anchor").has("transform"));
        expect("anchor track moved to properties and blending reported", props.has("anchor")
            && reported(context, "approximation", "anchor.interpolation"));
    }

    private static void shadowNameTagAndDeferred()
    {
        MapType film = film();
        MapType replay = new MapType();
        MapType relative = new MapType();
        MapType movement = new MapType();
        ListType layers = new ListType();

        film.putInt("bbs_format", 3);
        relative.putDouble("x", 10D);
        film.put("relative_coordinates", relative);

        movement.putString("type", "bbs:movement");
        film.getList("camera").add(movement);

        layers.add(new MapType());
        replay.put("layers", layers);
        replay.put("name_tag", anim(new StringType("Hero"), channel("string", key(0F, new StringType("Hero")), key(10F, new StringType("Boss")))));
        replay.put("shadow", anim(new ByteType((byte) 1), channel("boolean", key(0F, new ByteType((byte) 1)), key(10F, new ByteType((byte) 0)))));
        replay.put("shadow_size", anim(new FloatType(0.8F), channel("float", key(0F, new FloatType(0.8F)), key(10F, new FloatType(1.5F)))));
        replay.put("form", form("bbs:model"));
        film.getList("replays").add(replay);

        MigrationContext context = new MigrationContext();
        MapType result = new Bbs2FilmConverter().convert(film, context);
        MapType outReplay = result.getList("replays").getMap(0);
        MapType keyframes = outReplay.getMap("keyframes");

        expect("animated name_tag becomes static and reported", outReplay.getString("name_tag").equals("Hero")
            && reported(context, "approximation", "name_tag.animation"));
        expect("animated shadow becomes shadow_opacity channel", keyframes.has("shadow_opacity")
            && keyframes.getMap("shadow_opacity").getList("keyframes").getMap(1).getFloat("value") == 0F);
        expect("animated shadow_size becomes keyframes.shadow_size", keyframes.has("shadow_size"));
        expect("deferred layers reported", reported(context, "unsupported_type", "layers"));
        expect("deferred relative_coordinates reported", reported(context, "unsupported_type", "relative_coordinates"));
        expect("deferred bbs:movement reported", reported(context, "unsupported_type", "bbs:movement"));
    }

    private static MapType film()
    {
        MapType film = new MapType();

        film.put("camera", new ListType());
        film.put("replays", new ListType());

        return film;
    }

    private static MapType form(String id)
    {
        MapType form = new MapType();

        form.putString("id", id);

        return form;
    }

    private static MapType anim(BaseType value, MapType track)
    {
        MapType inner = new MapType();
        MapType wrapper = new MapType();

        if (value != null)
        {
            inner.put("v", value);
        }

        if (track != null)
        {
            inner.put("track", track);
        }

        wrapper.put("$anim", inner);

        return wrapper;
    }

    private static MapType channel(String type, MapType... keys)
    {
        MapType channel = new MapType();
        ListType list = new ListType();

        channel.putString("type", type);

        for (MapType key : keys)
        {
            list.add(key);
        }

        channel.put("keyframes", list);

        return channel;
    }

    private static MapType key(float tick, BaseType value)
    {
        MapType key = new MapType();

        key.putFloat("tick", tick);
        key.put("value", value);

        return key;
    }

    private static MapType rotTransform(float rx)
    {
        MapType t = new MapType();

        t.put("r", vec3(rx, 0F, 0F));

        return t;
    }

    private static ListType vec3(float x, float y, float z)
    {
        ListType list = new ListType();

        list.addFloat(x);
        list.addFloat(y);
        list.addFloat(z);

        return list;
    }

    private static boolean reported(MigrationContext context, String code, String detail)
    {
        return context.getIssues().stream().anyMatch((issue) -> issue.code().equals(code) && issue.detail().equals(detail));
    }

    private static void expect(String label, boolean condition)
    {
        if (!condition)
        {
            System.err.println("FAIL: " + label);
            failures++;
        }
    }
}
