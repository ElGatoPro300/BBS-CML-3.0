package mchorse.bbs_mod.models.fbx;

import mchorse.bbs_mod.models.scene.ModelScene;
import mchorse.bbs_mod.models.scene.PolygonTriangles;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Splits FBX polygon corners by material while retaining control-point weights and morph deltas. */
final class FbxMeshReader
{
    private final FbxConnections graph;
    private final float units;
    private final Map<Long, Integer> nodes;
    private final Map<Long, Integer> materials;

    FbxMeshReader(FbxConnections graph, float units, Map<Long, Integer> nodes, Map<Long, Integer> materials)
    {
        this.graph = graph;
        this.units = units;
        this.nodes = nodes;
        this.materials = materials;
    }

    void read(FbxDocument.Node geometry, FbxDocument.Node model, int node, List<ModelScene.Primitive> output, List<ModelScene.Skin> skins) throws IOException
    {
        double[] points = geometry.child("Vertices").numbers();
        double[] polygonIndices = geometry.child("PolygonVertexIndex").numbers();
        int[] controlPoints = new int[polygonIndices.length];
        int[] polygons = new int[polygonIndices.length];
        List<Integer> materialSlots = new ArrayList<>();

        for (FbxConnections.Edge edge : this.graph.children(model.id()))
        {
            if (this.materials.containsKey(edge.child())) materialSlots.add(this.materials.get(edge.child()));
        }

        Map<Integer, List<Integer>> partitions = new LinkedHashMap<>();
        int start = 0;
        int polygon = 0;
        FbxDocument.Node layer = geometry.child("LayerElementMaterial");
        double[] assignments = layer.child("Materials").numbers();

        for (int corner = 0; corner < polygonIndices.length; corner++)
        {
            int signed = (int) polygonIndices[corner];
            int point = signed < 0 ? -signed - 1 : signed;
            if (point < 0 || point * 3L + 2L >= points.length) throw new IOException("FBX control point outside mesh");
            controlPoints[corner] = point;
            polygons[corner] = polygon;

            if (signed < 0)
            {
                int slot = assignments.length == 0 ? -1 : (int) assignments[layer.child("MappingInformationType").text(0).equals("AllSame") ? 0 : polygon];
                int material = slot < 0 || slot >= materialSlots.size() ? -1 : materialSlots.get(slot);
                List<Integer> corners = partitions.computeIfAbsent(material, key -> new ArrayList<>());

                corners.addAll(PolygonTriangles.triangulate(points, controlPoints, start, corner));

                start = corner + 1;
                polygon++;
            }
        }

        if (start != polygonIndices.length) throw new IOException("Unterminated FBX polygon");
        Matrix4f geometric = new Matrix4f().translation(FbxTransforms.vector(model, "GeometricTranslation", 0F).mul(this.units))
            .mul(FbxTransforms.rotation(FbxTransforms.vector(model, "GeometricRotation", 0F), 0)).scale(FbxTransforms.vector(model, "GeometricScaling", 1F));
        Matrix3f normalMatrix = geometric.normal(new Matrix3f());
        Layer normalLayer = new Layer(geometry.child("LayerElementNormal"), "Normals", 3);
        Layer uvLayer = new Layer(geometry.child("LayerElementUV"), "UV", 2);
        SkinData skin = this.skin(geometry, points.length / 3);
        int skinIndex = skin.skin() == null ? -1 : skins.size();
        if (skin.skin() != null) skins.add(skin.skin());
        Map<String, ModelScene.Morph> controlMorphs = this.morphs(geometry, points.length);

        for (Map.Entry<Integer, List<Integer>> partition : partitions.entrySet())
        {
            List<Integer> corners = partition.getValue();
            int count = corners.size();
            float[] positions = new float[count * 3];
            float[] normals = geometry.child("LayerElementNormal").children().isEmpty() ? new float[0] : new float[count * 3];
            float[] uv = new float[count * 2];
            int[] joints = new int[count * 4];
            float[] weights = new float[count * 4];
            int[] indices = new int[count];
            Map<String, ModelScene.Morph> morphs = new LinkedHashMap<>();
            for (String name : controlMorphs.keySet()) morphs.put(name, new ModelScene.Morph(new float[count * 3], new float[count * 3]));
            Vector3f vector = new Vector3f();

            for (int vertex = 0; vertex < count; vertex++)
            {
                int corner = corners.get(vertex);
                int point = controlPoints[corner];
                vector.set((float) points[point * 3], (float) points[point * 3 + 1], (float) points[point * 3 + 2]).mul(this.units);
                geometric.transformPosition(vector);
                put(positions, vertex, vector);

                if (normals.length > 0)
                {
                    vector.set((float) normalLayer.sample(0, point, corner, polygons[corner]),
                        (float) normalLayer.sample(1, point, corner, polygons[corner]),
                        (float) normalLayer.sample(2, point, corner, polygons[corner]));
                    normalMatrix.transform(vector);
                    if (vector.lengthSquared() > 0F) vector.normalize();
                    put(normals, vertex, vector);
                }

                uv[vertex * 2] = (float) uvLayer.sample(0, point, corner, polygons[corner]);
                uv[vertex * 2 + 1] = 1F - (float) uvLayer.sample(1, point, corner, polygons[corner]);
                System.arraycopy(skin.joints(), point * 4, joints, vertex * 4, 4);
                System.arraycopy(skin.weights(), point * 4, weights, vertex * 4, 4);
                indices[vertex] = vertex;

                for (Map.Entry<String, ModelScene.Morph> morph : controlMorphs.entrySet())
                {
                    float[] delta = morph.getValue().positions();
                    vector.set(delta[point * 3], delta[point * 3 + 1], delta[point * 3 + 2]);
                    geometric.transformDirection(vector);
                    put(morphs.get(morph.getKey()).positions(), vertex, vector);
                    float[] deltaNormal = morph.getValue().normals();
                    vector.set(deltaNormal[point * 3], deltaNormal[point * 3 + 1], deltaNormal[point * 3 + 2]);
                    normalMatrix.transform(vector);
                    put(morphs.get(morph.getKey()).normals(), vertex, vector);
                }
            }

            output.add(new ModelScene.Primitive(node, skinIndex, partition.getKey(), positions, normals, uv, indices, joints, weights, morphs));
        }
    }

    private SkinData skin(FbxDocument.Node geometry, int points)
    {
        int[] joints = new int[points * 4];
        float[] weights = new float[points * 4];
        List<Integer> nodes = new ArrayList<>();
        List<Matrix4f> inverseBind = new ArrayList<>();

        for (FbxConnections.Edge skinEdge : this.graph.children(geometry.id()))
        {
            FbxDocument.Node skin = this.graph.object(skinEdge.child());
            if (skin == null || !skin.text(2).equals("Skin")) continue;

            for (FbxConnections.Edge clusterEdge : this.graph.children(skin.id()))
            {
                FbxDocument.Node cluster = this.graph.object(clusterEdge.child());
                if (cluster == null || !cluster.text(2).equals("Cluster")) continue;
                Integer bone = null;
                for (FbxConnections.Edge edge : this.graph.children(cluster.id())) if (this.nodes.containsKey(edge.child())) bone = this.nodes.get(edge.child());
                if (bone == null) continue;
                int joint = nodes.size();
                nodes.add(bone);
                /* Raw FBX stores Transform in bone space, unlike the SDK's global-space accessor. */
                inverseBind.add(FbxTransforms.matrix(cluster.child("Transform").numbers(), this.units));
                double[] controlPoints = cluster.child("Indexes").numbers();
                double[] factors = cluster.child("Weights").numbers();

                for (int index = 0; index < controlPoints.length; index++)
                {
                    int point = (int) controlPoints[index];
                    int weakest = point * 4;
                    for (int slot = 1; slot < 4; slot++) if (weights[point * 4 + slot] < weights[weakest]) weakest = point * 4 + slot;

                    if (factors[index] > weights[weakest])
                    {
                        weights[weakest] = (float) factors[index];
                        joints[weakest] = joint;
                    }
                }
            }
        }

        ModelScene.Skin skin = nodes.isEmpty() ? null : new ModelScene.Skin(nodes.stream().mapToInt(Integer::intValue).toArray(), inverseBind.toArray(Matrix4f[]::new));

        return new SkinData(skin, joints, weights);
    }

    private Map<String, ModelScene.Morph> morphs(FbxDocument.Node geometry, int components)
    {
        Map<String, ModelScene.Morph> morphs = new LinkedHashMap<>();

        for (FbxConnections.Edge blendEdge : this.graph.children(geometry.id()))
        {
            FbxDocument.Node blend = this.graph.object(blendEdge.child());
            if (blend == null || !blend.text(2).equals("BlendShape")) continue;

            for (FbxConnections.Edge channelEdge : this.graph.children(blend.id()))
            {
                FbxDocument.Node channel = this.graph.object(channelEdge.child());
                if (channel == null || !channel.text(2).equals("BlendShapeChannel")) continue;

                for (FbxConnections.Edge shapeEdge : this.graph.children(channel.id()))
                {
                    FbxDocument.Node shape = this.graph.object(shapeEdge.child());
                    if (shape == null || !shape.text(2).equals("Shape")) continue;
                    float[] positions = new float[components];
                    float[] normals = new float[components];
                    double[] indices = shape.child("Indexes").numbers();
                    double[] vertices = shape.child("Vertices").numbers();
                    double[] directions = shape.child("Normals").numbers();

                    for (int vertex = 0; vertex < indices.length; vertex++)
                    {
                        for (int axis = 0; axis < 3; axis++)
                        {
                            positions[(int) indices[vertex] * 3 + axis] = (float) vertices[vertex * 3 + axis] * this.units;
                            if (directions.length > vertex * 3 + axis) normals[(int) indices[vertex] * 3 + axis] = (float) directions[vertex * 3 + axis];
                        }
                    }

                    morphs.put(FbxTransforms.name(channel), new ModelScene.Morph(positions, normals));
                }
            }
        }

        return morphs;
    }

    private static final class Layer
    {
        private final double[] values;
        private final double[] indices;
        private final String mapping;
        private final int components;
        private final boolean indexed;

        private Layer(FbxDocument.Node layer, String name, int components)
        {
            this.values = layer.child(name).numbers();
            this.indices = layer.child(name.equals("UV") ? "UVIndex" : "NormalsIndex").numbers();
            this.mapping = layer.child("MappingInformationType").text(0);
            this.components = components;
            this.indexed = layer.child("ReferenceInformationType").text(0).equals("IndexToDirect");
        }

        private double sample(int component, int point, int corner, int polygon) throws IOException
        {
            if (this.values.length == 0) return 0D;
            int index = switch (this.mapping) { case "ByVertice", "ByVertex", "ByControlPoint" -> point; case "ByPolygon" -> polygon; case "AllSame" -> 0; default -> corner; };

            if (this.indexed)
            {
                if (index < 0 || index >= this.indices.length) throw new IOException("FBX layer index outside its range");
                index = (int) this.indices[index];
            }

            if (index < 0 || index * (long) this.components + component >= this.values.length) throw new IOException("FBX layer data outside its range");

            return this.values[index * this.components + component];
        }
    }

    private static void put(float[] data, int vertex, Vector3f vector)
    {
        data[vertex * 3] = vector.x;
        data[vertex * 3 + 1] = vector.y;
        data[vertex * 3 + 2] = vector.z;
    }

    private record SkinData(ModelScene.Skin skin, int[] joints, float[] weights) {}
}
