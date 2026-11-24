package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.modifiers.instances.BindingVariableId;
import mchorse.bbs_mod.modifiers.keyframes.ModifierReplayCompanionWeights;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.registry.IModifierType;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The variables a Replay binding has today: the extras of the type's per-target parameters on the binding (and on each
 * bone of a pose binding) and the weights of what the binding selected (channels, or the mask components and the bones
 * of a pose binding). They depend on the binding's own selection, so they are listed from it, not declared by the
 * type. Zero-UI.
 */
public final class ModifierBindingVariables
{
    private ModifierBindingVariables()
    {
    }

    /** Whether the instances of this type have Replay bindings. */
    public static boolean applies(IModifierType type)
    {
        return type != null && type.supportsScope(ModifierScope.REPLAY);
    }

    public static List<BindingVariableId> of(IModifierType type, ModifierReplayBinding binding)
    {
        List<BindingVariableId> out = new ArrayList<>();
        String id = binding.bindingId.get();

        if (id == null || id.isEmpty())
        {
            return out;
        }

        boolean pose = binding.getKind() == ModifierReplayBindingKind.POSE_TRACK;
        Set<String> bones = binding.bones.get();

        for (String param : type.getPerTargetParams())
        {
            out.add(BindingVariableId.extra(id, param));

            if (pose)
            {
                for (String bone : bones)
                {
                    out.add(BindingVariableId.boneExtra(id, bone, param));
                }
            }
        }

        if (pose)
        {
            for (String component : ModifierReplayCompanionWeights.selectedMaskIds(binding))
            {
                out.add(BindingVariableId.maskWeight(id, component));
            }

            for (String bone : bones)
            {
                out.add(BindingVariableId.boneWeight(id, bone));
            }
        }
        else
        {
            for (String channel : ModifierReplayCompanionWeights.selectedChannelIds(binding))
            {
                out.add(BindingVariableId.channelWeight(id, channel));
            }
        }

        return out;
    }
}
