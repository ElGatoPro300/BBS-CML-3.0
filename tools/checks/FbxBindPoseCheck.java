import mchorse.bbs_mod.bobj.BOBJSkinning;
import mchorse.bbs_mod.models.fbx.FbxConnections;
import mchorse.bbs_mod.models.fbx.FbxDocument;
import mchorse.bbs_mod.models.fbx.FbxSceneReader;
import mchorse.bbs_mod.models.fbx.FbxTransforms;
import mchorse.bbs_mod.models.scene.ModelScene;
import mchorse.bbs_mod.models.scene.SceneMeshCompiler;
import mchorse.bbs_mod.models.scene.SceneRig;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/** Checks raw FBX bind offsets against actual deformed vertices, including an animated joint. */
public class FbxBindPoseCheck
{
    public static void main(String[] args) throws Exception
    {
        String fixture = """
            Objects: {
              Model: 1, "Model::mesh", "Mesh" {
                Properties70: {
                  P: "Lcl Translation", "Lcl Translation", "", "A", 100,0,0
                }
              }
              Model: 2, "Model::joint_a", "LimbNode" {
                Properties70: {
                  P: "Lcl Translation", "Lcl Translation", "", "A", 0,100,0
                }
              }
              Model: 3, "Model::joint_b", "LimbNode" {
                Properties70: {
                  P: "Lcl Translation", "Lcl Translation", "", "A", 0,200,0
                }
              }
              Geometry: 4, "Geometry::triangle", "Mesh" {
                Vertices: *9 { a: 0,0,0,100,0,0,0,100,0 }
                PolygonVertexIndex: *3 { a: 0,1,-3 }
              }
              Deformer: 5, "Deformer::skin", "Skin" { }
              Deformer: 6, "Deformer::cluster_a", "Cluster" {
                Indexes: *3 { a: 0,1,2 }
                Weights: *3 { a: 1,0.5,0.25 }
                Transform: *16 { a: 1,0,0,0,0,1,0,0,0,0,1,0,100,-100,0,1 }
                TransformLink: *16 { a: 1,0,0,0,0,1,0,0,0,0,1,0,0,100,0,1 }
              }
              Deformer: 7, "Deformer::cluster_b", "Cluster" {
                Indexes: *2 { a: 1,2 }
                Weights: *2 { a: 0.5,0.75 }
                Transform: *16 { a: 1,0,0,0,0,1,0,0,0,0,1,0,100,-200,0,1 }
                TransformLink: *16 { a: 1,0,0,0,0,1,0,0,0,0,1,0,0,200,0,1 }
              }
            }
            Connections: {
              C: "OO",4,1
              C: "OO",5,4
              C: "OO",6,5
              C: "OO",7,5
              C: "OO",2,6
              C: "OO",3,7
            }
            """;
        byte[] bytes = fixture.getBytes(StandardCharsets.UTF_8);
        ModelScene scene = FbxSceneReader.read(bytes, path -> null);
        verify(bytes, scene);
        SceneRig rig = new SceneRig(scene);
        SceneMeshCompiler.Mesh mesh = SceneMeshCompiler.compile(scene.primitives().getFirst(), scene, rig);
        rig.bone(2).transform.translate.x = 1F;
        rig.armature().setupMatrices();
        SceneMeshCompiler.updatePalette(mesh, scene, rig);
        float[] deformed = deform(mesh);
        near(deformed[0], 2F);
        near(deformed[3], 2.5F);
        near(deformed[6], 1.25F);

        for (String argument : args)
        {
            Path path = Path.of(argument).toAbsolutePath();
            byte[] file = Files.readAllBytes(path);
            ModelScene actual = FbxSceneReader.read(file, dependency -> Files.readAllBytes(path.getParent().resolve(dependency)));
            verify(file, actual);
            System.out.println("Rest geometry preserved: " + path.getFileName());
        }

        System.out.println("PASS: FBX rest geometry, multiple bone influences, bind-space offsets and animated joint displacement");
    }

    private static void verify(byte[] source, ModelScene scene) throws Exception
    {
        FbxDocument.Node document = FbxDocument.read(source);
        FbxConnections graph = new FbxConnections(document);
        float units = (float) FbxTransforms.scalar(document.child("GlobalSettings"), "UnitScaleFactor", 1D) / 100F;
        Map<String, Matrix4f> meshBinds = new HashMap<>();

        for (FbxDocument.Node geometry : graph.objects().values())
        {
            if (!geometry.name().equals("Geometry") || !geometry.text(2).equals("Mesh")) continue;

            for (FbxConnections.Edge skinEdge : graph.children(geometry.id()))
            {
                FbxDocument.Node skin = graph.object(skinEdge.child());
                if (skin == null || !skin.text(2).equals("Skin")) continue;

                for (FbxConnections.Edge clusterEdge : graph.children(skin.id()))
                {
                    FbxDocument.Node cluster = graph.object(clusterEdge.child());
                    if (cluster == null || !cluster.text(2).equals("Cluster")) continue;
                    Matrix4f meshBind = new Matrix4f(scene.nodes().getFirst().name().equals("scene_root") ? scene.nodes().getFirst().local() : new Matrix4f())
                        .mul(FbxTransforms.matrix(cluster.child("TransformLink").numbers(), units))
                        .mul(FbxTransforms.matrix(cluster.child("Transform").numbers(), units));
                    Matrix4f previous = meshBinds.putIfAbsent(FbxTransforms.name(geometry), meshBind);
                    if (previous != null && !previous.equals(meshBind, 0.0001F)) throw new AssertionError("Inconsistent cluster bind matrices");
                }
            }
        }

        if (meshBinds.isEmpty()) throw new AssertionError("Fixture must contain skinning");
        SceneRig rig = new SceneRig(scene);
        rig.armature().setupMatrices();
        int checked = 0;

        for (ModelScene.Primitive primitive : scene.primitives())
        {
            if (primitive.skin() < 0) continue;
            Matrix4f bind = meshBinds.get(scene.nodes().get(primitive.node()).name());
            if (bind == null) throw new AssertionError("No independent mesh bind");
            SceneMeshCompiler.Mesh mesh = SceneMeshCompiler.compile(primitive, scene, rig);
            SceneMeshCompiler.updatePalette(mesh, scene, rig);
            float[] deformed = deform(mesh);
            Vector3f expected = new Vector3f();

            for (int offset = 0; offset < deformed.length; offset += 3)
            {
                expected.set(mesh.bindPositions()[offset], mesh.bindPositions()[offset + 1], mesh.bindPositions()[offset + 2]);
                bind.transformPosition(expected);
                near(deformed[offset], expected.x);
                near(deformed[offset + 1], expected.y);
                near(deformed[offset + 2], expected.z);
                checked++;
            }
        }

        if (checked == 0) throw new AssertionError("No skinned vertices checked");
        System.out.println("Verified " + checked + " rest vertices");
    }

    private static float[] deform(SceneMeshCompiler.Mesh mesh)
    {
        BOBJSkinning skinning = new BOBJSkinning(mesh.data().posData, mesh.data().normData, mesh.data().boneIndexData, mesh.data().weightData);
        skinning.updatePose(mesh.data().mesh.armature.matrices);
        float[] output = new float[mesh.data().posData.length];
        skinning.deform(output, new float[mesh.data().normData.length]);

        return output;
    }

    private static void near(float actual, float expected)
    {
        if (!Float.isFinite(actual) || Math.abs(actual - expected) > 0.0001F * Math.max(1F, Math.abs(expected)))
        {
            throw new AssertionError("Rest geometry mismatch: " + actual + " != " + expected);
        }
    }
}
