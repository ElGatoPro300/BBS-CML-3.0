package mchorse.bbs_mod.cubic.data.model;

import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.bend.BendDeformer;
import mchorse.bbs_mod.cubic.bend.BoneBend;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.IMapSerializable;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

public class ModelGroup implements IMapSerializable, RigBone
{
    public final String id;
    public Model owner;
    public ModelGroup parent;
    public List<ModelGroup> children = new ArrayList<>();
    public List<ModelCube> cubes = new ArrayList<>();
    public List<ModelMesh> meshes = new ArrayList<>();
    public boolean visible = true;
    public int index = -1;

    public float lighting = 0F;
    public boolean noshadingOpacity;
    public boolean armorOpacity;
    /** Draws only this piece of the limb (a cube; the meshes together are the last one); -1 draws all of it. Used by the soft queue. */
    public int piece = -1;
    public Color color = new Color().set(1F, 1F, 1F);
    public Transform initial = new Transform();
    public Transform current = new Transform();

    public Quaternionf orient;
    public Vector3f offset;
    /** The angle the pose adds to the joint inside the limb, in degrees. */
    public final Vector3f bend = new Vector3f();
    /** What the geometry modifiers do to the limb in the draw in course, or {@code null}. Only the draws that show its faces take it. */
    public GroupShape shape;
    /** How the limb bends, or {@code null} when it does not. */
    public BoneBend joint;
    /** Whether an importer split this group from its parent (by material): it is a part of that limb and bends as it does. */
    public boolean limbPart;
    /** Whether both sides of its faces are drawn, in a model that hides the back ones. */
    public boolean doubleSided;
    /** Whether this bone goes with the half of its parent that moves when the parent bends. */
    public boolean followsBend = true;
    /** What the file of the model says about the two above, for a bone the config says nothing about. */
    public BoneBend importedJoint;
    public boolean importedFollow = true;

    public ModelGroup(String id)
    {
        this.id = id;
    }

    /** The group whose joint and pivot shape this one: itself, or the limb it is a part of. */
    public ModelGroup getLimb()
    {
        return this.limbPart && this.parent != null ? this.parent.getLimb() : this;
    }

    /** The angle of the pose, with the one of the parent when the bend inherits it. The rest angle of the limb is not in it. */
    public Vector3f getBendAngle(Vector3f angle)
    {
        return this.getBendAngle(angle, true);
    }

    private Vector3f getBendAngle(Vector3f angle, boolean posed)
    {
        ModelGroup limb = this.getLimb();
        ModelGroup above = limb.parent == null ? null : limb.parent.getLimb();

        if (limb.joint == null || !limb.joint.inherit || above == null || above.joint == null)
        {
            return posed ? angle.set(limb.bend) : angle.zero();
        }

        above.getBendAngle(angle, posed).add(above.joint.rest);

        for (int i = 0; i < 3; i++)
        {
            angle.setComponent(i, (posed ? limb.bend.get(i) : 0F) + (above.joint.isEnabled(i) ? angle.get(i) : 0F));
        }

        return angle;
    }

    /** The bend of the limb as it is posed now, or {@code null} when it is straight. */
    public BendDeformer createDeformer()
    {
        return this.createDeformer(true);
    }

    /** @param posed {@code false} for the bend the limb has at rest */
    public BendDeformer createDeformer(boolean posed)
    {
        ModelGroup limb = this.getLimb();

        if (limb.joint == null)
        {
            return null;
        }

        BendDeformer deformer = new BendDeformer(limb.joint, limb.getBendAngle(new Vector3f(), posed));

        return deformer.isActive() ? deformer : null;
    }

    /**
     * The turn of what is attached to the half of this limb that moves, in the space of the vertices of the model (blocks),
     * or {@code null} when the limb is straight.
     */
    public Matrix4f createBendMatrix()
    {
        return this.createBendMatrix(this.createDeformer());
    }

    private Matrix4f createBendMatrix(BendDeformer deformer)
    {
        if (deformer == null)
        {
            return null;
        }

        Vector3f pivot = this.getLimb().initial.pivot;

        return new Matrix4f()
            .scale(1F / 16F)
            .translate(pivot)
            .mul(deformer.getFullMatrix(new Matrix4f()))
            .translate(-pivot.x, -pivot.y, -pivot.z)
            .scale(16F);
    }

    /** The turn the bend of the parent gives to this bone, or {@code null}. A part of a limb is deformed with it instead. */
    public Matrix4f createParentBendMatrix()
    {
        return this.createParentBendMatrix(true);
    }

    /** @param posed {@code false} for the bend the parent has at rest */
    public Matrix4f createParentBendMatrix(boolean posed)
    {
        return this.parent == null || this.limbPart || !this.followsBend ? null : this.parent.createBendMatrix(this.parent.createDeformer(posed));
    }

    @Override
    public String getBoneName()
    {
        return this.id;
    }

    @Override
    public RigBone getParentBone()
    {
        return this.parent;
    }

    @Override
    public Transform getBoneTransform()
    {
        return this.current;
    }

    @Override
    public Vector3f getRestTranslation()
    {
        return this.initial.translate;
    }

    @Override
    public Quaternionf evaluatedRotation()
    {
        if (this.orient != null)
        {
            return new Quaternionf(this.orient);
        }

        /* The rotation of a group is stored in degrees (Model#applyPose, ICubicRenderer#rotateGroup) */
        return this.current.createRotationDegrees();
    }

    @Override
    public void composeOrient(Quaternionf delta)
    {
        if (this.orient == null)
        {
            this.orient = this.evaluatedRotation();
        }

        this.orient.mul(delta);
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
    public boolean isRotationInDegrees()
    {
        return true;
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

    public void reset()
    {
        /* The copies of a Trail hide some, and every form that is drawn with the model shares it */
        this.visible = true;
        this.lighting = 0F;
        this.noshadingOpacity = false;
        this.armorOpacity = false;
        this.piece = -1;
        this.color.set(1F, 1F, 1F);
        this.current.copy(this.initial);
        this.orient = null;
        this.offset = null;
        this.bend.zero();
        this.shape = null;
    }

    @Override
    public void fromData(MapType data)
    {
        /* Setup initial transformations */
        if (data.has("origin")) this.initial.translate.set(DataStorageUtils.vector3fFromData(data.getList("origin")));
        if (data.has("rotate")) this.initial.rotate.set(DataStorageUtils.vector3fFromData(data.getList("rotate")));
        if (data.has("pivot")) this.initial.pivot.set(DataStorageUtils.vector3fFromData(data.getList("pivot")));
        else this.initial.pivot.set(this.initial.translate);

        /* Setup cubes and meshes */
        if (data.has("cubes"))
        {
            for (BaseType element : data.getList("cubes"))
            {
                ModelCube cube = new ModelCube();

                cube.fromData((MapType) element);

                this.cubes.add(cube);
            }

        }

        if (data.has("meshes"))
        {
            for (BaseType element : data.getList("meshes"))
            {
                ModelMesh mesh = new ModelMesh();

                mesh.fromData((MapType) element);

                this.meshes.add(mesh);
            }
        }
    }

    @Override
    public void toData(MapType data)
    {
        data.put("origin", DataStorageUtils.vector3fToData(this.initial.translate));
        data.put("rotate", DataStorageUtils.vector3fToData(this.initial.rotate));
        data.put("pivot", DataStorageUtils.vector3fToData(this.initial.pivot));

        if (!this.cubes.isEmpty())
        {
            ListType list = new ListType();

            for (ModelCube cube : this.cubes)
            {
                list.add(cube.toData());
            }

            data.put("cubes", list);
        }

        if (!this.meshes.isEmpty())
        {
            ListType list = new ListType();

            for (ModelMesh mesh : this.meshes)
            {
                list.add(mesh.toData());
            }

            data.put("meshes", list);
        }
    }
}
