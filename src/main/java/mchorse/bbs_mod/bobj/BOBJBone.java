package mchorse.bbs_mod.bobj;

import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public class BOBJBone implements RigBone
{
    /* Meta information */
    public int index;
    public String name;
    public String parent;
    public BOBJBone parentBone;
    public boolean visible = true;
    public boolean noshadingOpacity;
    public boolean armorOpacity;
    /** The alpha of the bone, from the color alpha of its pose; the vertices it deforms blend it by weight, see {@link BOBJVertexAlpha}. */
    public float alpha = 1F;

    /* Transformations */
    public final Transform transform = new Transform();

    /**
     * Computed bone matrix which is used for transformations. This 
     * matrix isn't multiplied by inverse bone matrix. 
     */
    public Matrix4f mat = new Matrix4f();

    public Matrix4f originMat = new Matrix4f();

    /**
     * Bone matrix 
     */
    public Matrix4f boneMat;

    /**
     * Inverse bone matrix 
     */
    public Matrix4f invBoneMat = new Matrix4f();

    /**
     * Relative-to-parent bone matrix
     */
    public Matrix4f relBoneMat = new Matrix4f();

    public Quaternionf orient;
    public Vector3f offset;
    /** See {@link RigBone#setOwnScale}. */
    public boolean ownScale;

    /**
     * What changes the shape of what the bone deforms, in the space of the armature: it goes after the matrix of the bone, and neither its children nor
     * what asks where the bone is see it. {@code null} for nothing; it is read and never changed.
     */
    public Matrix4f shape;

    /** What is done to the points of what the bone deforms once they are posed, or {@code null} for nothing. It is read and never changed, as {@link #shape}. */
    public BoneDeform deform;

    public BOBJBone(int index, String name, String parent, Matrix4f boneMat)
    {
        this.index = index;
        this.name = name;
        this.parent = parent;
        this.boneMat = boneMat;

        this.invBoneMat.set(boneMat);
        this.invBoneMat.invert();

        this.relBoneMat.identity();
    }

    public Matrix4f compute()
    {
        return this.compute(new Matrix4f());
    }

    public Matrix4f compute(Matrix4f destination)
    {
        Matrix4f mat = this.computeMatrix(destination.identity());

        this.mat.set(mat);
        mat.mul(this.invBoneMat);

        if (this.offset != null)
        {
            mat.translateLocal(this.offset.x, this.offset.y, this.offset.z);
        }

        return mat;
    }

    public Matrix4f computeMatrix(Matrix4f m)
    {
        this.mat.set(this.relBoneMat);
        this.originMat.set(this.relBoneMat);
        this.applyTransformations();

        if (this.parentBone != null)
        {
            m.set(this.parentBone.mat).mul(this.originMat);
            this.originMat.set(m);
            m.identity().set(this.parentBone.mat);
        }

        m.mul(this.mat);

        return m;
    }

    public void applyTransformations()
    {
        Vector3f pivot = this.transform.pivot;
        boolean pivoted = pivot.x != 0F || pivot.y != 0F || pivot.z != 0F;
        /* As in 2.2, the pivot is the centre of the rotation and the scale; with neither, the limb stays put */
        boolean turns = pivoted && this.hasRotationOrScale();

        this.mat.translate(this.transform.translate);
        this.originMat.translate(this.transform.translate);

        Matrix4f unscale = this.createUnscaleMatrix();

        if (unscale != null)
        {
            this.mat.mul(unscale);
            this.originMat.mul(unscale);
        }

        if (pivoted)
        {
            /* The gizmo of the bone always follows the pivot */
            this.originMat.translate(pivot);
        }

        if (turns)
        {
            this.mat.translate(pivot);
        }

        if (this.orient != null)
        {
            this.mat.rotate(this.orient);
        }
        else
        {
            this.mat.rotate(this.transform.createRotation());
        }

        this.mat.scale(this.transform.scale);

        if (turns)
        {
            this.mat.translate(-pivot.x, -pivot.y, -pivot.z);
        }
    }

    @Override
    public Matrix4f createUnscaleMatrix()
    {
        if (!this.ownScale || this.parentBone == null)
        {
            return null;
        }

        Matrix3f scaled = this.parentBone.mat.get3x3(new Matrix3f()).mul(this.relBoneMat.get3x3(new Matrix3f()));
        Quaternionf turned = this.parentBone.mat.getUnnormalizedRotation(new Quaternionf()).mul(this.relBoneMat.getUnnormalizedRotation(new Quaternionf()));

        return Math.abs(scaled.determinant()) < 1.0E-9F ? null : new Matrix4f(scaled.invert().rotate(turned));
    }

    @Override
    public void setOwnScale(boolean ownScale)
    {
        this.ownScale = ownScale;
    }

    private boolean hasRotationOrScale()
    {
        Vector3f scale = this.transform.scale;
        Vector3f rotate = this.transform.rotate;
        Vector3f rotate2 = this.transform.rotate2;

        return this.orient != null || this.transform.rotationMode == Transform.RotationMode.QUATERNION
            || rotate.x != 0F || rotate.y != 0F || rotate.z != 0F || rotate2.x != 0F || rotate2.y != 0F || rotate2.z != 0F
            || scale.x != 1F || scale.y != 1F || scale.z != 1F;
    }

    @Override
    public String getBoneName()
    {
        return this.name;
    }

    @Override
    public RigBone getParentBone()
    {
        return this.parentBone;
    }

    @Override
    public Transform getBoneTransform()
    {
        return this.transform;
    }

    @Override
    public Vector3f getRestTranslation()
    {
        return this.boneMat.getTranslation(new Vector3f());
    }

    @Override
    public boolean isRotationInDegrees()
    {
        return false;
    }

    @Override
    public Quaternionf evaluatedRotation()
    {
        if (this.orient != null)
        {
            return new Quaternionf(this.orient);
        }

        return this.transform.createRotation();
    }

    /**
     * How much the bone folds to the front or to the back of the one above, in radians, for the joints that are cut by their fold. What the IK and the
     * constraints turn is in {@link #orient} and not in the pose: there it is where the length of the bone goes, so a turn about itself does not count.
     */
    public float getFold()
    {
        if (this.orient == null)
        {
            return this.transform.rotate.x;
        }

        Vector3f along = this.orient.transform(new Vector3f(0F, 1F, 0F));

        return (float) Math.atan2(along.z, along.y);
    }

    @Override
    public Quaternionf getOrient()
    {
        return this.orient;
    }

    @Override
    public void setOrient(Quaternionf orient)
    {
        this.orient = orient;
    }

    @Override
    public Vector3f getOffset()
    {
        return this.offset;
    }

    @Override
    public void setOffset(Vector3f offset)
    {
        this.offset = offset;
    }

    @Override
    public void composeOrient(Quaternionf delta)
    {
        if (this.orient == null)
        {
            this.orient = this.transform.createRotation();
        }

        this.orient.mul(delta);
    }

    public void reset()
    {
        this.visible = true;
        this.noshadingOpacity = false;
        this.armorOpacity = false;
        this.alpha = 1F;
        this.transform.identity();
        this.orient = null;
        this.offset = null;
        this.ownScale = false;
        this.shape = null;
        this.deform = null;
    }

    /** Puts the shape of the bone on a matrix that takes the mesh to the armature. */
    public Matrix4f shape(Matrix4f matrix)
    {
        return this.shape == null ? matrix : matrix.mulLocal(this.shape);
    }
}
