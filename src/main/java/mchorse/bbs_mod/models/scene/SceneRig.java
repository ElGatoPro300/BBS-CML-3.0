package mchorse.bbs_mod.models.scene;

import mchorse.bbs_mod.bobj.BOBJArmature;
import mchorse.bbs_mod.bobj.BOBJBone;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.Set;

/** Bridges imported hierarchies to the existing pose rig without coupling readers to rendering. */
public final class SceneRig
{
    private final ModelScene scene;
    private final BOBJArmature armature = new BOBJArmature("scene");
    private final BOBJBone[] bones;
    private final Vector3f[] translations;
    private final Quaternionf[] rotations;
    private final Vector3f[] scales;
    private final float[][] morphWeights;
    private final float[] sample;
    private final Quaternionf rotation = new Quaternionf();
    private final Vector3f vector = new Vector3f();
    private final Quaternionf restRotation = new Quaternionf();
    private final Matrix3f basis = new Matrix3f();

    public SceneRig(ModelScene scene)
    {
        this.scene = scene;
        int count = scene.nodes().size();
        this.bones = new BOBJBone[count];
        this.translations = new Vector3f[count];
        this.rotations = new Quaternionf[count];
        this.scales = new Vector3f[count];
        this.morphWeights = new float[count][];
        int components = 4;

        for (ModelScene.Clip clip : scene.clips())
        {
            for (ModelScene.Track track : clip.tracks()) components = Math.max(components, track.components());
        }

        this.sample = new float[components];
        Set<String> names = new HashSet<>();

        boolean[] visiting = new boolean[count];
        for (int node = 0; node < count; node++) this.addBone(node, visiting, names);
        this.armature.initArmature();

        for (int node = 0; node < count; node++)
        {
            this.translations[node] = new Vector3f();
            this.rotations[node] = new Quaternionf();
            this.scales[node] = new Vector3f();
            this.morphWeights[node] = scene.nodes().get(node).weights().clone();
        }

        this.reset();
    }

    private void addBone(int node, boolean[] visiting, Set<String> names)
    {
        if (this.bones[node] != null) return;
        if (visiting[node]) throw new IllegalArgumentException("Cyclic scene hierarchy");
        visiting[node] = true;
        ModelScene.Node definition = this.scene.nodes().get(node);
        Matrix4f global = new Matrix4f();
        String parent = "";

        if (definition.parent() >= 0)
        {
            this.addBone(definition.parent(), visiting, names);
            BOBJBone parentBone = this.bones[definition.parent()];
            global.set(parentBone.boneMat);
            parent = parentBone.name;
        }

        String name = definition.name();

        if (name.isBlank() || !names.add(name))
        {
            name = definition.name() + "_" + node;
            while (!names.add(name)) name += "_";
        }

        BOBJBone bone = new BOBJBone(this.armature.orderedBones.size(), name, parent, global.mul(definition.local()));
        this.armature.addBone(bone);
        this.bones[node] = bone;
        visiting[node] = false;
    }

    public BOBJArmature armature()
    {
        return this.armature;
    }

    public BOBJBone bone(int node)
    {
        return this.bones[node];
    }

    public float[] weights(int node)
    {
        return this.morphWeights[node];
    }

    public float[][] captureWeights()
    {
        float[][] snapshot = new float[this.morphWeights.length][];
        for (int node = 0; node < snapshot.length; node++) snapshot[node] = this.morphWeights[node].clone();
        return snapshot;
    }

    public void restoreWeights(float[][] snapshot)
    {
        for (int node = 0; node < snapshot.length; node++) this.morphWeights[node] = snapshot[node].clone();
    }

    public void reset()
    {
        for (int node = 0; node < this.bones.length; node++)
        {
            ModelScene.Node definition = this.scene.nodes().get(node);
            definition.local().getTranslation(this.translations[node]);
            definition.local().getScale(this.scales[node]);
            if (definition.local().determinant3x3() < 0F) this.scales[node].x = -this.scales[node].x;
            this.basis.set(definition.local()).scale(this.scales[node].x == 0F ? 0F : 1F / this.scales[node].x,
                this.scales[node].y == 0F ? 0F : 1F / this.scales[node].y, this.scales[node].z == 0F ? 0F : 1F / this.scales[node].z);
            this.basis.getNormalizedRotation(this.rotations[node]).normalize();
            this.bones[node].relBoneMat.set(definition.local());
            if (this.morphWeights[node].length != definition.weights().length) this.morphWeights[node] = new float[definition.weights().length];
            System.arraycopy(definition.weights(), 0, this.morphWeights[node], 0, definition.weights().length);
        }
    }

    public void apply(ModelScene.Clip clip, float seconds, float blend)
    {
        this.apply(clip, seconds, blend, false);
    }

    public void applyAdditive(ModelScene.Clip clip, float seconds)
    {
        this.apply(clip, seconds, 1F, true);
    }

    private void apply(ModelScene.Clip clip, float seconds, float blend, boolean additive)
    {
        for (ModelScene.Track track : clip.tracks())
        {
            int node = track.node();
            SceneAnimation.sample(track, seconds, this.sample);

            switch (track.path())
            {
                case "translation", "scale" ->
                {
                    Vector3f destination = track.path().equals("translation") ? this.translations[node] : this.scales[node];
                    this.vector.set(this.sample[0], this.sample[1], this.sample[2]);

                    if (additive)
                    {
                        Vector3f rest = track.path().equals("translation") ? this.scene.nodes().get(node).local().getTranslation(new Vector3f()) : this.scene.nodes().get(node).local().getScale(new Vector3f());
                        destination.add(this.vector.sub(rest));
                    }
                    else destination.lerp(this.vector, blend);
                }
                case "rotation" ->
                {
                    this.rotation.set(this.sample[0], this.sample[1], this.sample[2], this.sample[3]);
                    if (additive)
                    {
                        this.scene.nodes().get(node).local().getUnnormalizedRotation(this.restRotation).invert().mul(this.rotation);
                        this.rotations[node].mul(this.restRotation).normalize();
                    }
                    else this.rotations[node].slerp(this.rotation, blend);
                }
                case "weights" ->
                {
                    if (this.morphWeights[node].length != track.components()) this.morphWeights[node] = new float[track.components()];
                    float[] defaults = this.scene.nodes().get(node).weights();
                    for (int weight = 0; weight < track.components(); weight++)
                    {
                        float previous = additive ? weight < defaults.length ? defaults[weight] : 0F : this.morphWeights[node][weight];
                        this.morphWeights[node][weight] += (this.sample[weight] - previous) * blend;
                    }
                }
                default -> throw new IllegalArgumentException("Unsupported scene animation target: " + track.path());
            }

            if (!track.path().equals("weights")) this.bones[node].relBoneMat.translationRotateScale(this.translations[node], this.rotations[node], this.scales[node]);
        }
    }
}
