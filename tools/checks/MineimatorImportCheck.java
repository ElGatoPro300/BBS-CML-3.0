import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.CubicMatrixRenderer;
import mchorse.bbs_mod.cubic.render.CubicRenderer;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorEasing;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPivots;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPlacement;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorScene;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorSkeleton;
import mchorse.bbs_mod.film.converter.io.mineimator.MineimatorTracks;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.models.mineimator.MineimatorModelReader;
import mchorse.bbs_mod.models.mineimator.MineimatorRig;
import mchorse.bbs_mod.utils.pose.Pose;

import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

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

    public static void main(String[] args) throws Exception
    {
        MineimatorProject project = MineimatorProjectReader.read(PROJECT, "file");

        checkReader(project);
        checkEasings();
        checkPlaces(project);
        checkBones(MineimatorProjectReader.read(PROJECT.replace("\"SCA_X\":2", "\"SCA_X\":1"), "file"), true);
        /* The folder stretches what turns inside of it, which a bone cannot say */
        checkBones(project, false);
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

    private static void checkEasings()
    {
        require(near(MineimatorEasing.of("easeinquad", null).at(0.5D), 0.25D, 0.0001D), "Ease in");
        require(near(MineimatorEasing.of("easeoutquad", null).at(0.5D), 0.75D, 0.0001D), "Ease out");
        require(MineimatorEasing.of("instant", null).at(0.99D) == 0D && MineimatorEasing.of("instant", null).at(1D) == 1D, "Instant");
        require(near(MineimatorEasing.of("bezier", new float[] {0F, 0F, 1F, 1F}).at(0.3D), 0.3D, 0.0001D), "A straight bezier");
        require(MineimatorEasing.of("bezier", new float[] {1F, 0F, 0F, 1F}).at(0.3D) < 0.1D, "A bezier that starts slowly");
    }

    private static void checkPlaces(MineimatorProject project)
    {
        MineimatorScene scene = new MineimatorScene(project, Map.of("M", MineimatorRig.read(MODEL)), Map.of("C", MineimatorPivots.of(project.templates().get("C"), null)));

        for (String line : PLACES.strip().split("\n"))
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
                pose.transforms.put(bone.name, MineimatorTracks.createPose(getValue(bone, frame), (texture) -> null));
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
