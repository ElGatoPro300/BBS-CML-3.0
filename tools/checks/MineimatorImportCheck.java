import java.util.ArrayList;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.CubicMatrixRenderer;
import mchorse.bbs_mod.cubic.render.CubicRenderer;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorAir;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorCycle;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorDaylight;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorEasing;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorFeature;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorFrames;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorFramesWriter;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorHumans;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorLosses;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPivots;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPlacement;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPlaces;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorScene;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorSkeleton;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorUnsolver;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorValue;
import mchorse.bbs_mod.film.converter.io.mineimator.MineimatorTracks;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.models.mineimator.MineimatorModelReader;
import mchorse.bbs_mod.models.mineimator.MineimatorRig;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import com.google.gson.JsonObject;

import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * The import of a project of Mine-imator. A wrong axis or a wrong rule of inheritance is silent, so where everything is comes
 * from MICB, the reimplementation of Mine-imator in Rust, run on this same project.
 */
public final class MineimatorImportCheck
{
    private static final String MODEL = """
        {"name":"m","texture":"t.png","texture_size":[64,64],"parts":[{"name":"body","position":[0,12,0],"rotation":[0,20,0],"bend":{"offset":6,"end_offset":6,"size":10,"part":"upper","axis":["x","y","z"]},"parts":[{"name":"arm","position":[-6,10,0],"rotation":[10,0,5],"bend":{"offset":-4,"end_offset":6,"part":"lower","axis":"x","direction_min":0,"invert":true},"parts":[{"name":"hand","position":[0,-10,1]}]}]}]}
        """;

    private static final String PROJECT = """
        {"format":35,"project":{"name":"Hand made","tempo":24},"render":{"bend_style":"blocky"},"background":{},
        "templates":[{"id":"M","type":"model","model":"R","model_tex":"null"},{"id":"C","type":"cube","shape":{"tex":"null"}}],
        "resources":[{"id":"R","type":"model","filename":"m.mimodel"}],
        "timelines":[
        {"id":"folder","type":"folder","name":"","temp":"null","parent":"root","parent_tree_index":0,"default_values":{"POS_X":5},"keyframes":{"0":{"POS_X":16,"POS_Y":32,"POS_Z":48,"ROT_Z":90,"SCA_X":2},"12":{"ROT_X":30,"TRANSITION":"easeinquad"},"24":{"ROT_X":30,"ROT_Y":40,"ROT_Z":-70}}},
        {"id":"model","type":"model","name":"","temp":"M","parent":"folder","parent_tree_index":0,"scale_resize":true,"parts":["body","arm","hand"],"default_values":{},"keyframes":{"0":{"POS_X":10,"ROT_Z":45}}},
        {"id":"body","type":"bodypart","name":"","temp":"M","parent":"model","parent_tree_index":0,"part_of":"model","model_part_name":"body","default_values":{},"keyframes":{"0":{"BEND_ANGLE_X":30,"BEND_ANGLE_Y":-50,"BEND_ANGLE_Z":15,"ROT_Y":10}}},
        {"id":"arm","type":"bodypart","name":"","temp":"M","parent":"body","parent_tree_index":0,"part_of":"model","model_part_name":"arm","default_values":{"ROT_X":-35},"keyframes":{"0":{"BEND_ANGLE_X":90},"24":{"BEND_ANGLE_X":-40}}},
        {"id":"hand","type":"bodypart","name":"","temp":"M","parent":"arm","parent_tree_index":0,"part_of":"model","model_part_name":"hand","inherit":{"rotation":false},"default_values":{},"keyframes":{"0":{"ROT_Z":25}}},
        {"id":"cube","type":"cube","name":"","temp":"C","parent":"hand","parent_tree_index":0,"inherit":{"scale":false,"alpha":true},"default_values":{"POS_X":99},"keyframes":{}},
        {"id":"camera","type":"camera","name":"","temp":"null","parent":"folder","parent_tree_index":1,"default_values":{},"keyframes":{"0":{"CAM_ROTATE":true,"CAM_ROTATE_ANGLE_XY":30,"CAM_ROTATE_ANGLE_Z":20}}}
        ]}
        """;

    /** Frame and object, the first and third axes and the place, in the axes of the project. */
    private static final String PLACES = """
        0 folder -0.0000 -1.0000 0.0000 0.0000 0.0000 1.0000 16.0000 32.0000 48.0000
        0 model -1.4142 -1.4142 0.0000 0.0000 0.0000 1.0000 16.0000 22.0000 48.0000
        0 body -1.5469 -1.0706 0.1736 0.2728 0.1888 0.9848 16.0000 22.0000 60.0000
        0 arm -1.1804 -0.1650 -0.5081 -0.7767 -0.2646 0.8563 19.7419 19.9210 72.0498
        0 hand 1.0042 -0.5760 0.0000 0.0000 0.0000 1.7072 17.8154 11.4143 68.9283
        0 cube 0.8674 -0.4976 0.0000 0.0000 0.0000 1.0000 17.8154 11.4143 68.9283
        0 camera -0.0000 -1.0000 0.0000 0.0000 0.0000 1.0000 -30.9847 -49.3797 82.2020
        18 folder 0.9131 0.3789 0.1504 -0.3137 0.4174 0.8529 5.0000 0.0000 0.0000
        18 model 0.8298 -0.3161 0.4599 -0.3137 0.4174 0.8529 14.1312 3.7894 1.5038
        18 body 0.5580 -0.5070 0.6570 -0.4169 0.5132 0.7502 10.3670 8.7982 11.7383
        18 arm 0.2227 -0.9742 -0.0371 -0.1302 -0.0675 0.9892 7.9990 17.5204 20.7273
        18 hand 0.9063 -0.4226 0.0000 0.0000 0.0000 1.0000 10.2676 18.4105 10.9773
        18 cube 0.9063 -0.4226 0.0000 0.0000 0.0000 1.0000 10.2676 18.4105 10.9773
        18 camera 0.9131 0.3789 0.1504 -0.3137 0.4174 0.8529 -41.9847 -81.3797 34.2020
        """;

    /** The objects that take something from others that are not their parents. The rest of the project is the same. */
    private static final String LINKS = """
        {"id":"goal","type":"cube","name":"","temp":"C","parent":"root","parent_tree_index":0,"default_values":{},"keyframes":{"0":{"POS_X":-14,"POS_Y":9,"POS_Z":16},"24":{"POS_X":-9,"POS_Z":30}}},
        {"id":"pole","type":"cube","name":"","temp":"C","parent":"root","parent_tree_index":1,"default_values":{},"keyframes":{"0":{"POS_X":-30,"POS_Y":-40,"POS_Z":20}}},
        {"id":"model","type":"model","name":"","temp":"M","parent":"root","parent_tree_index":2,"parts":["body","arm","hand"],"default_values":{},"keyframes":{"0":{"ROT_Z":15}}},
        {"id":"body","type":"bodypart","name":"","temp":"M","parent":"model","parent_tree_index":0,"part_of":"model","model_part_name":"body","default_values":{},"keyframes":{}},
        {"id":"arm","type":"bodypart","name":"","temp":"M","parent":"body","parent_tree_index":0,"part_of":"model","model_part_name":"arm","default_values":{},"keyframes":{"0":{"ROT_X":-20,"IK_TARGET":"goal","IK_TARGET_ANGLE":"pole","IK_ANGLE_OFFSET":10}}},
        {"id":"hand","type":"bodypart","name":"","temp":"M","parent":"arm","parent_tree_index":0,"part_of":"model","model_part_name":"hand","default_values":{},"keyframes":{}},
        {"id":"twins","type":"model","name":"","temp":"M","parent":"model","parent_tree_index":9,"parts":["twin"],"inherit":{"pose":true},"default_values":{},"keyframes":{"0":{"POS_X":40}}},
        {"id":"twin","type":"bodypart","name":"","temp":"M","parent":"twins","parent_tree_index":0,"part_of":"twins","model_part_name":"body","default_values":{},"keyframes":{"0":{"ROT_Y":10}}},
        {"id":"path","type":"path","name":"","temp":"null","parent":"root","parent_tree_index":3,"path":{"closed":false,"smooth":true,"detail":6},"default_values":{},"keyframes":{"0":{"POS_Z":8,"ROT_X":20}}},
        {"id":"a","type":"pathpoint","name":"","temp":"null","parent":"path","parent_tree_index":0,"default_values":{},"keyframes":{"0":{"POS_X":0}}},
        {"id":"b","type":"pathpoint","name":"","temp":"null","parent":"path","parent_tree_index":1,"default_values":{},"keyframes":{"0":{"POS_X":40,"POS_Y":10,"PATH_POINT_ANGLE":30}}},
        {"id":"c","type":"pathpoint","name":"","temp":"null","parent":"path","parent_tree_index":2,"default_values":{},"keyframes":{"0":{"POS_X":50,"POS_Y":60,"POS_Z":20}}},
        {"id":"rider","type":"cube","name":"","temp":"C","parent":"root","parent_tree_index":4,"default_values":{},"keyframes":{"0":{"PATH_OBJ":"path","PATH_OFFSET":5},"24":{"PATH_OBJ":"path","PATH_OFFSET":80}}},
        {"id":"copy","type":"cube","name":"","temp":"C","parent":"root","parent_tree_index":5,"default_values":{},"keyframes":{"0":{"ROT_Z":30,"POS_X":4,"POS_TARGET":"hand","COPY_POS_BLEND":0.75,"ROT_TARGET":"pole","COPY_ROT_OFFSET_X":40,"COPY_ROT_BLEND":0.5}}},
        {"id":"look","type":"camera","name":"","temp":"null","parent":"root","parent_tree_index":6,"default_values":{},"keyframes":{"0":{"POS_X":50,"POS_Y":-60,"POS_Z":25,"LOOK_AT_TARGET":"rider"}}},
        {"id":"shake","type":"cube","name":"","temp":"C","parent":"root","parent_tree_index":7,"default_values":{},"keyframes":{"0":{"MODIFIER_SHAKE_POSITION_INTENSITY_X":10,"MODIFIER_SHAKE_ROTATION_INTENSITY_Z":0.2,"MODIFIER_WAVE_POSITION_FREQUENCY_Z":0.4,"MODIFIER_WAVE_POSITION_AMPLITUDE_Z":6}}}
        """;

    private static final String LINKED_PLACES = """
        0 arm 0.3490 -0.3624 -0.8642 0.7432 -0.4547 0.4908 -4.9149 3.4415 22.0000
        0 hand 0.3490 -0.3624 -0.8642 0.7432 -0.4547 0.4908 -11.7760 8.8021 16.9811
        0 twin 0.8067 -0.5649 0.1736 -0.1422 0.0996 0.9848 38.6370 -10.3528 12.0000
        0 rider 0.3181 -0.9242 0.2112 0.0088 0.2257 0.9742 5.7061 1.5936 7.5246
        0 copy 0.9659 -0.2588 0.0000 0.0885 0.3304 0.9397 -6.7850 5.5143 10.1432
        0 look 0.8119 0.5838 -0.0000 -0.1311 0.1822 0.9745 50.0000 -60.0000 25.0000
        0 shake 1.0000 0.0000 0.0000 0.0000 0.0000 1.0000 -0.0000 -0.0000 -0.0000
        18 arm -0.6567 0.2380 -0.7156 0.4270 0.8995 -0.0927 -4.9149 3.4415 22.0000
        18 hand -0.6567 0.2380 -0.7156 0.6045 -0.4011 -0.6882 -9.7992 3.1346 26.3805
        18 twin 0.8067 -0.5649 0.1736 -0.1422 0.0996 0.9848 38.6370 -10.3528 12.0000
        18 rider 0.9725 -0.1851 0.1413 -0.1445 -0.0043 0.9895 45.6199 39.6462 5.5312
        18 copy 0.9659 -0.2588 0.0000 0.0885 0.3304 0.9397 -8.3196 3.0650 17.6386
        18 look 0.9990 0.0439 -0.0000 -0.0084 0.1914 0.9815 50.0000 -60.0000 25.0000
        18 shake 1.0000 0.0001 0.0000 0.0000 0.0000 1.0000 -2.1982 -0.0000 5.7063
        """;

    public static void main(String[] args) throws Exception
    {
        MineimatorProject project = MineimatorProjectReader.read(PROJECT, "file");

        checkReader(project);
        checkEasings();
        checkPlaces(project, PLACES);
        checkPlaces(MineimatorProjectReader.read(PROJECT.substring(0, PROJECT.indexOf("{\"id\":\"folder\"")) + LINKS + "]}", "file"), LINKED_PLACES);
        checkBones(MineimatorProjectReader.read(PROJECT.replace("\"SCA_X\":2", "\"SCA_X\":1"), "file"), true);
        /* The folder stretches what turns inside of it, which a bone cannot say */
        checkBones(project, false);
        /* A part is scaled along its own axes, which are turned at rest */
        checkBones(MineimatorProjectReader.read(PROJECT.replace("\"SCA_X\":2", "\"SCA_X\":1").replace("\"ROT_X\":-35", "\"SCA_Z\":0.4")
            .replace("\"BEND_ANGLE_X\":90", "\"BEND_ANGLE_X\":0").replace("\"BEND_ANGLE_X\":-40", "\"BEND_ANGLE_X\":0")
            .replace("\"inherit\":{\"rotation\":false},", "").replace("\"ROT_Z\":25", "\"ROT_Z\":0"), "file"), true);
        checkOwnScale();
        checkSkew(MineimatorProjectReader.read(PROJECT, "file"));
        checkPlayed();
        checkLimbs();
        checkDaylight();
        checkLosses();
        checkFrames();
        checkSaving();
        System.out.println("The import of Mine-imator projects is right.");
    }

    private static void checkReader(MineimatorProject project)
    {
        require(project.name().equals("Hand made") && project.getLastFrame() == 24 && project.toTick(12D) == 10F, "What the project says");
        require(project.timelines().get(0).parent() == null && project.timelines().get(0).template() == null, "\"root\" and \"null\" are not objects");

        for (String source : new String[] {PROJECT.replace("35", "34"), "{}", "not a project"})
        {
            try
            {
                MineimatorProjectReader.read(source, "file");
            }
            catch (IllegalArgumentException e)
            {
                continue;
            }

            throw new AssertionError("A file that is not a project of this format was read");
        }
    }

    /** The sun of the game at a time has to be at the angle that the project says. */
    private static void checkDaylight()
    {
        for (double degrees = -400D; degrees < 800D; degrees += 7D)
        {
            double ticks = MineimatorDaylight.toTicks(degrees);
            /* DimensionType.getSkyAngle, which is 0 at noon */
            double day = ticks / 24000D - 0.25D;
            double part = day - Math.floor(day);
            double angle = (part * 2D + 0.5D - Math.cos(part * Math.PI) / 2D) / 3D;

            require(Math.abs(Math.floor(day) + angle - degrees / 360D) < 0.0001D, "The sun at " + degrees + " degrees: " + ticks);
        }

        double delay = MineimatorDaylight.getMoonDelay(50000D, 1);

        checkAir(0D, 0x78A7FF, 0xC6DAFF);
        checkAir(180D, 0x020204, 0x00000D);

        require(delay == 168000D && (int) ((50000D + delay) / 24000D) % 8 == 1, "The phase of the moon: " + delay);
    }

    /** The colors that MICB draws the sky and the horizon of a new project with. */
    private static void checkAir(double time, int sky, int fog)
    {
        MineimatorScene scene = new MineimatorScene(MineimatorProjectReader.read(PROJECT.replace("\"background\":{}", "\"background\":{\"sky_time\":" + time + "}"), "file"), Map.of(), Map.of());
        MineimatorAir air = new MineimatorAir(scene);

        require(air.getSky() == sky && isLike(air.getFog(0D), fog), "The sky at " + time + ": " + Integer.toHexString(air.getSky()) + " " + Integer.toHexString(air.getFog(0D)));
    }

    /** Rounding is not a mistake. */
    private static boolean isLike(int a, int b)
    {
        return Math.abs((a >> 16 & 0xFF) - (b >> 16 & 0xFF)) < 5 && Math.abs((a >> 8 & 0xFF) - (b >> 8 & 0xFF)) < 5 && Math.abs((a & 0xFF) - (b & 0xFF)) < 5;
    }

    /** What is told as lost: only what is on, and what nothing here knows. */
    private static void checkLosses()
    {
        Set<MineimatorFeature> none = EnumSet.noneOf(MineimatorFeature.class);

        checkLosses("camera", "\"CAM_SWIRL_AMOUNT\":2,\"CAM_COLOR_INVERT\":true,\"CAM_BLACK_LINES\":true,\"CAM_TONEMAPPER\":2", none, Set.of());
        checkLosses("camera", "\"CAM_SWIRL\":true,\"CAM_COLOR_CORRECTION\":true,\"CAM_COLOR_INVERT\":true,\"CAM_NEW\":1", none, Set.of("CAM_NEW"));
        checkLosses("cube", "\"ROUGHNESS\":1,\"MIX_PERCENT\":0.5,\"EASE_IN_X\":1,\"NEW\":1", none, Set.of("NEW"));
        checkLosses("bodypart", "\"ROUGHNESS\":0.5,\"MIX_PERCENT\":0.5", none, Set.of());
        checkLosses("background", "\"BG_SKY_TIME\":20,\"BG_FOG_SIZE\":20,\"BG_SUNLIGHT_STRENGTH\":2", EnumSet.of(MineimatorFeature.SUN_AND_MOON), Set.of());

        MineimatorProject project = MineimatorProjectReader.read(PROJECT.replace("\"background\":{}", "\"background\":{\"sky_time\":-45,\"fog_size\":2000,\"sky_color\":\"#78a7ff\",\"scene_density\":1}"), "file");

        require(MineimatorLosses.find(project).equals(EnumSet.of(MineimatorFeature.VOLUME_FOG)), "The background: " + MineimatorLosses.find(project));
    }

    private static void checkLosses(String type, String values, Set<MineimatorFeature> features, Set<String> unknown)
    {
        String object = "{\"id\":\"o\",\"type\":\"" + type + "\",\"name\":\"\",\"temp\":\"null\",\"parent\":\"root\",\"parent_tree_index\":0,\"default_values\":{},\"keyframes\":{\"0\":{" + values + "}}}]}";
        MineimatorProject project = MineimatorProjectReader.read(PROJECT.substring(0, PROJECT.indexOf("{\"id\":\"folder\"")) + object, "file");
        MineimatorNode node = new MineimatorScene(project, Map.of(), Map.of()).getNodes().iterator().next();

        require(MineimatorLosses.find(project, node).equals(features), "What " + values + " loses: " + MineimatorLosses.find(project, node));
        require(MineimatorLosses.findUnknown(node.timeline).equals(unknown), "What is not known of " + values + ": " + MineimatorLosses.findUnknown(node.timeline));
    }

    /** Keyframes that were saved by themselves move a model as the ones of a project do. */
    private static void checkFrames()
    {
        String frames = """
            {"format":35,"is_model":true,"tempo":12,"length":6,"keyframes":[
            {"position":0,"values":{"POS_X":10,"ROT_Z":45}},{"position":0,"part_name":"arm","values":{"BEND_ANGLE_X":90,"TRANSITION":"easeinquad"}},
            {"position":6,"part_name":"arm","values":{"BEND_ANGLE_X":-40,"ROT_X":30}},{"position":2,"part_name":"wing","values":{"ROT_X":30}}]}
            """;
        MineimatorRig rig = MineimatorRig.read(MODEL);
        MineimatorFrames read = MineimatorFrames.read(frames, rig, "m.mimodel", false, "");
        MineimatorScene scene = new MineimatorScene(read.project(), Map.of("model", rig), Map.of());

        require(read.starts().equals(Map.of("", 0F, "arm", 0F)) && read.length() == 10F && read.project().tempo() == 12D && read.project().getLastFrame() == 6, "What the keyframes are of: " + read.starts());
        scene.update(3D);
        require(near(scene.get("object").get(MineimatorValue.ROT_Z), 45D, 0.001D), "The keyframes of the model itself");
        require(near(scene.get("part:arm").get(MineimatorValue.BEND_ANGLE_X), 57.5D, 0.001D), "The keyframes of a part");
        require(MineimatorFrames.read(frames.replace("true", "false"), rig, "m.mimodel", false, "hand").getParts().equals(Set.of("hand")), "The keyframes of one object go to a part");
        require(fails(frames.replace("35", "34"), rig, MineimatorProjectReader.UNSUPPORTED), "Old keyframes are refused");
        String cycle = "{\"format\":24,\"is_model\":true,\"tempo\":20,\"length\":8,\"keyframes\":[{\"position\":3,\"part_name\":\"arm\",\"values\":{\"BEND_ANGLE\":70}}]}";
        MineimatorFrames old = MineimatorFrames.readCycle(cycle, rig, "m.mimodel", false);
        MineimatorCycle twice = new MineimatorCycle(10F, 30F, old.length());

        scene = new MineimatorScene(old.project(), Map.of("model", rig), Map.of());
        scene.update(3D);
        require(near(scene.get("part:arm").get(MineimatorValue.BEND_ANGLE_X), 70D, 0.001D) && old.starts().equals(Map.of("arm", 3F)), "The bend of an old cycle");
        require(twice.getCount() == 3 && twice.place(1, 3F) == 21F && twice.place(2, 3F) == -1F && twice.place(0, 0F) == 11F, "Where the repetitions are");
        require(fails("{\"format\":35}", rig, "invalid_source") && fails("[", rig, "invalid_source"), "What is not a file of keyframes is refused");
    }

    /** What is saved has to be the same movement when it is opened again. A mistake here breaks the files of others. */
    private static void checkSaving()
    {
        String frames = """
            {"format":35,"is_model":true,"tempo":20,"length":20,"keyframes":[
            {"position":0,"part_name":"body","values":{"POS_X":3,"POS_Y":-2,"POS_Z":5,"ROT_X":20,"ROT_Y":-30,"ROT_Z":70,"BEND_ANGLE_X":25,"TRANSITION":"easeinoutsine"}},
            {"position":12,"part_name":"body","values":{"POS_Z":-4,"ROT_X":20,"ROT_Y":-30,"ROT_Z":70,"SCA_X":2,"SCA_Y":2,"SCA_Z":2,"BEND_ANGLE_X":-10,"RGB_MUL":"#FF8000","TRANSITION":"instant"}},
            {"position":20,"part_name":"body","values":{"VISIBLE":false,"ALPHA":0.5}},
            {"position":2,"part_name":"ARM","values":{"BEND_ANGLE_X":-90,"ROT_X":-45,"TRANSITION":"bezier","EASE_IN_X":0.8,"EASE_IN_Y":0.1,"EASE_OUT_X":0.3,"EASE_OUT_Y":1.2}},
            {"position":9,"part_name":"ARM","values":{"BEND_ANGLE_X":-20,"ROT_X":400,"POS_Y":3,"TRANSITION":"easeoutback"}},
            {"position":15,"part_name":"ARM","values":{"ROT_Z":-80,"ROT_Y":15,"EMISSIVE":0.5,"TRANSITION":"easeinquad"}},
            {"position":20,"part_name":"ARM","values":{"ROT_X":100,"ROT_Y":60}}]}
            """;

        checkSaving(frames.replace("ARM", "arm"), MineimatorRig.read(MODEL), null);
        checkSaving(frames.replace("ARM", "right_arm"), MineimatorHumans.createRig(false), MineimatorHumans.createStand());
        checkSaving(frames.replace("ARM", "left_leg"), MineimatorHumans.createRig(true), MineimatorHumans.createStand());
    }

    private static void checkSaving(String frames, MineimatorRig rig, MineimatorSkeleton.Stand stand)
    {
        checkSaving(frames, rig, stand, true);
        checkSaving(frames, rig, stand, false);
    }

    /** @param known whether Mine-imator has the curves */
    private static void checkSaving(String frames, MineimatorRig rig, MineimatorSkeleton.Stand stand, boolean known)
    {
        MineimatorUnsolver unsolver = new MineimatorUnsolver(rig, stand);
        MineimatorFrames source = MineimatorFrames.read(frames, rig, stand == null ? "m.mimodel" : null, false, "");
        Function<Float, Map<String, PoseTransform>> before = createPoses(source, rig, stand);
        MineimatorFramesWriter writer = new MineimatorFramesWriter(rig, unsolver, before);

        source.getParts().forEach(unsolver::include);

        for (String part : source.getParts())
        {
            TreeMap<Float, MineimatorEasing> moments = new TreeMap<>();

            source.project().timelines().stream().filter((timeline) -> timeline.part().equals(part)).forEach((timeline) ->
                timeline.keyframes().forEach((keyframe) -> moments.put((float) keyframe.frame(), keyframe.easing())));
            /* The nearest of a curve that is not in Mine-imator is a straight one */
            moments.replaceAll((tick, easing) -> known ? easing : MineimatorEasing.LINEAR);
            writer.add(part, moments);
        }

        MineimatorFrames saved = MineimatorFrames.read(writer.write(), rig, stand == null ? "m.mimodel" : null, false, "");
        Function<Float, Map<String, PoseTransform>> after = createPoses(saved, rig, stand);
        int keyframes = saved.project().timelines().stream().mapToInt((timeline) -> timeline.keyframes().size()).sum();

        require(unsolver.isStraight() && unsolver.isPainted() && saved.starts().equals(source.starts()) && saved.length() == source.length(), "What is saved: " + saved.starts());
        require(known == (keyframes == 7), "Only a curve that is not the same needs more keyframes: " + keyframes);

        for (float tick = 0F; tick <= 20F; tick += known ? 0.5F : 1F)
        {
            Map<String, PoseTransform> old = before.apply(tick);

            for (Map.Entry<String, PoseTransform> entry : after.apply(tick).entrySet())
            {
                PoseTransform a = old.get(entry.getKey());
                PoseTransform b = entry.getValue();
                double turn = 2D * Math.toDegrees(a.createRotation().conjugate().mul(b.createRotation()).normalize().angle() % (2D * Math.PI));

                turn = Math.min(turn / 2D, 360D - turn / 2D);
                require(a.translate.distance(b.translate) < 0.01F && turn < 0.05D && a.scale.distance(b.scale) < 0.001F && a.bend.distance(b.bend) < 0.01F
                    && Math.abs(a.color.g - b.color.g) < 0.01F && Math.abs(a.color.a - b.color.a) < 0.01F && Math.abs(a.lighting - b.lighting) < 0.01F && a.visible == b.visible,
                    "What is saved is not the same at " + tick + " in " + entry.getKey() + ": " + a.toData() + " " + b.toData() + " " + turn);
            }
        }
    }

    /** The poses of a model that moves as some keyframes say. */
    private static Function<Float, Map<String, PoseTransform>> createPoses(MineimatorFrames frames, MineimatorRig rig, MineimatorSkeleton.Stand stand)
    {
        MineimatorScene scene = new MineimatorScene(frames.project(), Map.of("model", rig), Map.of());
        MineimatorNode owner = scene.get("object");
        MineimatorSkeleton skeleton = new MineimatorSkeleton(owner, rig, scene.getNodes().stream().filter((node) -> node.getOwner() == owner).toList(), stand);

        return (tick) ->
        {
            Map<String, PoseTransform> pose = new HashMap<>();

            scene.update(tick);
            skeleton.record();

            for (MineimatorSkeleton.Bone bone : skeleton.getBones())
            {
                PoseTransform transform = MineimatorTracks.createPose(bone.getRecording().getLast(), false, (texture) -> null);
                Vector3d pivot = bone.getPivot();

                transform.pivot.set((float) pivot.x, (float) pivot.y, (float) pivot.z);
                pose.put(bone.name, transform);

                if (stand != null && stand.drawn().containsKey(bone.name))
                {
                    pose.put(stand.drawn().get(bone.name), transform);
                }
            }

            return pose;
        };
    }

    private static boolean fails(String frames, MineimatorRig rig, String reason)
    {
        try
        {
            MineimatorFrames.read(frames, rig, "m.mimodel", false, "");

            return false;
        }
        catch (IllegalArgumentException exception)
        {
            return reason.equals(exception.getMessage());
        }
    }

    private static void checkEasings()
    {
        require(near(MineimatorEasing.of("easeinquad", null).at(0.5D), 0.25D, 0.0001D), "Ease in");
        require(near(MineimatorEasing.of("easeoutquad", null).at(0.5D), 0.75D, 0.0001D), "Ease out");
        require(MineimatorEasing.of("instant", null).at(0.99D) == 0D && MineimatorEasing.of("instant", null).at(1D) == 1D, "Instant");
        require(near(MineimatorEasing.of("bezier", new float[] {0F, 0F, 1F, 1F}).at(0.3D), 0.3D, 0.0001D), "A straight bezier");
        require(MineimatorEasing.of("bezier", new float[] {1F, 0F, 0F, 1F}).at(0.3D) < 0.1D, "A bezier that starts slowly");
    }

    private static void checkPlaces(MineimatorProject project, String places)
    {
        MineimatorScene scene = new MineimatorScene(project, Map.of("M", MineimatorRig.read(MODEL)), Map.of("C", MineimatorPivots.of(project.templates().get("C"), null)));

        for (String line : places.strip().split("\n"))
        {
            String[] words = line.trim().split(" ");

            scene.update(Double.parseDouble(words[0]));

            Matrix4d matrix = scene.get(words[1]).getMatrix();
            Vector3d[] columns = {matrix.getColumn(0, new Vector3d()), matrix.getColumn(2, new Vector3d()), matrix.getTranslation(new Vector3d())};

            for (int i = 0; i < 9; i++)
            {
                require(near(columns[i / 3].get(i % 3), Double.parseDouble(words[i + 2]), 0.001D), "Frame " + words[0] + " of " + words[1] + ": " + matrix);
            }
        }
    }

    /** Where a part is before it looks at something, where all of that would take it, and the pose that puts its bone somewhere. */
    private static void checkLimbs()
    {
        MineimatorProject project = MineimatorProjectReader.read(PROJECT.substring(0, PROJECT.indexOf("{\"id\":\"folder\"")) + """
            {"id":"goal","type":"cube","name":"","temp":"C","parent":"root","parent_tree_index":0,"default_values":{},"keyframes":{"0":{"POS_X":40,"POS_Y":-30,"POS_Z":12},"24":{"POS_X":-40,"POS_Z":50}}},
            {"id":"model","type":"model","name":"","temp":"M","parent":"root","parent_tree_index":1,"parts":["body","arm","hand"],"default_values":{},"keyframes":{"0":{"POS_X":10,"ROT_Z":45}}},
            {"id":"body","type":"bodypart","name":"","temp":"M","parent":"model","parent_tree_index":0,"part_of":"model","model_part_name":"body","default_values":{},"keyframes":{"0":{"ROT_X":15}}},
            {"id":"arm","type":"bodypart","name":"","temp":"M","parent":"body","parent_tree_index":0,"part_of":"model","model_part_name":"arm","default_values":{},"keyframes":{
                "0":{"ROT_X":-35,"LOOK_AT_TARGET":"goal","LOOK_AT_BLEND":0},"24":{"ROT_X":-35,"LOOK_AT_TARGET":"goal","LOOK_AT_BLEND":1}
            }},
            {"id":"hand","type":"bodypart","name":"","temp":"M","parent":"arm","parent_tree_index":0,"part_of":"model","model_part_name":"hand","default_values":{},"keyframes":{}}]}
            """, "file");
        MineimatorRig rig = MineimatorRig.read(MODEL);
        MineimatorScene scene = new MineimatorScene(project, Map.of("M", rig), Map.of());
        MineimatorNode owner = scene.get("model");
        MineimatorNode arm = scene.get("arm");
        MineimatorSkeleton skeleton = new MineimatorSkeleton(owner, rig, scene.getNodes().stream().filter((node) -> node.getOwner() == owner).toList(), null);
        MineimatorSkeleton.Bone bone = skeleton.getBone(arm);

        for (int frame = 0; frame <= project.getLastFrame(); frame++)
        {
            scene.update(frame);
            skeleton.record();

            Matrix4d drawn = arm.getDrawnFileMatrix();
            Matrix4d free = arm.getFreeFileMatrix();
            Matrix4d whole = arm.getCopiedFileMatrix(MineimatorValue.LOOK_AT_TARGET);

            require(drawn.equals(free, 0.0001D) == (frame == 0), "It looks more and more: " + frame);
            require(drawn.equals(whole, 0.0001D) == (frame == project.getLastFrame()), "And all of it at the end: " + frame);

            double[] recorded = bone.getRecording().getLast();

            for (Matrix4d place : List.of(drawn, free, whole))
            {
                Matrix4d world = bone.getWorld(place);

                require(bone.getWorld(bone.createPose(world, recorded, null), bone.getSpace()).equals(world, 0.0001D), "A pose puts the bone there: " + frame);
            }

            require(bone.getWorld(recorded, bone.getSpace()).equals(bone.getWorld(drawn), 0.0001D), "And the recorded one is where it is: " + frame);
        }

        require(bone.isHeldBy(skeleton.getBone(scene.get("body"))) && !skeleton.getBone(scene.get("body")).isHeldBy(bone), "What a bone hangs from");
    }

    /** What keyframes say at each frame is what was recorded, also where it changes at once, and whom an object follows at any moment is known. */
    private static void checkPlayed()
    {
        MineimatorProject project = MineimatorProjectReader.read(PROJECT.substring(0, PROJECT.indexOf("{\"id\":\"folder\"")) + """
            {"id":"a","type":"cube","name":"","temp":"C","parent":"root","parent_tree_index":0,"default_values":{},"keyframes":{"0":{"POS_X":4}}},
            {"id":"b","type":"cube","name":"","temp":"C","parent":"root","parent_tree_index":1,"default_values":{},"keyframes":{"0":{"POS_Y":8}}},
            {"id":"c","type":"cube","name":"","temp":"C","parent":"root","parent_tree_index":2,"default_values":{},"keyframes":{
                "0":{"POS_TARGET":"a","COPY_POS_BLEND":1,"TRANSITION":"easeinquad"},"10":{"POS_TARGET":null,"COPY_POS_BLEND":0.2},"20":{"POS_TARGET":"b","COPY_POS_BLEND":0.7}
            }}]}
            """, "file");
        MineimatorScene scene = new MineimatorScene(project, Map.of(), Map.of());
        MineimatorNode node = scene.get("c");
        MineimatorRecording amount = MineimatorRecording.ofNumber(node, 0.001D);
        MineimatorRecording followed = MineimatorRecording.ofChoice(node);
        MineimatorPlaces places = MineimatorPlaces.of(node);
        List<double[]> expected = new ArrayList<>();
        List<Matrix4d> matrices = new ArrayList<>();

        require(List.copyOf(node.getTargets(MineimatorValue.POS_TARGET)).equals(List.of(scene.get("a"), scene.get("b"))), "All the ones it follows");
        require(node.getTargets(MineimatorValue.ROT_TARGET).isEmpty(), "It takes the turn of nobody");

        for (int frame = 0; frame <= project.getLastFrame(); frame++)
        {
            scene.update(frame);

            double[] value = {node.get(MineimatorValue.COPY_POS_BLEND), node.getTarget(MineimatorValue.POS_TARGET) == null ? -1D : node.getTarget(MineimatorValue.POS_TARGET) == scene.get("a") ? 0D : 1D};
            Matrix4d matrix = MineimatorPlacement.toBlocks(MineimatorPlacement.toFile(node.getMatrix()));

            amount.add(value[0]);
            followed.add(value[1]);
            places.add(new Matrix4d(matrix));
            expected.add(value);
            matrices.add(matrix);
        }

        for (int frame = 0; frame < expected.size(); frame++)
        {
            require(near(amount.at(amount.getKeys(), frame)[0], expected.get(frame)[0], 0.002D), "The amount at the frame " + frame);
            require(followed.at(followed.getKeys(), frame)[0] == expected.get(frame)[1], "Whom it follows at the frame " + frame);
            require(places.play().apply(frame).equals(matrices.get(frame), 0.01D), "The place at the frame " + frame);
        }
    }

    /** What is stretched after a turn is a turn inside of a transform, and it goes on from one frame to the next. */
    private static void checkSkew(MineimatorProject project)
    {
        MineimatorPlaces places = MineimatorPlaces.of(new MineimatorScene(project, Map.of(), Map.of()).getNodes().get(0));
        double[] last = null;

        for (int i = 0; i < 48; i++)
        {
            Matrix4d skewed = new Matrix4d().translation(i, 2D, 3D).rotateY(i * 0.05D).scale(0.3D, 1.8D, 0.3D).rotateZYX(0.4D, i * 0.1D, 0.5D);

            places.add(skewed);

            double[] around = places.getAround().getLast();
            double[] inside = places.getInside().getLast();

            require(createPlace(around).mul(createPlace(inside)).equals(skewed, 0.0001D), "A skewed place at " + i);

            for (int j = 6; last != null && j < 9; j++)
            {
                require(near(around[j], last[j], 0.0001D), "The axes it is stretched along change at " + i);
            }

            last = around;
        }

        require(!places.isStraight(), "A skewed place is noticed");
    }

    private static Matrix4d createPlace(double[] value)
    {
        return new Matrix4d().translation(value[0], value[1], value[2]).rotateZYX(value[5], value[4], value[3]).scale(value[6], value[7], value[8]);
    }

    /** The bones of the model, with the pose that comes out of the project, are where the parts are. */
    private static void checkBones(MineimatorProject project, boolean straight) throws Exception
    {
        MineimatorRig rig = MineimatorRig.read(MODEL);
        MineimatorScene scene = new MineimatorScene(project, Map.of("M", rig), Map.of());
        MineimatorNode owner = scene.get("model");
        List<MineimatorNode> parts = scene.getNodes().stream().filter((node) -> node.getOwner() == owner).toList();
        MineimatorSkeleton skeleton = new MineimatorSkeleton(owner, rig, parts, null);
        Model model = MineimatorModelReader.read(MODEL.getBytes(StandardCharsets.UTF_8), new MolangParser(), null).model();

        for (int frame = 0; frame <= project.getLastFrame(); frame++)
        {
            scene.update(frame);
            skeleton.record();

            if (!straight)
            {
                continue;
            }

            Pose pose = new Pose();

            for (MineimatorSkeleton.Bone bone : skeleton.getBones())
            {
                pose.transforms.put(bone.name, MineimatorTracks.createPose(getValue(bone, frame), false, (texture) -> null));
            }

            model.resetPose();
            model.applyPose(pose);

            CubicMatrixRenderer renderer = new CubicMatrixRenderer(model);

            CubicRenderer.processRenderModel(renderer, null, new MatrixStack(), model);

            for (MineimatorSkeleton.Bone bone : skeleton.getBones())
            {
                ModelGroup group = model.getGroup(bone.name);
                Matrix4f bend = group.createBendMatrix();
                Matrix4f held = new Matrix4f(renderer.matrices.get(group.index)).mul(bend == null ? new Matrix4f() : bend);
                Vector3f pivot = new Vector3f(group.current.pivot).div(16F);
                Matrix4d placed = MineimatorPlacement.toBlocks(skeleton.getForm()).rotateY(Math.PI).mul(new Matrix4d(held)).translate(pivot.x, pivot.y, pivot.z).rotateY(Math.PI);

                require(placed.equals(MineimatorPlacement.toBlocks(bone.createHold()), 0.001D), "Frame " + frame + " of the bone " + bone.name + ": " + placed);
            }
        }

        require(skeleton.isStraight() == straight, "What a bone cannot say is noticed");
    }

    /** A part that does not take the scale of the one above keeps its size, and its place still follows it. */
    private static void checkOwnScale() throws Exception
    {
        JsonObject state = new JsonObject();

        state.addProperty("INHERIT_SCALE", false);

        Matrix4f with = getHand(Map.of());
        Matrix4f without = getHand(Map.of("hand", state));
        Vector3f size = without.getScale(new Vector3f());

        require(with.getScale(new Vector3f()).y < 0.5F, "A part takes the scale of the one above");
        require(size.equals(new Vector3f(1F), 0.001F), "A part keeps its own size: " + size);
        require(with.getTranslation(new Vector3f()).equals(without.getTranslation(new Vector3f()), 0.001F), "Its place follows the one above");
    }

    /** Where the pivot of the hand is, with the arm squashed. */
    private static Matrix4f getHand(Map<String, JsonObject> states) throws Exception
    {
        Model model = MineimatorModelReader.read(MODEL.getBytes(StandardCharsets.UTF_8), new MolangParser(), null, states, (name) -> null).model();
        CubicMatrixRenderer renderer = new CubicMatrixRenderer(model);
        ModelGroup hand = model.getGroup("hand");
        Vector3f pivot = new Vector3f(hand.initial.pivot).div(16F);

        model.resetPose();
        model.getGroup("arm").current.scale.y = 0.4F;
        CubicRenderer.processRenderModel(renderer, null, new MatrixStack(), model);

        return new Matrix4f(renderer.matrices.get(hand.index)).translate(pivot);
    }

    /** The recording at a frame, without the keyframes it would be saved as. */
    private static double[] getValue(MineimatorSkeleton.Bone bone, int frame)
    {
        return bone.getRecording().getKeys(frame, frame).get(0).value();
    }

    private static boolean near(double a, double b, double tolerance)
    {
        return Math.abs(a - b) <= tolerance;
    }

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
