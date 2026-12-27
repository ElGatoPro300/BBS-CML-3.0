package mchorse.bbs_mod.cubic.model.bobj;

import mchorse.bbs_mod.bobj.BOBJArmature;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.bobj.BOBJLoader;
import mchorse.bbs_mod.bobj.BOBJMeshPart;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.MolangHelper;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.vao.BOBJModelSimpleVAO;
import mchorse.bbs_mod.cubic.render.vao.BOBJModelVAO;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

public class BOBJModel implements IModel
{
    private BOBJArmature armature;
    private BOBJLoader.CompiledData meshData;

    private BOBJModelVAO vao;
    private boolean simple;
    private Set<Integer> deformingBones;
    private float[] strongestWeights;
    private EmoticonArmor armor;

    public BOBJModel(BOBJArmature armature, BOBJLoader.CompiledData meshData, boolean simple)
    {
        this.armature = armature;
        this.meshData = meshData;
        this.simple = simple;
    }

    public BOBJArmature getArmature()
    {
        return this.armature;
    }

    public EmoticonArmor getArmor()
    {
        return this.armor;
    }

    public void setArmor(EmoticonArmor armor)
    {
        this.armor = armor;
    }

    public boolean boneDeformsMesh(int boneIndex)
    {
        if (this.deformingBones == null)
        {
            this.deformingBones = new HashSet<>();

            if (this.meshData != null && this.meshData.boneIndexData != null)
            {
                int[] indices = this.meshData.boneIndexData;
                float[] weights = this.meshData.weightData;

                for (int i = 0; i < indices.length; i++)
                {
                    if (indices[i] >= 0 && (weights == null || weights[i] > 0F))
                    {
                        this.deformingBones.add(indices[i]);
                    }
                }
            }
        }

        return this.deformingBones.contains(boneIndex);
    }

    /**
     * Whether some vertex takes at least {@code minWeight} of its weight from a bone, which is what makes it a limb with geometry
     * for the selection of limbs. A parent bone that only carries residual weights below it (the anchor of an emoticon) draws
     * nothing of its own, though {@link #boneDeformsMesh} counts it.
     */
    public boolean boneHasWeightOf(int boneIndex, float minWeight)
    {
        if (this.strongestWeights == null)
        {
            this.strongestWeights = new float[this.armature.orderedBones.size()];

            for (BOBJMeshPart part : this.getMeshParts())
            {
                int[] indices = part.data().boneIndexData;
                float[] weights = part.data().weightData;

                for (int i = 0; i < indices.length; i++)
                {
                    int bone = indices[i];

                    if (bone >= 0 && bone < this.strongestWeights.length && weights[i] > this.strongestWeights[bone])
                    {
                        this.strongestWeights[bone] = weights[i];
                    }
                }
            }
        }

        return boneIndex >= 0 && boneIndex < this.strongestWeights.length && this.strongestWeights[boneIndex] > 0F && this.strongestWeights[boneIndex] >= minWeight;
    }

    public BOBJLoader.CompiledData getMeshData()
    {
        return this.meshData;
    }

    /** Every mesh the model is drawn with, in the order of {@link #getVaos()}. */
    public List<BOBJMeshPart> getMeshParts()
    {
        return this.meshData == null ? List.of() : List.of(new BOBJMeshPart(this.meshData, this.armature, this.meshData.posData, this.meshData.normData, null, null));
    }

    /**
     * Writes the shape keys of a form over the meshes, and what the animation of the actor gives the ones it does not have.
     *
     * @return a number that changes when the meshes did
     */
    public int shapeMeshes(ShapeKeys keys)
    {
        return 0;
    }

    /** Leaves in the armature of every mesh the matrices it is drawn with, for the pose the bones have now. */
    public void poseMeshes()
    {
        this.armature.setupMatrices();
    }

    public BOBJModelVAO getVao()
    {
        return this.vao;
    }

    public List<BOBJModelVAO> getVaos()
    {
        return this.vao == null ? List.of() : List.of(this.vao);
    }

    /** @return whether each bone is one of the chosen ones, by its index, for {@link #withBones} */
    public boolean[] selectBones(Predicate<BOBJBone> chosen)
    {
        boolean[] bones = new boolean[this.armature.orderedBones.size()];

        for (BOBJBone bone : this.armature.orderedBones)
        {
            if (bone.index >= 0 && bone.index < bones.length)
            {
                bones[bone.index] = chosen.test(bone);
            }
        }

        return bones;
    }

    /** Runs a draw in which every mesh of the model only has the vertices of these bones (indexed by bone). */
    public void withBones(boolean[] bones, Runnable draw)
    {
        List<BOBJModelVAO> vaos = this.getVaos();
        List<boolean[]> previous = vaos.stream().map(BOBJModelVAO::getBoneFilter).toList();

        vaos.forEach((vao) -> vao.setBoneFilter(bones));

        try
        {
            draw.run();
        }
        finally
        {
            for (int i = 0; i < vaos.size(); i++)
            {
                vaos.get(i).setBoneFilter(previous.get(i));
            }
        }
    }

    public void delete()
    {
        if (this.armor != null) this.armor.delete();
        if (this.vao != null)
        {
            this.vao.delete();

            this.vao = null;
        }
    }

    public void setup()
    {
        if (this.armor != null) this.armor.setup();
        this.vao = this.simple
            ? new BOBJModelSimpleVAO(this.meshData)
            : new BOBJModelVAO(this.meshData);

        this.armature.setupMatrices();
    }

    @Override
    public Pose createPose()
    {
        Pose pose = new Pose();

        for (String key : this.getAllGroupKeys())
        {
            PoseTransform poseTransform = pose.get(key);
            BOBJBone group = this.armature.bones.get(key);

            poseTransform.copy(group.transform);
        }

        return pose;
    }

    @Override
    public void resetPose()
    {
        for (BOBJBone orderedBone : this.armature.orderedBones)
        {
            orderedBone.reset();
        }
    }

    @Override
    public void applyPose(Pose pose)
    {
        if (pose.isEmpty())
        {
            return;
        }

        for (Map.Entry<String, PoseTransform> entry : pose.transforms.entrySet())
        {
            PoseTransform transform = entry.getValue();
            BOBJBone bone = this.armature.bones.get(entry.getKey());

            if (bone == null)
            {
                continue;
            }

            if (transform.fix > 0F)
            {
                bone.transform.lerp(Transform.DEFAULT, transform.fix);
            }

            bone.noshadingOpacity = transform.noshadingOpacity;
            bone.armorOpacity = transform.armorOpacity;
            /* Only the alpha of the color is used: it reaches the mesh through the weights of the vertices. */
            bone.alpha = transform.color.a;
            // TODO: bone.lighting = transform.lighting;
            bone.transform.translate.add(transform.translate);
            bone.transform.scale.add(transform.scale).sub(1, 1, 1);
            bone.transform.addRotation(transform);
            bone.transform.pivot.add(transform.pivot);
        }
    }

    @Override
    public Set<String> getShapeKeys()
    {
        return Set.of();
    }

    @Override
    public String getAnchor()
    {
        for (BOBJBone orderedBone : this.armature.orderedBones)
        {
            if (orderedBone.parentBone != null)
            {
                return orderedBone.name;
            }
        }

        return "";
    }

    @Override
    public Collection<String> getAllGroupKeys()
    {
        return this.armature.bones.keySet();
    }

    @Override
    public Collection<String> getAllChildrenKeys(String key)
    {
        BOBJBone group = this.armature.bones.get(key);
        List<String> groups = new ArrayList<>();

        this.collectChildrenKeys(group, groups);

        return groups;
    }

    private void collectChildrenKeys(BOBJBone group, List<String> groups)
    {
        for (BOBJBone bone : this.armature.orderedBones)
        {
            if (bone.parentBone == group)
            {
                groups.add(bone.name);
                this.collectChildrenKeys(bone, groups);
            }
        }
    }

    @Override
    public Collection<ModelGroup> getAllGroups()
    {
        return Collections.emptyList();
    }

    @Override
    public Collection<BOBJBone> getAllBOBJBones()
    {
        return Collections.unmodifiableList(this.armature.orderedBones);
    }

    @Override
    public RigBone getBone(String name)
    {
        return this.armature != null ? this.armature.bones.get(name) : null;
    }

    @Override
    public boolean isFacingFlipped()
    {
        return true;
    }

    @Override
    public Collection<String> getAdjacentGroups(String groupName)
    {
        List<String> groups = new ArrayList<>();

        for (BOBJBone orderedBone : this.armature.orderedBones)
        {
            if (orderedBone.parent.equals(groupName))
            {
                groups.add(orderedBone.name);
            }
        }

        return groups;
    }

    @Override
    public Collection<String> getHierarchyGroups(String groupName)
    {
        BOBJBone group = this.armature.bones.get(groupName);
        List<String> groups = new ArrayList<>();

        while (group != null)
        {
            groups.add(group.name);

            group = group.parentBone;
        }

        return groups;
    }

    @Override
    public Collection<String> getRootGroupKeys()
    {
        return this.armature.orderedBones.stream()
            .filter((b) -> b.parent.isEmpty())
            .map((b) -> b.name)
            .toList();
    }

    @Override
    public Collection<String> getDirectChildrenKeys(String key)
    {
        return this.getAdjacentGroups(key);
    }

    @Override
    public String getParentGroupKey(String key)
    {
        BOBJBone bone = this.armature.bones.get(key);

        return bone == null ? "" : bone.parent;
    }

    @Override
    public void apply(IEntity target, Animation action, float tick, float blend, float transition, boolean skipInitial)
    {
        MolangHelper.setMolangVariables(action.parser, target, tick, transition);
        BOBJModelAnimator.animate(this, action, tick, blend, skipInitial);
    }

    @Override
    public void postApply(IEntity target, Animation action, float tick, float transition)
    {
        MolangHelper.setMolangVariables(action.parser, target, tick, transition);
        BOBJModelAnimator.postAnimate(this, action, tick);
    }
}
