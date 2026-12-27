package mchorse.bbs_mod.bobj;

import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class BOBJArmature
{
    /**
     * Name of this armature 
     */
    public String name;

    /**
     * Map of all bones in this armature 
     */
    public Map<String, BOBJBone> bones = new HashMap<String, BOBJBone>();

    /**
     * List of all bones stored in {@link #bones}, but ordered by index 
     */
    public List<BOBJBone> orderedBones = new ArrayList<BOBJBone>();

    /**
     * Array of matrices which are going to be used for transforming 
     * vertices.
     */
    public Matrix4f[] matrices;

    /**
     * Whether this armature was initialized already 
     */
    private boolean initialized;

    public BOBJArmature(String name)
    {
        this.name = name;
    }

    public void addBone(BOBJBone bone)
    {
        this.bones.put(bone.name, bone);
        this.orderedBones.add(bone);
    }

    /**
     * Initiate the armature. This method is responsible for connecting 
     * parent bones to their children and initializing matrix array. 
     * This method should be invoked only once.
     */
    public void initArmature()
    {
        if (!this.initialized)
        {
            /* "Connect" parent bones to children bones */
            for (BOBJBone bone : this.bones.values())
            {
                if (!bone.parent.isEmpty())
                {
                    bone.parentBone = this.bones.get(bone.parent);
                    bone.relBoneMat.set(bone.parentBone.boneMat);
                    bone.relBoneMat.invert();
                    bone.relBoneMat.mul(bone.boneMat);
                }
                else
                {
                    bone.relBoneMat.set(bone.boneMat);
                }
            }

            /* Sort bones according to their index */
            this.orderedBones.sort(Comparator.comparingInt((o) -> o.index));

            this.matrices = new Matrix4f[this.orderedBones.size()];
            this.initialized = true;
        }
    }

    /**
     * Setup matrices  
     */
    public void setupMatrices()
    {
        for (BOBJBone bone : this.orderedBones)
        {
            Matrix4f destination = this.matrices[bone.index];
            this.matrices[bone.index] = bone.shape(bone.compute(destination == null ? new Matrix4f() : destination));
        }
    }

    /** @return the shape of each bone, by its index ({@code null} for one that has none), or {@code null} when none has */
    public Matrix4f[] shapes()
    {
        Matrix4f[] shapes = null;

        for (BOBJBone bone : this.orderedBones)
        {
            if (bone.shape != null)
            {
                shapes = shapes == null ? new Matrix4f[this.matrices.length] : shapes;
                shapes[bone.index] = bone.shape;
            }
        }

        return shapes;
    }

    /** @return what is done to the points of each bone, by its index ({@code null} for nothing), or {@code null} when nothing is done to any */
    public BoneDeform[] deforms()
    {
        BoneDeform[] deforms = null;

        for (BOBJBone bone : this.orderedBones)
        {
            if (bone.deform != null)
            {
                deforms = deforms == null ? new BoneDeform[this.matrices.length] : deforms;
                deforms[bone.index] = bone.deform;
            }
        }

        return deforms;
    }

    /** Whether the draw can leave out by itself what the bones lose. */
    public boolean areHolesApart()
    {
        return this.orderedBones.stream().anyMatch((bone) -> bone.holesApart);
    }

    public void copyOrder(BOBJArmature armature)
    {
        for (BOBJBone bone : armature.orderedBones)
        {
            BOBJBone thisBone = this.bones.get(bone.name);

            if (thisBone != null)
            {
                thisBone.index = bone.index;
            }
        }

        Collections.sort(this.orderedBones, (o1, o2) -> o1.index - o2.index);
    }
}
