package mchorse.bbs_mod.models.fbx;

import mchorse.bbs_mod.models.scene.ModelScene;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** Evaluates FBX curve nodes and bakes pivot-aware quaternion tracks at 60 Hz plus source keys. */
final class FbxAnimationReader
{
    private static final double TIME_UNITS = 46186158000D;
    private final FbxConnections graph;
    private final Map<Long, Integer> nodes;
    private final Map<Long, Integer> geometryNodes;
    private final List<ModelScene.Primitive> primitives;
    private final float units;

    FbxAnimationReader(FbxConnections graph, Map<Long, Integer> nodes, Map<Long, Integer> geometryNodes, List<ModelScene.Primitive> primitives, float units)
    {
        this.graph = graph;
        this.nodes = nodes;
        this.geometryNodes = geometryNodes;
        this.primitives = primitives;
        this.units = units;
    }

    List<ModelScene.Clip> read()
    {
        List<ModelScene.Clip> clips = new ArrayList<>();

        for (FbxDocument.Node stack : this.graph.objects().values())
        {
            if (!stack.name().equals("AnimationStack")) continue;
            Map<Long, Map<String, Curve[]>> targets = new LinkedHashMap<>();
            TreeSet<Float> sourceTimes = new TreeSet<>();

            for (FbxConnections.Edge layerEdge : this.graph.children(stack.id()))
            {
                for (FbxConnections.Edge nodeEdge : this.graph.children(layerEdge.child()))
                {
                    FbxDocument.Node curveNode = this.graph.object(nodeEdge.child());
                    if (curveNode == null || !curveNode.name().equals("AnimationCurveNode")) continue;
                    Curve[] axes = new Curve[3];

                    for (FbxConnections.Edge curveEdge : this.graph.children(curveNode.id()))
                    {
                        FbxDocument.Node curve = this.graph.object(curveEdge.child());
                        if (curve == null || !curve.name().equals("AnimationCurve")) continue;
                        Curve values = new Curve(curve);
                        char axis = curveEdge.property().isEmpty() ? 'X' : curveEdge.property().charAt(curveEdge.property().length() - 1);
                        axes[axis == 'Y' ? 1 : axis == 'Z' ? 2 : 0] = values;
                        for (float time : values.times) sourceTimes.add(time);
                    }

                    for (FbxConnections.Edge target : this.graph.parents(curveNode.id()))
                    {
                        if (!target.property().isEmpty()) targets.computeIfAbsent(target.parent(), key -> new HashMap<>()).put(target.property(), axes);
                    }
                }
            }

            if (sourceTimes.isEmpty()) continue;
            float start = sourceTimes.first();
            float end = sourceTimes.last();
            if ((end - start) * 60F > 1000000F) throw new IllegalArgumentException("FBX animation exceeds sampling budget");
            for (int sample = 0; sample <= (end - start) * 60F; sample++) sourceTimes.add(start + sample / 60F);
            float[] absolute = new float[sourceTimes.size()];
            int index = 0;
            for (float time : sourceTimes) absolute[index++] = time;
            float[] relative = absolute.clone();
            for (int frame = 0; frame < relative.length; frame++) relative[frame] -= start;
            List<ModelScene.Track> tracks = new ArrayList<>();

            for (Map.Entry<Long, Map<String, Curve[]>> target : targets.entrySet())
            {
                if (this.nodes.containsKey(target.getKey())) this.transformTracks(target.getKey(), target.getValue(), absolute, relative, tracks);
            }

            this.morphTracks(targets, absolute, relative, tracks);
            clips.add(new ModelScene.Clip(FbxTransforms.name(stack), tracks, end - start));
        }

        return clips;
    }

    private void transformTracks(long modelId, Map<String, Curve[]> curves, float[] times, float[] relative, List<ModelScene.Track> tracks)
    {
        FbxDocument.Node model = this.graph.object(modelId);
        Vector3f restTranslation = FbxTransforms.vector(model, "Lcl Translation", 0F);
        Vector3f restRotation = FbxTransforms.vector(model, "Lcl Rotation", 0F);
        Vector3f restScale = FbxTransforms.vector(model, "Lcl Scaling", 1F);
        float[] translation = new float[times.length * 3];
        float[] rotation = new float[times.length * 4];
        float[] scale = new float[times.length * 3];
        Vector3f vector = new Vector3f();
        Quaternionf quaternion = new Quaternionf();

        for (int frame = 0; frame < times.length; frame++)
        {
            Matrix4f local = FbxTransforms.local(model, evaluate(curves.get("Lcl Translation"), times[frame], restTranslation),
                evaluate(curves.get("Lcl Rotation"), times[frame], restRotation), evaluate(curves.get("Lcl Scaling"), times[frame], restScale), this.units);
            local.getTranslation(vector);
            translation[frame * 3] = vector.x;
            translation[frame * 3 + 1] = vector.y;
            translation[frame * 3 + 2] = vector.z;
            local.getScale(vector);
            scale[frame * 3] = vector.x;
            scale[frame * 3 + 1] = vector.y;
            scale[frame * 3 + 2] = vector.z;
            local.getUnnormalizedRotation(quaternion).normalize();
            rotation[frame * 4] = quaternion.x;
            rotation[frame * 4 + 1] = quaternion.y;
            rotation[frame * 4 + 2] = quaternion.z;
            rotation[frame * 4 + 3] = quaternion.w;
        }

        int node = this.nodes.get(modelId);
        tracks.add(new ModelScene.Track(node, "translation", "LINEAR", relative, translation, 3));
        tracks.add(new ModelScene.Track(node, "rotation", "LINEAR", relative, rotation, 4));
        tracks.add(new ModelScene.Track(node, "scale", "LINEAR", relative, scale, 3));
    }

    private void morphTracks(Map<Long, Map<String, Curve[]>> targets, float[] absolute, float[] relative, List<ModelScene.Track> tracks)
    {
        for (Map.Entry<Long, Integer> geometry : this.geometryNodes.entrySet())
        {
            ModelScene.Primitive primitive = this.primitives.stream().filter(p -> p.node() == geometry.getValue()).findFirst().orElse(null);
            if (primitive == null || primitive.morphs().isEmpty()) continue;
            List<FbxDocument.Node> channels = new ArrayList<>();
            for (FbxConnections.Edge blend : this.graph.children(geometry.getKey()))
            {
                for (FbxConnections.Edge channel : this.graph.children(blend.child()))
                {
                    FbxDocument.Node definition = this.graph.object(channel.child());
                    if (definition != null && definition.text(2).equals("BlendShapeChannel")) channels.add(definition);
                }
            }

            float[] weights = new float[absolute.length * primitive.morphs().size()];
            boolean animated = false;
            int morph = 0;

            for (String name : primitive.morphs().keySet())
            {
                for (FbxDocument.Node channel : channels)
                {
                    if (!FbxTransforms.name(channel).equals(name)) continue;
                    Curve[] curves = targets.getOrDefault(channel.id(), Map.of()).get("DeformPercent");
                    animated |= curves != null;
                    float fallback = (float) FbxTransforms.scalar(channel, "DeformPercent", 0D);

                    for (int frame = 0; frame < absolute.length; frame++)
                    {
                        weights[frame * primitive.morphs().size() + morph] = curves != null && curves[0] != null ? curves[0].evaluate(absolute[frame]) / 100F : fallback / 100F;
                    }
                }

                morph++;
            }

            if (animated) tracks.add(new ModelScene.Track(geometry.getValue(), "weights", "LINEAR", relative, weights, primitive.morphs().size()));
        }
    }

    private static Vector3f evaluate(Curve[] curves, float time, Vector3f fallback)
    {
        return new Vector3f(curves == null || curves[0] == null ? fallback.x : curves[0].evaluate(time),
            curves == null || curves[1] == null ? fallback.y : curves[1].evaluate(time), curves == null || curves[2] == null ? fallback.z : curves[2].evaluate(time));
    }

    private static final class Curve
    {
        private final float[] times;
        private final double[] values;
        private final double[] flags;
        private final double[] tangents;
        private final int[] attributes;

        private Curve(FbxDocument.Node curve)
        {
            double[] keys = curve.child("KeyTime").numbers();
            this.times = new float[keys.length];
            for (int key = 0; key < keys.length; key++) this.times[key] = (float) (keys[key] / TIME_UNITS);
            this.values = curve.child("KeyValueFloat").numbers();
            this.flags = curve.child("KeyAttrFlags").numbers();
            this.tangents = curve.child("KeyAttrDataFloat").numbers();
            double[] counts = curve.child("KeyAttrRefCount").numbers();
            this.attributes = new int[keys.length];
            int key = 0;
            for (int attribute = 0; attribute < counts.length; attribute++)
            {
                for (int repeat = 0; repeat < counts[attribute] && key < keys.length; repeat++) this.attributes[key++] = attribute;
            }
        }

        private float evaluate(float time)
        {
            if (this.times.length == 0) return 0F;
            int found = Arrays.binarySearch(this.times, time);
            int first = found >= 0 ? found : Math.max(0, -found - 2);
            int second = Math.min(first + 1, this.times.length - 1);
            float duration = this.times[second] - this.times[first];
            float t = duration <= 0F ? 0F : Math.max(0F, Math.min(1F, (time - this.times[first]) / duration));
            int attribute = this.attributes[first];
            int flags = attribute < this.flags.length ? (int) this.flags[attribute] : 4;
            if ((flags & 2) != 0) return (float) this.values[(flags & 0x100) != 0 ? second : first];

            if ((flags & 8) != 0 && attribute * 4 + 1 < this.tangents.length)
            {
                double t2 = t * t;
                double t3 = t2 * t;
                return (float) ((2D * t3 - 3D * t2 + 1D) * this.values[first] + (t3 - 2D * t2 + t) * duration * this.tangents[attribute * 4]
                    + (-2D * t3 + 3D * t2) * this.values[second] + (t3 - t2) * duration * this.tangents[attribute * 4 + 1]);
            }

            return (float) (this.values[first] + (this.values[second] - this.values[first]) * t);
        }
    }
}
