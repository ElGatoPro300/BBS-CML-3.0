package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.model.LimbTarget;

/**
 * Writes the opacity the Color Alpha modifiers give to some limbs into the pose of the model, after it was solved: the
 * alpha of a group of a cubic model, of a bone of a BOBJ one. From there it travels like the opacity a pose gives a
 * limb (soft opacity, sorting, shadows). The alpha of the whole form is applied by the caller to the draw colour.
 */
public final class ColorLimbAlpha
{
    private ColorLimbAlpha()
    {}

    public static void apply(Object model, ColorPassPlan plan)
    {
        if (!plan.hasLimbAlpha())
        {
            return;
        }

        if (model instanceof Model cubic)
        {
            for (ModelGroup group : cubic.getAllGroups())
            {
                group.color.a = plan.alphaOfLimb(LimbTarget.boneId(group.id), group.color.a);
            }
        }
        else if (model instanceof BOBJModel bobj)
        {
            for (BOBJBone bone : bobj.getAllBOBJBones())
            {
                bone.alpha = plan.alphaOfLimb(LimbTarget.boneId(bone.name), bone.alpha);
            }
        }
    }
}
