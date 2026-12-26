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
import mchorse.bbs_mod.film.converter.domain.tracks.ImageSizes;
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
        cameraAndRelativeCoordinates();
        layersSectionsAndVisibility();
        overlaysAndFilters();
        solversAndConstraints();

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
        expect("relative_coordinates archived", reported(context, "archived_field", "relative_coordinates"));
        expect("bbs:movement converted to idle", result.getList("camera").size() == 1
            && result.getList("camera").getMap(0).getString("type").equals("bbs:idle"));
    }

    private static void layersSectionsAndVisibility()
    {
        MapType film = film();
        MapType replay = new MapType();
        MapType props = new MapType();
        MapType animation = new MapType();
        ListType layers = new ListType();
        MapType additiveLayer = new MapType();
        MapType additiveAnim = new MapType();
        MapType mutedLayer = new MapType();
        MapType overrideLayer = new MapType();
        MapType overrideAnim = new MapType();
        ListType sections = new ListType();
        MapType accumSection = new MapType();
        ListType secChannels = new ListType();
        MapType camClip = new MapType();
        ListType linkedClips = new ListType();
        ListType actions = new ListType();
        MapType insideAction = new MapType();
        MapType outsideAction = new MapType();

        film.putInt("bbs_format", 3);

        camClip.putString("type", "bbs:idle");
        camClip.putString("uuid", "cam-a");
        camClip.putInt("tick", 10);
        camClip.putInt("duration", 20);
        film.getList("camera").add(camClip);

        props.put("x", anim(new DoubleType(0D), channel("double", key(0F, new DoubleType(0D)), key(10F, new DoubleType(5D)))));
        animation.put("pose/head", channel("pose_transform", key(0F, transTransform(0F)), key(10F, transTransform(2F))));

        additiveAnim.put("pose/arm", channel("pose_transform", key(0F, transTransform(4F))));
        additiveLayer.putDouble("weight", 0.5D);
        additiveLayer.put("animation", additiveAnim);

        mutedLayer.putBool("mute", true);
        mutedLayer.put("animation", additiveAnim.copy());

        overrideAnim.put("pose/head", channel("pose_transform", key(0F, transTransform(10F)), key(10F, transTransform(10F))));
        overrideLayer.putString("mode", "override");
        overrideLayer.putDouble("weight", 0.5D);
        overrideLayer.put("animation", overrideAnim);

        layers.add(additiveLayer);
        layers.add(mutedLayer);
        layers.add(overrideLayer);

        secChannels.addString("x");
        accumSection.putFloat("start", 0F);
        accumSection.putFloat("source_end", 10F);
        accumSection.putFloat("end", 30F);
        accumSection.putBool("accumulate", true);
        accumSection.put("channels", secChannels);
        sections.add(accumSection);

        linkedClips.addString("cam-a");
        outsideAction.putString("type", "bbs:swipe");
        outsideAction.putInt("tick", 2);
        insideAction.putString("type", "bbs:swipe");
        insideAction.putInt("tick", 15);
        actions.add(outsideAction);
        actions.add(insideAction);

        replay.put("props", props);
        replay.put("animation", animation);
        replay.put("layers", layers);
        replay.put("sections", sections);
        replay.put("camera_clips", linkedClips);
        replay.put("actions", actions);
        replay.put("form", form("bbs:model"));
        film.getList("replays").add(replay);

        MigrationContext context = new MigrationContext();
        MapType result = new Bbs2FilmConverter().convert(film, context);
        MapType outReplay = result.getList("replays").getMap(0);
        MapType properties = outReplay.getMap("properties");
        ListType xKeys = outReplay.getMap("keyframes").getMap("x").getList("keyframes");

        expect("additive layer becomes scaled pose_overlay", properties.has("pose_overlay.bones.arm")
            && Math.abs(properties.getMap("pose_overlay.bones.arm").getList("keyframes").getMap(0).getMap("value").getList("t").getFloat(0) - 2F) < 1.0E-4F);
        expect("muted layer dropped and reported", reported(context, "archived_field", "layers.muted"));
        expect("override layer baked into base track", reported(context, "approximation", "layers.baked")
            && Math.abs(properties.getMap("pose.bones.head").getList("keyframes").getMap(0).getMap("value").getList("t").getFloat(0) - 5F) < 1.0E-4F);
        expect("accumulating section shifts pass 2 by 2*delta", xKeys.getMap(xKeys.size() - 1).getFloat("tick") == 30F
            && Math.abs(xKeys.getMap(xKeys.size() - 1).getDouble("value") - 15D) < 1.0E-4D);
        expect("visibility creates visible track from linked camera clip", properties.has("visible")
            && properties.getMap("visible").getList("keyframes").size() == 3);
        expect("action clips outside visibility range are cut", outReplay.getList("actions").size() == 1
            && outReplay.getList("actions").getMap(0).getInt("tick") == 15);
    }

    private static void overlaysAndFilters()
    {
        ImageSizes sizes = (link) -> link.equals("assets:banner.png") ? new int[] {960, 270} : null;
        MapType film = film();
        MapType subtitle = new MapType();
        MapType subPlacement = new MapType();
        MapType image = new MapType();
        MapType imgPlacement = new MapType();
        MapType filterClip = new MapType();
        ListType filters = new ListType();
        MapType exposure = new MapType();
        MapType bloom = new MapType();
        MapType unknown = new MapType();

        film.putInt("bbs_format", 3);

        subPlacement.putDouble("offsetX", 40D);
        subPlacement.putDouble("offsetY", 20D);
        subPlacement.putDouble("scale", 20D);
        subtitle.putString("type", "bbs:subtitle");
        subtitle.putString("title", "Hello");
        subtitle.put("placement", anim(subPlacement, channel("double", key(0F, subPlacement.copy()))));

        imgPlacement.putDouble("scale", 2D);
        image.putString("type", "bbs:image");
        image.put("texture", anim(new StringType("assets:banner.png"), channel("link", key(0F, new StringType("assets:banner.png")))));
        image.put("placement", imgPlacement);

        exposure.putString("id", "exposure");
        exposure.put("exposure", anim(new DoubleType(1.5D), channel("double", key(0F, new DoubleType(0D)), key(10F, new DoubleType(1.5D)))));
        bloom.putString("id", "bloom");
        bloom.putDouble("strength", 0.8D);
        bloom.putDouble("threshold", 0.7D);
        unknown.putString("id", "mystery_fx");
        filters.add(exposure);
        filters.add(bloom);
        filters.add(unknown);
        filterClip.putString("type", "bbs:filter");
        filterClip.put("filters", filters);

        film.getList("camera").add(subtitle);
        film.getList("camera").add(image);
        film.getList("camera").add(filterClip);

        MigrationContext context = new MigrationContext();
        MapType result = new Bbs2FilmConverter(sizes).convert(film, context);
        ListType camera = result.getList("camera");
        MapType outSub = camera.getMap(0);
        MapType outImg = camera.getMap(1);
        MapType outFx = camera.getMap(2);

        expect("subtitle migrated with keyframes enabled", outSub.getString("type").equals("bbs:subtitle")
            && outSub.getBool("use_keyframes") && outSub.has("kf_x"));
        expect("image migrated with ImageSizes and texture track", outImg.getString("type").equals("bbs:image")
            && Math.abs(outImg.getMap("uniform").getDouble("width") - 100D) < 1.0E-4D
            && outImg.has("kf_texture"));
        expect("filter clip converted to bbs:effects with grade.exposure and bloom", outFx.getString("type").equals("bbs:effects")
            && outFx.getMap("channels").has("grade.exposure")
            && outFx.getMap("channels").has("bloom.strength")
            && outFx.getMap("channels").has("bloom.threshold"));
        expect("unknown filter reported", reported(context, "unsupported_type", "filter.mystery_fx"));
    }

    private static void solversAndConstraints()
    {
        MapType film = film();
        MapType replay = new MapType();
        MapType rootForm = form("bbs:model");
        MapType ik = new MapType();
        MapType chains = new MapType();
        MapType legChain = new MapType();
        MapType physics = new MapType();
        MapType physBones = new MapType();
        MapType cape = new MapType();
        MapType wind = new MapType();
        MapType constraints = new MapType();
        MapType conBones = new MapType();
        MapType headCon = new MapType();
        MapType animation = new MapType();
        MapType conKeyVal = new MapType();

        film.putInt("bbs_format", 3);

        legChain.putString("target", "foot_target");
        legChain.putInt("chain_length", 2);
        chains.put("foot", legChain);
        ik.put("chains", chains);

        cape.putString("end", "cape_tip");
        cape.putFloat("gravity", 9.8F);
        physBones.put("cape_root", cape);
        wind.putFloat("strength", 0.6F);
        physics.put("bones", physBones);
        physics.put("wind", wind);

        headCon.putBool("enabled", true);
        headCon.put("min", vec3(-45F, -60F, -30F));
        headCon.put("max", vec3(45F, 60F, 30F));
        conBones.put("head", headCon);
        constraints.put("bones", conBones);

        rootForm.put("ik", ik);
        rootForm.put("physics", physics);
        rootForm.put("constraints", constraints);

        conKeyVal.putBool("enabled", true);
        conKeyVal.put("min", vec3(-30F, -30F, -30F));
        conKeyVal.put("max", vec3(30F, 30F, 30F));
        animation.put("constraints/head", channel("bone_constraint", key(0F, conKeyVal)));

        replay.put("form", rootForm);
        replay.put("animation", animation);
        film.getList("replays").add(replay);

        MigrationContext context = new MigrationContext();
        MapType result = new Bbs2FilmConverter().convert(film, context);
        MapType outReplay = result.getList("replays").getMap(0);
        MapType outForm = outReplay.getMap("form");
        MapType bones = outForm.getMap("bones");
        MapType props = outReplay.getMap("properties");

        expect("ik moved into bones.foot", !outForm.has("ik") && bones.getMap("foot").getString("ik_target").equals("foot_target"));
        expect("physics moved into bones.cape_root and form.wind", !outForm.has("physics")
            && bones.getMap("cape_root").getString("physics_end").equals("cape_tip")
            && outForm.has("wind"));
        expect("constraints moved into bones.head", !outForm.has("constraints") && bones.getMap("head").has("constraints"));
        expect("constraints/<bone> track merged via FsConstraintMerger", props.has("constraints")
            && props.getMap("constraints").getString("type").equals("bone_constraints"));
    }

    private static void cameraAndRelativeCoordinates()
    {
        MapType film = film();
        MapType relative = new MapType();
        MapType replay = new MapType();
        MapType props = new MapType();
        MapType action = new MapType();
        MapType staticMove = new MapType();
        MapType additiveMove = new MapType();
        MapType orbit = new MapType();
        MapType forward = new MapType();
        MapType remapper = new MapType();
        MapType curve = new MapType();
        MapType curves = new MapType();
        MapType envelope = new MapType();
        MapType orbitOffset = new MapType();

        film.putInt("bbs_format", 3);
        relative.putDouble("x", 100D);
        relative.putDouble("y", 50D);
        relative.putDouble("z", -20D);
        film.put("relative_coordinates", relative);

        props.putDouble("x", 2D);
        props.putDouble("y", 3D);
        props.putDouble("z", 4D);
        replay.put("props", props);
        replay.put("form", form("bbs:model"));
        action.putString("type", "bbs:place_block");
        action.putDouble("x", 1D);
        action.putDouble("y", 2D);
        action.putDouble("z", 3D);
        ListType actions = new ListType();

        actions.add(action);
        replay.put("actions", actions);
        film.getList("replays").add(replay);

        staticMove.putString("type", "bbs:movement");
        staticMove.putString("uuid", "clip-1");
        staticMove.putInt("layer", 0);
        staticMove.putInt("tick", 0);
        staticMove.putInt("duration", 20);
        staticMove.putDouble("x", 5D);
        staticMove.putDouble("y", 6D);
        staticMove.putDouble("z", 7D);
        envelope.putBool("enabled", true);
        envelope.putInt("mode", 3);
        envelope.put("factor", anim(new DoubleType(1D), channel("double", key(0F, new DoubleType(0D)), key(10F, new DoubleType(1D)))));
        staticMove.put("envelope", envelope);

        additiveMove.putString("type", "bbs:movement");
        additiveMove.putInt("layer", 1);
        additiveMove.putInt("tick", 0);
        additiveMove.putInt("duration", 20);
        additiveMove.putInt("active", 0b1111110);
        additiveMove.put("x", anim(new DoubleType(2D), channel("double", key(0F, new DoubleType(2D)), key(10F, new DoubleType(5D)))));

        orbit.putString("type", "bbs:orbit");
        orbit.putInt("layer", 2);
        orbit.putInt("tick", 0);
        orbit.putInt("duration", 20);
        orbit.put("yaw", anim(new DoubleType(45D), channel("double", key(0F, new DoubleType(45D)))));
        orbit.put("distance", new DoubleType(8D));
        orbitOffset.putDouble("x", 1D);
        orbitOffset.putDouble("y", 2D);
        orbitOffset.putDouble("z", 3D);
        orbit.put("offset", orbitOffset);

        forward.putString("type", "bbs:forward");
        forward.putInt("layer", 3);

        remapper.putString("type", "bbs:remapper");
        remapper.putInt("layer", 4);
        remapper.put("factor", anim(new DoubleType(0D), channel("double", key(0F, new DoubleType(0D)), key(20F, new DoubleType(1D)))));

        curve.putString("type", "bbs:curve");
        curve.putInt("layer", 5);
        curves.put("sun_rotation", anim(new DoubleType(10D), channel("double", key(0F, new DoubleType(10D)))));
        curve.put("curves", curves);

        film.getList("camera").add(staticMove);
        film.getList("camera").add(additiveMove);
        film.getList("camera").add(orbit);
        film.getList("camera").add(forward);
        film.getList("camera").add(remapper);
        film.getList("camera").add(curve);

        MigrationContext context = new MigrationContext();
        MapType result = new Bbs2FilmConverter().convert(film, context);
        ListType camera = result.getList("camera");
        MapType outReplay = result.getList("replays").getMap(0);

        expect("replay x shifted by relative_coordinates", outReplay.getMap("keyframes").getMap("x").getList("keyframes").getMap(0).getDouble("value") == 102D);
        expect("action block x shifted by relative_coordinates", outReplay.getList("actions").getMap(0).getDouble("x") == 101D);
        expect("static movement becomes idle with uid and shifted point", camera.getMap(0).getString("type").equals("bbs:idle")
            && camera.getMap(0).getString("uid").equals("clip-1")
            && camera.getMap(0).getMap("position").getMap("point").getDouble("x") == 105D);
        expect("envelope mode 3 migrated to keyframes + channel", camera.getMap(0).getMap("envelope").getBool("keyframes")
            && camera.getMap(0).getMap("envelope").has("channel"));
        expect("additive movement splits into translate + negated additive keyframe", camera.getMap(1).getString("type").equals("bbs:translate")
            && camera.getMap(2).getString("type").equals("bbs:keyframe")
            && camera.getMap(2).getBool("additive")
            && camera.getMap(2).getMap("x").getList("keyframes").getMap(1).getDouble("value") == -5D);
        expect("orbit expands to keyframe driver + absolute orbit with untouched offset", camera.getMap(3).getString("type").equals("bbs:keyframe")
            && camera.getMap(4).getString("type").equals("bbs:orbit")
            && camera.getMap(4).getBool("absolute")
            && camera.getMap(4).getMap("offset").getDouble("x") == 1D);
        expect("layers above expanded clips shifted up without collision", camera.getMap(5).getString("type").equals("bbs:look")
            && camera.getMap(5).getBool("forward")
            && camera.getMap(5).getInt("layer") > camera.getMap(4).getInt("layer"));
        expect("remapper factor moved to channel", camera.getMap(6).getString("type").equals("bbs:remapper")
            && camera.getMap(6).has("channel"));
        expect("curve curves moved to channels", camera.getMap(7).getString("type").equals("bbs:curve")
            && camera.getMap(7).getMap("channels").has("sun_rotation"));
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

    private static MapType transTransform(float tx)
    {
        MapType t = new MapType();

        t.put("t", vec3(tx, 0F, 0F));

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
