package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;

import org.joml.Vector3f;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Which bones of a chain can be seen to stretch, and what goes with them. */
final class StretchBones
{
    private StretchBones()
    {}

    /** @return the place in the chain of the last bone with something to draw: what is given to the ones after it would not be seen */
    static int getLast(IModel model, List<String> chainIds)
    {
        for (int i = chainIds.size() - 1; i >= 0; i--)
        {
            if (isDrawn(model, chainIds.get(i)))
            {
                return i;
            }
        }

        return chainIds.size() - 1;
    }

    private static boolean isDrawn(IModel model, String id)
    {
        if (model instanceof Model cubic)
        {
            ModelGroup bone = cubic.getGroup(id);

            return bone != null && (!bone.cubes.isEmpty() || !bone.meshes.isEmpty());
        }

        if (model instanceof BOBJModel bobj)
        {
            BOBJBone bone = bobj.getArmature().bones.get(id);

            return bone != null && bobj.boneDeformsMesh(bone.index);
        }

        return false;
    }

    /**
     * The offset of a bone of a skinned model does not reach its children, so a hand would stay behind its arm. The ones that are in no
     * chain take the one of the bone they hang from.
     */
    static void carry(IModel model, List<ModelIKCache.CompiledChain> chains)
    {
        if (!(model instanceof BOBJModel bobj))
        {
            return;
        }

        Set<String> solved = new HashSet<>();

        for (ModelIKCache.CompiledChain chain : chains)
        {
            solved.addAll(chain.chainRootToEffector());
        }

        for (BOBJBone bone : bobj.getArmature().orderedBones)
        {
            BOBJBone parent = bone.offset != null || solved.contains(bone.name) ? null : bone.parentBone;

            while (parent != null && !solved.contains(parent.name))
            {
                parent = parent.parentBone;
            }

            if (parent != null && parent.offset != null)
            {
                bone.offset = new Vector3f(parent.offset);
            }
        }
    }
}
