package mchorse.bbs_mod.utils.pose;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.resources.Link;

import java.util.HashMap;
import java.util.Map;

/** Resolves per-instance overrides without modifying a shared model or its materials. */
public final class BoneTextures
{
    public static Map<String, Link> resolve(IModel model, Pose pose, Map<String, String> owners)
    {
        if (pose.transforms.values().stream().noneMatch(transform -> transform.texture != null)) return Map.of();
        Map<String, Link> result = new HashMap<>();

        for (String bone : model.getAllGroupKeys())
        {
            PoseTransform direct = pose.transforms.get(bone);
            String owner = owners.getOrDefault(bone, bone);
            if (direct == null || direct.texture == null) direct = pose.transforms.get(owner);

            if (direct != null && direct.texture != null)
            {
                result.put(bone, direct.texture);
                continue;
            }

            String parent = model.getParentGroupKey(owner);
            while (parent != null && !parent.isEmpty())
            {
                PoseTransform inherited = pose.transforms.get(parent);
                if (inherited != null && inherited.texture != null && inherited.textureChildren)
                {
                    result.put(bone, inherited.texture);
                    break;
                }
                parent = model.getParentGroupKey(parent);
            }
        }

        return result;
    }

    private BoneTextures()
    {}
}
