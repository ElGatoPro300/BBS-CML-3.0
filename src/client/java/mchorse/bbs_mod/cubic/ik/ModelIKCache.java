package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.settings.values.base.BaseValue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Compiles the form's IK chain TOPOLOGY against a model.
 */
final class ModelIKCache
{
    private ModelIKCache()
    {
    }

    public record CompiledChain(String tip, String target, String poleTarget, boolean tipRotation, boolean stretch, boolean squash, boolean classic, boolean bend, List<String> chainRootToEffector)
    {
    }

    public record Compiled(List<CompiledChain> chains, Map<String, JointDoF> bones)
    {
    }

    public static Compiled compile(IModel model, ModelForm form)
    {
        if (model == null || form == null)
        {
            return null;
        }

        return compileFresh(model, form);
    }

    private static Compiled compileFresh(IModel model, ModelForm form)
    {
        List<CompiledChain> chains = null;
        Map<String, JointDoF> joints = null;

        for (BaseValue value : form.bones.getAll())
        {
            if (!(value instanceof FormBone bone))
            {
                continue;
            }

            JointDoF joint = bone.joint.get();

            if (!joint.isFree())
            {
                if (joints == null)
                {
                    joints = new HashMap<>();
                }

                joints.put(bone.getId(), joint);
            }

            if (!bone.hasChain())
            {
                continue;
            }

            String tip = bone.getId();
            String target = bone.ikTarget.get();

            if (!model.getAllGroupKeys().contains(tip) || !model.getAllGroupKeys().contains(target))
            {
                continue;
            }

            List<String> chainIds = buildChainIds(model, tip, bone.ikChainLength.get());

            if (chainIds.size() < 2)
            {
                continue;
            }

            if (chainIds.contains(target))
            {
                continue;
            }

            String poleTarget = bone.ikPoleTarget.get();

            if (!poleTarget.isEmpty() && (!model.getAllGroupKeys().contains(poleTarget) || chainIds.contains(poleTarget)))
            {
                poleTarget = "";
            }

            if (chains == null)
            {
                chains = new ArrayList<>();
            }

            chains.add(new CompiledChain(tip, target, poleTarget, bone.ikTipRotation.get(), bone.ikStretch.get(), bone.ikSquash.get(), bone.ikClassic.get(), bone.ikBend.get(), chainIds));
        }

        if (chains == null && joints == null)
        {
            return null;
        }

        return new Compiled(chains == null ? Collections.emptyList() : chains,
            joints == null ? Collections.emptyMap() : joints);
    }

    public static List<String> chainIdsFor(IModel model, String tip, int chainLength)
    {
        return buildChainIds(model, tip, chainLength);
    }

    private static List<String> buildChainIds(IModel model, String tip, int chainLength)
    {
        List<String> list = new ArrayList<>();
        String group = tip;

        while (group != null && !group.isEmpty())
        {
            list.add(group);

            if (chainLength > 0 && list.size() >= chainLength)
            {
                break;
            }

            String parent = model.getParentGroupKey(group);

            if (parent == null || parent.equals(group))
            {
                break;
            }

            group = parent;
        }

        Collections.reverse(list);

        return list;
    }
}
