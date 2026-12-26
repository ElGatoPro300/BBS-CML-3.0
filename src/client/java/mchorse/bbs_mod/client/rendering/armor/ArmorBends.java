package mchorse.bbs_mod.client.rendering.armor;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.bend.BendDeformer;
import mchorse.bbs_mod.cubic.bend.BendStrips;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Finds the bent limb an armor is worn on. */
public final class ArmorBends
{
    private ArmorBends()
    {}

    /**
     * An armor hangs from the limb or from an empty bone inside of it, which turns whole with the half that moves: that turn is
     * taken back, so the armor starts straight on the limb and bends with it. On a bone with geometry of its own it stays whole.
     *
     * @param armor from the space of the armor to the one of the bone it hangs from
     * @return the bend of the limb for that armor, or {@code null} when it is drawn as it is
     */
    public static BendStrips of(IModel model, MatrixCache bones, String bone, Matrix4f armor)
    {
        if (!(model instanceof Model cubic) || !(cubic.getBone(bone) instanceof ModelGroup anchor))
        {
            return null;
        }

        ModelGroup group = anchor;
        Matrix4f turn = new Matrix4f();

        while (group.getLimb().joint == null)
        {
            if (!group.cubes.isEmpty() || !group.meshes.isEmpty() || group.parent == null || !group.limbPart && !group.followsBend)
            {
                return null;
            }

            Matrix4f bend = group.createParentBendMatrix();

            if (bend != null)
            {
                turn.set(bend);
            }

            group = group.parent;
        }

        ModelGroup limb = group.getLimb();
        BendDeformer deformer = limb.createDeformer();
        Matrix4f frame = bones.get(group.id).matrix();

        if (deformer == null || frame == null)
        {
            return null;
        }

        /* The frame of a bone is at its pivot, half a turn away from the axes of the vertices */
        Vector3f pivot = group.current.pivot;
        Matrix4f vertices = new Matrix4f(frame).rotateY(-MathUtils.PI).translate(-pivot.x / 16F, -pivot.y / 16F, -pivot.z / 16F);
        Vector3f center = limb.initial.pivot;
        Matrix4f drawn = vertices.invert().mul(bones.get(bone).matrix()).mul(armor);
        Matrix4f pixels = new Matrix4f().translation(-center.x, -center.y, -center.z).scale(16F);
        Matrix4f fromLimb = new Matrix4f(pixels).mul(drawn);

        /* An armor scaled to nothing */
        if (Math.abs(fromLimb.determinant()) < 0.000001F)
        {
            return null;
        }

        return new BendStrips(limb.joint, deformer, pixels.mul(turn.invert()).mul(drawn), fromLimb.invert());
    }
}
