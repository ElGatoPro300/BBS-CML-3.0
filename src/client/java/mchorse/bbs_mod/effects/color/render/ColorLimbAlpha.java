package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.model.LimbTarget;

import java.util.HashMap;
import java.util.Map;

/**
 * Writes the opacity the Color Alpha modifiers give to some limbs into the pose of the model, after it was solved: the
 * alpha of a group of a cubic model, of a bone of a BOBJ one. From there it travels like the opacity a pose gives a
 * limb (soft opacity, sorting, shadows). The alpha of the whole form is applied by the caller to the draw colour.
 */
public final class ColorLimbAlpha
{
    private ColorLimbAlpha()
    {}

    /**
     * @return the opacity the pose gave each limb ({@code limb/<bone>}) before this wrote the alphas of the plan, or {@code null} when
     *         the plan has no limb alpha and nothing was written; the shells of the outline compute their own from it
     */
    public static Map<String, Float> apply(Object model, ColorPassPlan plan)
    {
        if (!plan.hasLimbAlpha())
        {
            return null;
        }

        /* With the instance, a group made by the split of the materials of an OBJ part takes the alpha of the bone it came from */
        Map<String, String> owners = model instanceof ModelInstance instance ? instance.materialOwners : Map.of();

        if (model instanceof ModelInstance instance)
        {
            model = instance.model;
        }

        Map<String, Float> originals = new HashMap<>();

        if (model instanceof Model cubic)
        {
            for (ModelGroup group : cubic.getAllGroups())
            {
                String limb = LimbTarget.boneId(group.id);

                originals.put(limb, group.color.a);
                group.color.a = plan.alphaOfLimb(LimbTarget.boneId(owners.getOrDefault(group.id, group.id)), group.color.a);
            }
        }
        else if (model instanceof BOBJModel bobj)
        {
            for (BOBJBone bone : bobj.getAllBOBJBones())
            {
                String limb = LimbTarget.boneId(bone.name);

                originals.put(limb, bone.alpha);
                bone.alpha = plan.alphaOfLimb(limb, bone.alpha);
            }
        }

        return originals;
    }
}
