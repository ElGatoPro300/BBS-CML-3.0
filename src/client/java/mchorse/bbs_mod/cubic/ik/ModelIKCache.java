package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.settings.values.base.BaseValue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Compiles the form's IK chain TOPOLOGY against a model.
 */
final class ModelIKCache
{
    private ModelIKCache()
    {
    }

    public record CompiledChain(String tip, String target, String poleTarget, boolean tipRotation, boolean stretch, boolean squash, boolean classic, boolean bend, IKMode mode, LookSettings look, List<String> points, List<String> chainRootToEffector)
    {
    }

    /**
     * @param controls    the bones that others copy ({@link BoneDriver})
     * @param controllers the bones with a mark of their own
     */
    public record Compiled(List<CompiledChain> chains, Map<String, JointDoF> bones, Set<String> controls, List<FormBone> controllers)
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
        Set<String> controls = new LinkedHashSet<>();
        List<FormBone> controllers = null;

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

            if (bone.boneController.get() && model.getAllGroupKeys().contains(bone.getId()))
            {
                if (controllers == null)
                {
                    controllers = new ArrayList<>();
                }

                controllers.add(bone);
            }

            for (BoneDriver driver : bone.drivers.get())
            {
                if (model.getAllGroupKeys().contains(driver.control()))
                {
                    controls.add(driver.control());
                }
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

            IKMode mode = bone.getMode();
            List<String> chainIds = buildChainIds(model, tip, bone.getChainLength());

            if (chainIds.size() < 2 && mode != IKMode.LOOK)
            {
                continue;
            }

            if (chainIds.contains(target) || mode != IKMode.CHAIN && isCarried(model, chainIds, target))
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

            chains.add(new CompiledChain(tip, target, poleTarget, bone.ikTipRotation.get(), bone.ikStretch.get(), bone.ikSquash.get(), bone.ikClassic.get(), bone.ikBend.get(), mode, bone.ikLook.get(), mode == IKMode.CURVE ? getPoints(model, chainIds, bone.ikPoints.get()) : List.of(), chainIds));
        }

        if (chains == null && joints == null && controls.isEmpty() && controllers == null)
        {
            return null;
        }

        return new Compiled(chains == null ? Collections.emptyList() : chains,
            joints == null ? Collections.emptyMap() : joints, controls,
            controllers == null ? Collections.emptyList() : controllers);
    }

    private static List<String> getPoints(IModel model, List<String> chainIds, List<String> points)
    {
        List<String> valid = new ArrayList<>();

        for (String point : points)
        {
            if (model.getAllGroupKeys().contains(point) && !isCarried(model, chainIds, point))
            {
                valid.add(point);
            }
        }

        return valid;
    }

    /** Whether a bone is one of the chain or goes with it: moving the chain would move what it goes after. */
    static boolean isCarried(IModel model, List<String> chainIds, String bone)
    {
        return chainIds.contains(bone) || !Collections.disjoint(chainIds, model.getHierarchyGroups(bone));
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
