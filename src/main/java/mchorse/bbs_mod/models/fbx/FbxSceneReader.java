package mchorse.bbs_mod.models.fbx;

import mchorse.bbs_mod.models.scene.ModelScene;
import mchorse.bbs_mod.models.scene.SceneResources;

import org.joml.Matrix4f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Converts FBX object relationships to the same scene domain used by glTF and SNB. */
public final class FbxSceneReader
{
    private final FbxConnections graph;
    private final SceneResources resources;
    private final float units;
    private final double defaultEmissiveFactor;
    private final List<ModelScene.Node> nodes = new ArrayList<>();
    private final Map<Long, Integer> nodeIndices = new LinkedHashMap<>();
    private final Map<Long, Integer> materialIndices = new LinkedHashMap<>();
    private final Map<Long, Integer> geometryNodes = new HashMap<>();

    public static ModelScene read(byte[] source, SceneResources resources) throws IOException
    {
        FbxDocument.Node document = FbxDocument.read(source);
        return new FbxSceneReader(document, resources).read();
    }

    private static double defaultMaterialScalar(FbxDocument.Node document, String property, double fallback)
    {
        for (FbxDocument.Node type : document.child("Definitions").children())
        {
            if (type.name().equals("ObjectType") && type.text(0).equals("Material"))
            {
                for (FbxDocument.Node child : type.children())
                {
                    if (child.name().equals("PropertyTemplate"))
                    {
                        for (FbxDocument.Node entry : child.child("Properties70").children())
                        {
                            if (entry.text(0).equals(property) && entry.properties().size() > 4)
                            {
                                return ((Number) entry.properties().get(4)).doubleValue();
                            }
                        }
                    }
                }
            }
        }

        return fallback;
    }

    private FbxSceneReader(FbxDocument.Node document, SceneResources resources)
    {
        this.graph = new FbxConnections(document);
        this.resources = resources;
        this.defaultEmissiveFactor = defaultMaterialScalar(document, "EmissiveFactor", 1D);
        FbxDocument.Node settings = document.child("GlobalSettings");
        this.units = (float) FbxTransforms.scalar(settings, "UnitScaleFactor", 1D) / 100F;
        int up = (int) FbxTransforms.scalar(settings, "UpAxis", 1D);
        int upSign = (int) FbxTransforms.scalar(settings, "UpAxisSign", 1D);
        int right = (int) FbxTransforms.scalar(settings, "CoordAxis", 0D);
        int rightSign = (int) FbxTransforms.scalar(settings, "CoordAxisSign", 1D);
        int forward = (int) FbxTransforms.scalar(settings, "FrontAxis", 2D);
        int forwardSign = (int) FbxTransforms.scalar(settings, "FrontAxisSign", -1D);
        float[] basis = new float[16];
        basis[right * 4] = rightSign;
        basis[up * 4 + 1] = upSign;
        basis[forward * 4 + 2] = -forwardSign;
        basis[15] = 1F;
        Matrix4f root = new Matrix4f().set(basis);

        /* Keep a proper right-handed rotation (det > 0): a reflection flips triangle winding to CW,
         * making Iris shader packs treat exterior faces as back-facing and invert lighting normals. */
        if (root.determinant3x3() < 0F)
        {
            basis[right * 4] = -rightSign;
            root.set(basis);
        }

        this.nodes.add(new ModelScene.Node("scene_root", -1, root, new float[0]));
    }

    private ModelScene read() throws IOException
    {
        for (FbxDocument.Node object : this.graph.objects().values())
        {
            if (object.name().equals("Model")) this.nodeIndices.put(object.id(), this.nodeIndices.size() + 1);
            if (object.name().equals("Material")) this.materialIndices.put(object.id(), this.materialIndices.size());
        }

        for (Map.Entry<Long, Integer> entry : this.nodeIndices.entrySet())
        {
            FbxDocument.Node model = this.graph.object(entry.getKey());
            int parent = 0;
            for (FbxConnections.Edge edge : this.graph.parents(model.id())) if (this.nodeIndices.containsKey(edge.parent())) parent = this.nodeIndices.get(edge.parent());
            Matrix4f local = FbxTransforms.local(model, FbxTransforms.vector(model, "Lcl Translation", 0F), FbxTransforms.vector(model, "Lcl Rotation", 0F), FbxTransforms.vector(model, "Lcl Scaling", 1F), this.units);
            this.nodes.add(new ModelScene.Node(FbxTransforms.name(model), parent, local, new float[0]));
        }

        List<ModelScene.Primitive> primitives = new ArrayList<>();
        List<ModelScene.Skin> skins = new ArrayList<>();
        FbxMeshReader meshes = new FbxMeshReader(this.graph, this.units, this.nodeIndices, this.materialIndices);

        for (FbxDocument.Node geometry : this.graph.objects().values())
        {
            if (!geometry.name().equals("Geometry") || !geometry.text(2).equals("Mesh")) continue;

            for (FbxConnections.Edge edge : this.graph.parents(geometry.id()))
            {
                if (!this.nodeIndices.containsKey(edge.parent())) continue;
                FbxDocument.Node model = this.graph.object(edge.parent());
                int node = this.nodes.size();
                this.geometryNodes.put(geometry.id(), node);
                this.nodes.add(new ModelScene.Node(FbxTransforms.name(geometry), this.nodeIndices.get(model.id()), new Matrix4f(), new float[0]));
                meshes.read(geometry, model, node, primitives, skins);
            }
        }

        this.morphDefaults(primitives);

        return new ModelScene(this.nodes, primitives, skins, this.materials(), new FbxAnimationReader(this.graph, this.nodeIndices, this.geometryNodes, primitives, this.units).read());
    }

    private void morphDefaults(List<ModelScene.Primitive> primitives)
    {
        for (Map.Entry<Long, Integer> geometry : this.geometryNodes.entrySet())
        {
            ModelScene.Primitive primitive = primitives.stream().filter(p -> p.node() == geometry.getValue()).findFirst().orElse(null);
            if (primitive == null || primitive.morphs().isEmpty()) continue;
            List<String> names = new ArrayList<>(primitive.morphs().keySet());
            float[] defaults = new float[names.size()];

            for (FbxConnections.Edge blend : this.graph.children(geometry.getKey()))
            {
                for (FbxConnections.Edge edge : this.graph.children(blend.child()))
                {
                    FbxDocument.Node channel = this.graph.object(edge.child());
                    if (channel == null || !channel.text(2).equals("BlendShapeChannel")) continue;
                    int index = names.indexOf(FbxTransforms.name(channel));
                    if (index >= 0) defaults[index] = (float) FbxTransforms.scalar(channel, "DeformPercent", 0D) / 100F;
                }
            }

            ModelScene.Node node = this.nodes.get(geometry.getValue());
            this.nodes.set(geometry.getValue(), new ModelScene.Node(node.name(), node.parent(), node.local(), defaults));
        }
    }

    private List<ModelScene.Material> materials() throws IOException
    {
        List<ModelScene.Material> materials = new ArrayList<>();
        FbxMaterialReader reader = new FbxMaterialReader(this.graph, this.resources, this.defaultEmissiveFactor);
        for (long id : this.materialIndices.keySet()) materials.add(reader.read(id));
        return materials;
    }

    private byte[] texture(FbxDocument.Node texture) throws IOException
    {
        String path = texture.child("RelativeFilename").text(0);
        if (path.isEmpty()) path = texture.child("FileName").text(0);

        for (FbxConnections.Edge edge : this.graph.children(texture.id()))
        {
            FbxDocument.Node video = this.graph.object(edge.child());
            if (video == null || !video.name().equals("Video")) continue;
            List<Object> content = video.child("Content").properties();
            if (!content.isEmpty() && content.get(0) instanceof byte[] bytes && bytes.length > 0) return bytes;
            if (path.isEmpty()) path = video.child("RelativeFilename").text(0);
            if (path.isEmpty()) path = video.child("Filename").text(0);
        }

        path = path.replace('\\', '/');
        if (path.isBlank()) return null;

        try
        {
            return this.resources.read(path);
        }
        catch (IOException exception)
        {
            try
            {
                return this.resources.read(path.substring(path.lastIndexOf('/') + 1));
            }
            catch (IOException missing)
            {
                System.err.println("FBX image unavailable: " + path);
                return null;
            }
        }
    }
}
