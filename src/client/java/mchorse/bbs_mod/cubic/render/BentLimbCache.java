package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.cubic.bend.BendDeformer;
import mchorse.bbs_mod.cubic.bend.BendMesh;
import mchorse.bbs_mod.cubic.bend.BoneBend;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The bent limbs of a model. The model is shared by every form that uses it, so a limb keeps the shapes of its last angles:
 * the passes of a frame, and a few actors in different poses, do not deform and upload it again.
 */
public final class BentLimbCache
{
    private static final int MAX_SHAPES = 8;

    private final Map<ModelGroup, Limb> limbs = new HashMap<>();

    /** The shapes of one group, from the one used last to the one used longest ago. */
    private static final class Limb
    {
        private final BoneBend joint;
        private final BendMesh mesh;
        private final List<BentLimb> shapes = new ArrayList<>();

        private Limb(ModelGroup group, BoneBend joint)
        {
            this.joint = joint.copy();
            this.mesh = new BendMesh(group, joint, null);
        }

        private BentLimb get(ModelGroup group, BendDeformer deformer, ShapeKeys keys)
        {
            Vector3f angle = group.getBendAngle(new Vector3f());

            for (int i = 0; i < this.shapes.size(); i++)
            {
                BentLimb shape = this.shapes.get(i);

                if (shape.matches(angle, keys))
                {
                    this.shapes.add(0, this.shapes.remove(i));

                    return shape;
                }
            }

            BentLimb shape = this.shapes.size() < MAX_SHAPES ? new BentLimb() : this.shapes.remove(this.shapes.size() - 1);

            shape.bend(keys == null ? this.mesh : new BendMesh(group, this.joint, keys), deformer, angle, keys);
            this.shapes.add(0, shape);

            return shape;
        }

        private void delete()
        {
            this.shapes.forEach(BentLimb::delete);
            this.shapes.clear();
        }
    }

    /**
     * @param keys the shape keys of the form that is drawn, or {@code null}
     * @return the limb as it is bent now, or {@code null} when it is straight and its own geometry is the one to draw
     */
    public BentLimb get(ModelGroup group, ShapeKeys keys)
    {
        if (group.cubes.isEmpty() && group.meshes.isEmpty())
        {
            return null;
        }

        BendDeformer deformer = group.createDeformer();

        if (deformer == null)
        {
            return null;
        }

        BoneBend joint = group.getLimb().joint;
        Limb limb = this.limbs.get(group);

        if (limb == null || !limb.joint.equals(joint))
        {
            if (limb != null)
            {
                limb.delete();
            }

            limb = new Limb(group, joint);
            this.limbs.put(group, limb);
        }

        boolean keyed = keys != null && !keys.shapeKeys.isEmpty() && !group.meshes.isEmpty();

        return limb.get(group, deformer, keyed ? keys : null);
    }

    public void delete()
    {
        this.limbs.values().forEach(Limb::delete);
        this.limbs.clear();
    }
}
