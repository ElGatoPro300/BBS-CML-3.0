import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelQuad;
import mchorse.bbs_mod.cubic.data.model.ModelRenderOrder;
import mchorse.bbs_mod.cubic.data.model.ModelVertex;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.models.mineimator.MineimatorModelReader;
import mchorse.bbs_mod.models.mineimator.MineimatorObjectState;
import mchorse.bbs_mod.models.scene.SceneImportPlan;
import mchorse.bbs_mod.utils.pose.Pose;

import org.joml.Vector2f;
import org.joml.Vector3f;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

public class MineimatorCheck
{
    public static void main(String[] args) throws Exception
    {
        geometry();
        objectState();
        orientationAndLayers();
        cornerNumbering();
        inheritedBends();
        for (String arg : args) real(Path.of(arg));
        System.out.println("PASS: Mine-imator scale/UV separation, sculpted vertices, contours, face visibility, inversion, materials, rest bends, object pose and dependency collection");
    }

    private static void orientationAndLayers()
    {
        String json = """
            {"texture_size":[16,16],"parts":[{"name":"rotation","position":[0,0,0],"rotation":[90,0,90],
            "parts":[{"name":"point","position":[1,0,0]}]}]}
            """;
        Vector3f point = read(json,null).getGroup("point").initial.pivot;
        near(point.x,0F); near(point.y,0F); near(point.z,-1F);

        String object = """
            {"timelines":[{"id":"actor","type":"model"},
            {"model_part_name":"mask","part_of":"actor","depth":0},
            {"model_part_name":"iris","part_of":"actor","depth":-6},
            {"model_part_name":"head","part_of":"actor","depth":0}]}
            """;
        String model = """
            {"texture_size":[16,16],"parts":[{"name":"head","position":[0,0,0],
            "parts":[{"name":"iris","position":[0,0,0]},{"name":"mask","position":[0,0,0],"color_alpha":0.01}]}]}
            """;
        Model ordered = MineimatorModelReader.read(model.getBytes(StandardCharsets.UTF_8),new MolangParser(),null,MineimatorObjectState.read(object.getBytes(StandardCharsets.UTF_8))).model();
        require(((ModelRenderOrder) ordered).getRenderOrder().stream().map(group -> group.id).toList().equals(List.of("iris","mask","head")),"Timeline order must break equal-depth ties for alpha masks");
    }

    private static void cornerNumbering()
    {
        int[][] expectedCorners = {{0,0,2},{2,0,2},{2,0,0},{0,0,0},{0,2,2},{2,2,2},{2,2,0},{0,2,0}};
        for (int corner = 0; corner < 8; corner++)
        {
            String json = "{\"texture_size\":[16,16],\"parts\":[{\"name\":\"cube\",\"position\":[0,0,0],\"shapes\":[{\"type\":\"block\",\"from\":[0,0,0],\"to\":[2,2,2],\"uv\":[2,2],\"vert"+(corner+1)+"\":[0.25,0.5,0.75]}]}]}";
            ModelCube cube = read(json,null).getGroup("cube").cubes.getFirst();
            int[] coordinates = expectedCorners[corner];
            Vector3f expected = new Vector3f(coordinates[0]+0.25F,coordinates[1]+0.5F,coordinates[2]+0.75F).mul(-1F/16F,1F/16F,-1F/16F);
            long matches = cube.quads.stream().flatMap(quad -> quad.vertices.stream()).filter(vertex -> vertex.vertex.distance(expected)<0.0001F).count();
            require(matches==3,"Each sculpted corner belongs to exactly three faces: vert"+(corner+1));
        }
    }

    private static void inheritedBends()
    {
        String json = """
            {"texture_size":[16,16],"parts":[{"name":"parent","position":[0,0,0],
            "bend":{"axis":"z","part":"upper","offset":0,"size":1,"angle":30},
            "parts":[{"name":"child","position":[0,0,0],"bend":{"axis":"z","part":"upper","offset":0,"size":1,"angle":15,"inherit_bend":true},
            "shapes":[{"type":"plane","from":[0,2,0],"to":[1,3,0],"uv":[0,0]}]}]}]}
            """;
        Model model = read(json,null);
        Vector3f expected = new Vector3f(2F*(float)Math.sin(Math.toRadians(75D)),2F*(float)Math.cos(Math.toRadians(75D)),0F).div(16F);
        require(model.getGroup("child").cubes.getFirst().quads.stream().flatMap(quad -> quad.vertices.stream()).anyMatch(vertex -> vertex.vertex.distance(expected)<0.0001F),"Child inherits raw parent bend before applying limits/inversion");
    }

    private static Model read(String json, BufferedImage image)
    {
        return MineimatorModelReader.read(json.getBytes(StandardCharsets.UTF_8),new MolangParser(),image).model();
    }

    private static void geometry()
    {
        String source = """
            {"texture_size":[32,32],"scale":[0.5,0.5,0.5],"parts":[{"name":"part","position":[2,0,0],"scale":[2,3,4],"shapes":[
            {"type":"block","from":[0,0,0],"to":[4,4,4],"uv":[4,4],"scale":[0.5,0.5,0.5]}]}]}
            """;
        Model model = read(source,null);
        ModelCube cube = model.getGroup("part").cubes.getFirst();
        Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
        Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);
        for (ModelQuad quad : cube.quads) for (ModelVertex vertex : quad.vertices) { min.min(vertex.vertex); max.max(vertex.vertex); }
        near(min.x,-3F/16F); near(max.x,-1F/16F); near(max.y,3F/16F); near(min.z,-4F/16F);
        float minUV = cube.quads.getFirst().vertices.stream().map(v -> v.uv.x).min(Float::compare).orElseThrow();
        near(minUV,12F/32F);
        checkFaceUV(cube,0,12F,4F,16F,8F);
        checkFaceUV(cube,1,8F,4F,12F,8F);
        checkFaceUV(cube,2,4F,4F,8F,8F);
        checkFaceUV(cube,3,0F,4F,4F,8F);
        checkFaceUV(cube,4,4F,0F,8F,4F);
        checkFaceUV(cube,5,8F,0F,12F,4F);
        Model fractional = read(source.replace("[4,4,4]","[4.5,4,4]"),null);
        ModelQuad fractionalFace = fractional.getGroup("part").cubes.getFirst().quads.getFirst();
        float uvSpan = Math.abs(fractionalFace.vertices.get(0).uv.x-fractionalFace.vertices.get(1).uv.x);
        near(uvSpan,4.5F/32F);
        Model sculpt = read(source.replace("\"scale\":[0.5,0.5,0.5]}]", "\"scale\":[0.5,0.5,0.5],\"vert1\":[1,0,0]}]"),null);
        boolean changed = false;
        for (int q = 0; q < cube.quads.size(); q++) for (int v = 0; v < 4; v++) changed |= cube.quads.get(q).vertices.get(v).vertex.distance(sculpt.getGroup("part").cubes.getFirst().quads.get(q).vertices.get(v).vertex) > 0.001F;
        require(changed,"Vertex offsets must affect the mesh");

        BufferedImage image = new BufferedImage(2,2,BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0,0,0xFFFFFFFF);
        String plane = """
            {"texture_size":[2,2],"parts":[{"name":"plane","position":[0,0,0],"shapes":[
            {"type":"plane","from":[0,0,0],"to":[2,2,0],"uv":[0,0],"3d":true}]}]}
            """;
        ModelCube extrusion = read(plane,image).getGroup("plane").cubes.getFirst();
        require(extrusion.quads.size()==6,"Only four contour walls around one opaque pixel, plus two caps");
        for (int i = 2; i < 6; i++)
        {
            ModelQuad wall = extrusion.quads.get(i);
            Vector2f du = new Vector2f(wall.vertices.get(1).uv).sub(wall.vertices.get(0).uv);
            Vector2f dv = new Vector2f(wall.vertices.get(2).uv).sub(wall.vertices.get(0).uv);
            require(Math.abs(du.x*dv.y-du.y*dv.x)>0F,"Contour wall tangent basis");
        }
        for (int i = 2; i < 6; i++) for (ModelVertex v : extrusion.quads.get(i).vertices) { require(v.vertex.x >= -1F/16F-0.0001F,"Transparent columns must not extrude"); require(v.vertex.y>=1F/16F-0.0001F,"Transparent rows must not extrude"); }
        String flat = plane.replace("\"3d\":true","\"hide_back\":true");
        ModelCube face = read(flat,image).getGroup("plane").cubes.getFirst();
        ModelCube inverted = read(flat.replace("\"hide_back\":true","\"hide_back\":true,\"invert\":true"),image).getGroup("plane").cubes.getFirst();
        require(face.quads.size()==1,"Hidden plane face");
        near(face.quads.getFirst().normal.z,-1F);
        near(face.quads.getFirst().normal.dot(inverted.quads.getFirst().normal),-1F);

        String bend = """
            {"texture_size":[16,16],"parts":[{"name":"bent","position":[0,0,0],"bend":{"part":"upper","offset":0,"size":2,"axis":"z","angle":90},
            "shapes":[{"type":"plane","from":[0,2,0],"to":[1,3,0],"uv":[0,0]}],"parts":[{"name":"child","position":[0,2,0]}]}]}
            """;
        Model bent = read(bend,null);
        near(bent.getGroup("child").initial.pivot.x,2F);
        near(bent.getGroup("child").initial.pivot.y,0F);
        Model unlocked = read(bend.replace("\"name\":\"child\"","\"name\":\"child\",\"lock_bend\":false"),null);
        near(unlocked.getGroup("child").initial.pivot.x,0F);
        near(unlocked.getGroup("child").initial.pivot.y,2F);
    }

    private static void checkFaceUV(ModelCube cube, int index, float u0, float v0, float u1, float v1)
    {
        Vector2f min = new Vector2f(Float.POSITIVE_INFINITY);
        Vector2f max = new Vector2f(Float.NEGATIVE_INFINITY);
        for (ModelVertex vertex : cube.quads.get(index).vertices) { min.min(vertex.uv); max.max(vertex.uv); }
        near(min.x,u0/32F); near(min.y,v0/32F); near(max.x,u1/32F); near(max.y,v1/32F);
    }

    private static void objectState()
    {
        String object = """
            {"templates":[{"model":"resource"}],"resources":[{"id":"resource","filename":"model.mimodel"}],"timelines":[
            {"id":"actor","type":"model","keyframes":{}},
            {"model_part_name":"face","part_of":"actor","default_values":{"VISIBLE":true,"ROT_Y":3},"keyframes":{"0":{"VISIBLE":false,"ROT_Y":7},"5":{"VISIBLE":true}}},
            {"model_part_name":"face","part_of":"other","default_values":{"VISIBLE":true}}]}
            """;
        byte[] bytes = object.getBytes(StandardCharsets.UTF_8);
        require(MineimatorObjectState.modelFile(bytes).equals("model.mimodel"),"Referenced resource");
        Map<String,JsonObject> state = MineimatorObjectState.read(bytes);
        require(!state.get("face").get("VISIBLE").getAsBoolean(),"Frame zero takes precedence; other instances ignored");
        near(state.get("face").get("ROT_Y").getAsFloat(),7F);
        String model = """
            {"texture_size":[16,16],"parts":[{"name":"face","position":[0,0,0],"color_alpha":0.2,"color_blend":"#804020",
            "parts":[{"name":"child","position":[0,0,0]}]}]}
            """;
        Model result = MineimatorModelReader.read(model.getBytes(StandardCharsets.UTF_8),new MolangParser(),null,state).model();
        require(!result.getGroup("face").visible && !result.getGroup("child").visible,"Visibility inheritance");
        result.getGroup("face").reset();
        near(result.getGroup("face").color.a,0.2F);
        near(result.getGroup("face").color.r,128F/255F);
        Pose pose = new Pose();
        pose.get("face").color.set(1F,1F,1F,0.5F);
        result.applyPose(pose);
        near(result.getGroup("face").color.a,0.1F);
    }

    private static void real(Path file) throws Exception
    {
        Path modelFile = file;
        Map<String,JsonObject> states = Map.of();
        if (file.toString().endsWith(".miobject"))
        {
            byte[] object = Files.readAllBytes(file);
            states = MineimatorObjectState.read(object);
            modelFile = file.getParent().resolve(MineimatorObjectState.modelFile(object));
            SceneImportPlan plan = SceneImportPlan.collect(file);
            require(plan.files().contains(modelFile.toAbsolutePath()),"Object must collect referenced model");
        }
        byte[] bytes = Files.readAllBytes(modelFile);
        JsonObject doc = JsonParser.parseString(new String(bytes,StandardCharsets.UTF_8)).getAsJsonObject();
        BufferedImage image = ImageIO.read(modelFile.getParent().resolve(doc.get("texture").getAsString()).toFile());
        Model model = MineimatorModelReader.read(bytes,new MolangParser(),image,states).model();
        int quads = 0;
        for (ModelGroup group : model.getAllGroups())
        {
            group.reset();
            for (ModelCube cube : group.cubes) for (ModelQuad quad : cube.quads)
            {
                quads++;
                require(quad.normal.isFinite(),"Finite normal");
                for (ModelVertex vertex : quad.vertices) require(vertex.vertex.isFinite() && vertex.uv.isFinite(),"Finite geometry");
            }
        }
        require(quads>0,"Actual model geometry");
        if (file.toString().contains("EvilNeuro") && !states.isEmpty()) require(!model.getGroup("cat_tail").visible && !model.getGroup("MouthBend").visible,"EvilNeuro alternative parts");
        if (file.toString().contains("EvilNeuro") && !states.isEmpty())
        {
            List<ModelGroup> order = ((ModelRenderOrder) model).getRenderOrder();
            require(order.indexOf(model.getGroup("R_Iris")) < order.indexOf(model.getGroup("Alpha")),"Iris precedes eye cutout");
            require(order.indexOf(model.getGroup("Alpha")) < order.indexOf(model.getGroup("Head")),"Eye cutout precedes opaque head");
        }
        System.out.println(file.getFileName()+": "+model.getAllGroups().size()+" groups, "+quads+" quads, "+states.size()+" imported pose entries");
    }

    private static void near(float actual, float expected)
    {
        require(Math.abs(actual-expected)<0.0001F,"Expected "+expected+", got "+actual);
    }

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }
}
