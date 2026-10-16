import mchorse.bbs_mod.bobj.BOBJSkinning;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.models.fbx.FbxSceneReader;
import mchorse.bbs_mod.models.gltf.GltfBuffers;
import mchorse.bbs_mod.models.gltf.GltfSceneReader;
import mchorse.bbs_mod.models.mineimator.MineimatorModelReader;
import mchorse.bbs_mod.models.scene.ModelScene;
import mchorse.bbs_mod.models.scene.PolygonTriangles;
import mchorse.bbs_mod.models.scene.SceneAnimation;
import mchorse.bbs_mod.models.scene.SceneImportPlan;
import mchorse.bbs_mod.models.scene.SceneMaterialImages;
import mchorse.bbs_mod.models.scene.SceneMeshCompiler;
import mchorse.bbs_mod.models.scene.SceneRig;

import org.joml.Matrix4f;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayInputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

/** Numerical and structural import checks, including real models supplied as optional arguments. */
public class SceneFormatsCheck
{
    public static void main(String[] args) throws Exception
    {
        accessors();
        interpolation();
        gltf();
        fbx();
        mineimator();
        skinAndPose();
        materials();

        for (String argument : args)
        {
            Path file = Path.of(argument).toAbsolutePath();
            if (file.toString().endsWith(".mimodel") || file.toString().endsWith(".miobject"))
            {
                require(!MineimatorModelReader.read(Files.readAllBytes(file), new MolangParser(), null).model().getAllGroups().isEmpty(), "Real Mine-imator file");
                System.out.println("Real Mine-imator: " + file.getFileName());
                continue;
            }
            ModelScene scene = file.toString().toLowerCase().endsWith(".fbx")
                ? FbxSceneReader.read(Files.readAllBytes(file), name -> Files.readAllBytes(file.getParent().resolve(name)))
                : GltfSceneReader.read(Files.readAllBytes(file), name -> Files.readAllBytes(file.getParent().resolve(name)));
            verify(scene);
            System.out.println("Real scene: " + file.getFileName() + ", " + scene.primitives().size() + " material primitives, " + scene.nodes().size() + " nodes, " + scene.clips().size() + " animations, " + scene.skins().size() + " skins, " + scene.primitives().stream().mapToInt(p -> p.morphs().size()).sum() + " morph partitions");
        }

        System.out.println("PASS: accessor normalization/stride/sparse, quaternion/step/cubic interpolation, glTF/GLB/SNB, FBX, Mine-imator, skin and morph compilation");
    }

    private static void accessors() throws Exception
    {
        byte[] bytes = new byte[] {0, 127, (byte) 255, 0, 64, (byte) 255, 0, 0, 1, 32, 64, (byte) 128};
        JsonObject document = JsonParser.parseString("""
            {"buffers":[{"byteLength":12}],"bufferViews":[{"buffer":0,"byteLength":8,"byteStride":4},
            {"buffer":0,"byteOffset":8,"byteLength":1},{"buffer":0,"byteOffset":9,"byteLength":3}],
            "accessors":[{"bufferView":0,"componentType":5121,"normalized":true,"count":2,"type":"VEC3",
            "sparse":{"count":1,"indices":{"bufferView":1,"componentType":5121},"values":{"bufferView":2}}}]}
            """).getAsJsonObject();
        float[] decoded = new GltfBuffers(document, bytes, path -> null).floats(0);
        near(decoded[1], 127F / 255F);
        near(decoded[2], 1F);
        near(decoded[3], 32F / 255F);
        near(decoded[5], 128F / 255F);
    }

    private static void interpolation()
    {
        float[] output = new float[4];
        SceneAnimation.sample(new ModelScene.Track(0, "rotation", "LINEAR", new float[] {0F, 1F}, new float[] {0F, 0F, 0F, 1F, 0F, 1F, 0F, 0F}, 4), 0.5F, output);
        near(output[1], (float) Math.sqrt(0.5D));
        SceneAnimation.sample(new ModelScene.Track(0, "weights", "STEP", new float[] {0F, 1F}, new float[] {0F, 1F}, 1), 0.9F, output);
        near(output[0], 0F);
        SceneAnimation.sample(new ModelScene.Track(0, "weights", "CUBICSPLINE", new float[] {0F, 1F}, new float[] {0F, 0F, 1F, 1F, 1F, 0F}, 1), 0.5F, output);
        near(output[0], 0.5F);
    }

    private static void gltf() throws Exception
    {
        ByteBuffer data = ByteBuffer.allocate(80).order(ByteOrder.LITTLE_ENDIAN);
        for (float value : new float[] {0F, 0F, 0F, 1F, 0F, 0F, 0F, 1F, 0F}) data.putFloat(value);
        for (float value : new float[] {0F, 0F, 1F, 0F, 0F, 1F, 0F, 0F, 1F}) data.putFloat(value);
        data.putFloat(0F).putFloat(1F);
        String json = """
            {"asset":{"version":"2.0"},"buffers":[{"byteLength":80,"uri":"data:application/octet-stream;base64,%s"}],
            "bufferViews":[{"buffer":0,"byteLength":36},{"buffer":0,"byteOffset":36,"byteLength":36},{"buffer":0,"byteOffset":72,"byteLength":8}],
            "accessors":[{"bufferView":0,"componentType":5126,"count":3,"type":"VEC3"},
            {"bufferView":1,"componentType":5126,"count":3,"type":"VEC3"},{"bufferView":2,"componentType":5126,"count":2,"type":"SCALAR"}],
            "nodes":[{"name":"mesh","mesh":0},{"name":"bone","translation":[0,0,0]}],
            "meshes":[{"weights":[0.25],"extras":{"targetNames":["smile"]},"primitives":[{"attributes":{"POSITION":0},"targets":[{"POSITION":1}]}]}]}
            """.formatted(Base64.getEncoder().encodeToString(data.array()));
        ModelScene scene = GltfSceneReader.read(json.getBytes(StandardCharsets.UTF_8), path -> null);
        near(scene.nodes().getFirst().weights()[0], 0.25F);
        require(scene.primitives().getFirst().morphs().containsKey("smile"), "Morph name");
        verify(scene);
        ModelScene snb = GltfSceneReader.read(("{\"format\":\"bbs_snb\",\"scene\":" + json + "}").getBytes(StandardCharsets.UTF_8), path -> null);
        require(snb.primitives().size() == 1, "SNB scene");
        JsonObject document = JsonParser.parseString(json).getAsJsonObject();
        document.getAsJsonArray("buffers").get(0).getAsJsonObject().remove("uri");
        byte[] encoded = document.toString().getBytes(StandardCharsets.UTF_8);
        int jsonSize = (encoded.length + 3) / 4 * 4;
        ByteBuffer glb = ByteBuffer.allocate(12 + 8 + jsonSize + 8 + data.capacity()).order(ByteOrder.LITTLE_ENDIAN);
        glb.putInt(0x46546C67).putInt(2).putInt(glb.capacity()).putInt(jsonSize).putInt(0x4E4F534A).put(encoded);
        while (glb.position() < 20 + jsonSize) glb.put((byte) 32);
        glb.putInt(data.capacity()).putInt(0x004E4942).put(data.array());
        verify(GltfSceneReader.read(glb.array(), path -> null));
        Path folder = Files.createTempDirectory("bbs-scene-import-");
        Path source = folder.resolve("source");
        Files.createDirectories(source.resolve("buffers"));
        document.getAsJsonArray("buffers").get(0).getAsJsonObject().addProperty("uri", "buffers/scene.bin");
        Files.write(source.resolve("buffers/scene.bin"), data.array());
        Files.writeString(source.resolve("scene.gltf"), document.toString());
        SceneImportPlan plan = SceneImportPlan.collect(source.resolve("scene.gltf"));
        Path copied = plan.copyTo(folder.resolve("models"));
        require(Files.exists(copied.getParent().resolve("buffers/scene.bin")), "Import lost binary dependency");
        require(!plan.copyTo(folder.resolve("models")).equals(copied), "Import overwrote existing model");
        verify(GltfSceneReader.read(Files.readAllBytes(copied), path -> Files.readAllBytes(copied.getParent().resolve(path))));
    }

    private static void fbx() throws Exception
    {
        String ascii = """
            ; Minimal ASCII FBX fixture
            Objects: {
              Model: 1, "Model::Mesh", "Mesh" {
                Properties70: {
                  P: "Lcl Translation", "Lcl Translation", "", "A", 100, 0, 0
                }
              }
              Geometry: 2, "Geometry::Triangle", "Mesh" {
                Vertices: *9 { a: 0,0,0,100,0,0,0,100,0 }
                PolygonVertexIndex: *3 { a: 0,1,-3 }
              }
              AnimationStack: 10, "AnimStack::move", "" { }
              AnimationLayer: 11, "AnimLayer::base", "" { }
              AnimationCurveNode: 12, "AnimCurveNode::T", "" { }
              AnimationCurve: 13, "AnimCurve::X", "" {
                KeyTime: *2 { a: 0,46186158000 }
                KeyValueFloat: *2 { a: 100,200 }
              }
              Deformer: 20, "Deformer::morphs", "BlendShape" { }
              Deformer: 21, "Deformer::smile", "BlendShapeChannel" {
                Properties70: {
                  P: "DeformPercent", "Number", "", "A", 25
                }
              }
              Geometry: 22, "Geometry::smile", "Shape" {
                Indexes: *1 { a: 0 }
                Vertices: *3 { a: 0,0,100 }
              }
            }
            Connections: {
              C: "OO", 2, 1
              C: "OO", 1, 0
              C: "OO", 11, 10
              C: "OO", 12, 11
              C: "OP", 12, 1, "Lcl Translation"
              C: "OP", 13, 12, "d|X"
              C: "OO", 20, 2
              C: "OO", 21, 20
              C: "OO", 22, 21
            }
            """;
        ModelScene scene = FbxSceneReader.read(ascii.getBytes(StandardCharsets.UTF_8), path -> null);
        require(scene.primitives().size() == 1, "FBX triangle");
        near(scene.nodes().get(1).local().m30(), 1F);
        near(scene.primitives().getFirst().positions()[3], 1F);
        require(scene.clips().size() == 1, "FBX animation stack");
        near(scene.clips().getFirst().duration(), 1F);
        SceneRig rig = new SceneRig(scene);
        rig.apply(scene.clips().getFirst(), 0.5F, 1F);
        near(rig.bone(1).relBoneMat.m30(), 1.5F);
        near(scene.primitives().getFirst().morphs().get("smile").positions()[2], 1F);
        near(scene.nodes().get(scene.primitives().getFirst().node()).weights()[0], 0.25F);
        List<Integer> triangles = PolygonTriangles.triangulate(new double[] {0D, 0D, 0D, 2D, 0D, 0D, 2D, 2D, 0D, 1D, 1D, 0D, 0D, 2D, 0D}, new int[] {0, 1, 2, 3, 4}, 0, 4);
        require(triangles.size() == 9, "Concave polygon triangulation");
        verify(scene);
    }

    private static void mineimator()
    {
        String json = """
            {"texture_size":[64,64],"parts":[{"name":"body","position":[1,2,3],"shapes":[
            {"type":"cube","from":[0,0,0],"to":[8,8,8],"uv":[8,8]},
            {"type":"plane","from":[0,0,0],"to":[8,8,0],"uv":[0,0],"3d":true}],
            "parts":[{"name":"head","position":[0,8,0]}]}]}
            """;
        MineimatorModelReader.Result result = MineimatorModelReader.read(json.getBytes(StandardCharsets.UTF_8), new MolangParser(), null);
        require(result.model().getAllGroups().size() == 2, "Mine-imator hierarchy");
        require(result.model().topGroups.getFirst().cubes.size() == 2, "Mine-imator cube/plane");
        near(result.model().topGroups.getFirst().initial.pivot.x, -1F);
        near(result.model().topGroups.getFirst().cubes.get(1).size.z, 1F);
    }

    private static void verify(ModelScene scene)
    {
        require(!scene.primitives().isEmpty(), "No scene geometry");
        SceneRig rig = new SceneRig(scene);

        for (int pose = -1; pose < Math.min(2, scene.clips().size()); pose++)
        {
            rig.reset();
            if (pose >= 0) rig.apply(scene.clips().get(pose), scene.clips().get(pose).duration() * 0.5F, 1F);
            rig.armature().setupMatrices();

            for (ModelScene.Primitive primitive : scene.primitives())
            {
                SceneMeshCompiler.Mesh mesh = SceneMeshCompiler.compile(primitive, scene, rig);
                SceneMeshCompiler.updatePalette(mesh, scene, rig);
                BOBJSkinning skinning = new BOBJSkinning(mesh.data().posData, mesh.data().normData, mesh.data().boneIndexData, mesh.data().weightData);
                skinning.updatePose(mesh.data().mesh.armature.matrices);
                float[] positions = new float[mesh.data().posData.length];
                float[] normals = new float[mesh.data().normData.length];
                skinning.deform(positions, normals);
                for (float value : positions) require(Float.isFinite(value), "Non-finite imported geometry");
                for (float value : normals) require(Float.isFinite(value), "Non-finite imported normal");
            }
        }
    }

    private static void skinAndPose()
    {
        float[] positions = {0F, 0F, 0F, 1F, 0F, 0F, 0F, 1F, 0F};
        ModelScene.Primitive primitive = new ModelScene.Primitive(0, 0, -1, positions, new float[0], new float[6], new int[] {0, 1, 2},
            new int[12], new float[] {1F, 0F, 0F, 0F, 1F, 0F, 0F, 0F, 1F, 0F, 0F, 0F}, Map.of());
        ModelScene.Clip clip = new ModelScene.Clip("move", List.of(new ModelScene.Track(1, "translation", "LINEAR", new float[] {0F, 1F}, new float[] {1F, 0F, 0F, 3F, 0F, 0F}, 3)), 1F);
        ModelScene scene = new ModelScene(List.of(new ModelScene.Node("mesh", -1, new Matrix4f(), new float[0]),
            new ModelScene.Node("joint", 2, new Matrix4f().translation(1F, 0F, 0F), new float[0]),
            new ModelScene.Node("parent", -1, new Matrix4f().translation(2F, 0F, 0F), new float[0])), List.of(primitive),
            List.of(new ModelScene.Skin(new int[] {1}, new Matrix4f[] {new Matrix4f().translation(-3F, 0F, 0F)})), List.of(), List.of(clip));
        SceneRig rig = new SceneRig(scene);
        require(rig.bone(2).index < rig.bone(1).index, "Parent order");
        SceneMeshCompiler.Mesh mesh = SceneMeshCompiler.compile(primitive, scene, rig);
        BOBJSkinning skinning = new BOBJSkinning(mesh.data().posData, mesh.data().normData, mesh.data().boneIndexData, mesh.data().weightData);
        float[] output = new float[9];

        for (int pose : new int[] {0, 1, 0})
        {
            rig.reset();
            rig.apply(clip, pose, 1F);
            rig.armature().setupMatrices();
            SceneMeshCompiler.updatePalette(mesh, scene, rig);
            skinning.updatePose(mesh.data().mesh.armature.matrices);
            skinning.deform(output, new float[9]);
            near(output[0], pose * 2F);
        }

        rig.reset();
        rig.apply(clip, 1F, 0.5F);
        near(rig.bone(1).relBoneMat.m30(), 2F);
        rig.applyAdditive(clip, 1F);
        near(rig.bone(1).relBoneMat.m30(), 4F);
        Matrix4f resident = rig.armature().matrices[0];
        rig.armature().setupMatrices();
        require(resident == rig.armature().matrices[0], "Bone matrices must reuse storage");
    }

    private static void materials() throws Exception
    {
        ModelScene.Material material = new ModelScene.Material("fixture", null, null, null, new float[] {1F, 0F, 0F, 0.2F}, true, "MASK", 0.5F, 0F, 0.5F);
        int pixel = ImageIO.read(new ByteArrayInputStream(SceneMaterialImages.baseColor(material))).getRGB(0, 0);
        require((pixel >>> 24) == 0 && (pixel & 0xFFFFFF) == 0xFF0000, "Material factor / mask");
        int specular = ImageIO.read(new ByteArrayInputStream(SceneMaterialImages.specular(material))).getRGB(0, 0);
        require(((specular >>> 16) & 255) == 128, "Roughness factor");
    }

    private static void near(float actual, float expected)
    {
        require(Math.abs(actual - expected) < 0.0001F, actual + " != " + expected);
    }

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }
}
