package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPlacement;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorSkeleton;
import mchorse.bbs_mod.forms.FormUtils;

import org.joml.Matrix4d;
import org.joml.Vector3d;

import java.util.Map;

/**
 * Something that an object follows: another object, or a part of a model.
 *
 * @param host the one with the form
 * @param bone the bone of its model, or {@code null} for the whole form
 */
record MineimatorTarget(MineimatorNode node, MineimatorHost host, MineimatorSkeleton.Bone bone)
{
    /** @return {@code null} when the object has no form in the film */
    static MineimatorTarget find(Map<MineimatorNode, MineimatorHost> hosts, MineimatorNode node)
    {
        MineimatorHost host = hosts.get(node);

        if (host != null)
        {
            return new MineimatorTarget(node, host, null);
        }

        MineimatorHost owner = node.getOwner() == null ? null : hosts.get(node.getOwner());
        MineimatorSkeleton.Bone bone = owner == null || owner.skeleton == null ? null : owner.skeleton.getBone(node);

        return bone == null ? null : new MineimatorTarget(node, owner, bone);
    }

    /** Where what follows it here takes it to be, in blocks. */
    Matrix4d getWorld()
    {
        return this.bone == null ? this.host.getWorld() : this.host.getWorld(this.bone);
    }

    /** Where it is for the project, in blocks: the one of its form may not start there. */
    Vector3d getPlace()
    {
        return MineimatorPlacement.toBlocks(MineimatorPlacement.toFile(this.node.getMatrix())).getTranslation(new Vector3d());
    }

    /** Where it is in the form of its replay, once that one has all its forms. */
    String getMember()
    {
        String path = FormUtils.getPath(this.host.form);

        return this.bone == null ? path : path.isEmpty() ? this.bone.name : path + FormUtils.PATH_SEPARATOR + this.bone.name;
    }
}
