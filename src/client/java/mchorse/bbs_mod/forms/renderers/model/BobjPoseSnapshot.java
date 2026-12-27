package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.bobj.BOBJArmature;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * The pose of a BOBJ armature at one moment. Every form (or copy of a form) that uses a BOBJ model shares one
 * armature and one mesh, and each of them resets and poses it before drawing, so a draw that runs later must put
 * its own pose back first and leave the armature as it found it. The matrices and the skinned mesh are rebuilt
 * from the bones when the model renders, so the bones are all that has to be kept.
 */
public final class BobjPoseSnapshot
{
    private final BOBJArmature armature;
    private final List<BoneState> states = new ArrayList<>();

    private BobjPoseSnapshot(BOBJArmature armature)
    {
        this.armature = armature;

        for (BOBJBone bone : armature.orderedBones)
        {
            this.states.add(new BoneState(bone));
        }
    }

    public static BobjPoseSnapshot capture(BOBJArmature armature)
    {
        return new BobjPoseSnapshot(armature);
    }

    /** Runs {@code draw} with this pose on the bones, then restores the pose they had before. */
    public void during(Runnable draw)
    {
        BobjPoseSnapshot previous = capture(this.armature);

        this.apply();

        try
        {
            draw.run();
        }
        finally
        {
            previous.apply();
        }
    }

    public void apply()
    {
        for (BoneState state : this.states)
        {
            state.apply();
        }
    }

    private static final class BoneState
    {
        private final BOBJBone bone;
        private final boolean visible;
        private final boolean noshadingOpacity;
        private final boolean armorOpacity;
        private final float alpha;
        private final Transform transform;
        private final Quaternionf orient;
        private final Vector3f offset;
        private final Matrix4f local;
        private final Matrix4f shape;
        private final BoneDeform deform;
        private final boolean holesApart;

        private BoneState(BOBJBone bone)
        {
            this.bone = bone;
            this.visible = bone.visible;
            this.noshadingOpacity = bone.noshadingOpacity;
            this.armorOpacity = bone.armorOpacity;
            this.alpha = bone.alpha;
            this.transform = bone.transform.copy();
            this.orient = bone.orient == null ? null : new Quaternionf(bone.orient);
            this.offset = bone.offset == null ? null : new Vector3f(bone.offset);
            this.local = new Matrix4f(bone.relBoneMat);
            this.shape = bone.shape;
            this.deform = bone.deform;
            this.holesApart = bone.holesApart;
        }

        private void apply()
        {
            this.bone.visible = this.visible;
            this.bone.noshadingOpacity = this.noshadingOpacity;
            this.bone.armorOpacity = this.armorOpacity;
            this.bone.alpha = this.alpha;
            this.bone.transform.copy(this.transform);
            this.bone.orient = this.orient == null ? null : new Quaternionf(this.orient);
            this.bone.offset = this.offset == null ? null : new Vector3f(this.offset);
            this.bone.relBoneMat.set(this.local);
            this.bone.shape = this.shape;
            this.bone.deform = this.deform;
            this.bone.holesApart = this.holesApart;
        }
    }
}
