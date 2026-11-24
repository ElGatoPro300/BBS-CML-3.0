package mchorse.bbs_mod.modifiers.instances;

import mchorse.bbs_mod.modifiers.overrides.ModifierTargetOverrides;

import java.util.Collection;

/**
 * Id of a variable of a Replay binding (see {@link ModifierTargetOverrides} for what each one changes):
 * <ul>
 *   <li>{@code binding.<id>.<param>}: extra of a parameter on the binding</li>
 *   <li>{@code binding.<id>.bone.<bone>.<param>}: extra of a parameter on one of its bones</li>
 *   <li>{@code binding.<id>.weight.channel.<channel>}, {@code .weight.bone.<bone>}, {@code .weight.mask.<component>}: weights</li>
 * </ul>
 * Binding ids are UUIDs, so they have no dots; the rest is read with the parameter ids the type knows, so bone
 * names with dots work. Domain-pure.
 *
 * @param bindingId id of the binding
 * @param kind      what the variable is about
 * @param leaf      bone, channel or mask component; empty for the extra on the binding itself
 * @param param     parameter id of the extras; empty for the weights
 */
public record BindingVariableId(String bindingId, Kind kind, String leaf, String param)
{
    public enum Kind
    {
        EXTRA,
        BONE_EXTRA,
        CHANNEL_WEIGHT,
        BONE_WEIGHT,
        MASK_WEIGHT
    }

    private static final String BINDING = "binding.";
    private static final String BONE = "bone.";
    private static final String WEIGHT_CHANNEL = "weight.channel.";
    private static final String WEIGHT_BONE = "weight.bone.";
    private static final String WEIGHT_MASK = "weight.mask.";

    public static BindingVariableId extra(String bindingId, String param)
    {
        return new BindingVariableId(bindingId, Kind.EXTRA, "", param);
    }

    public static BindingVariableId boneExtra(String bindingId, String bone, String param)
    {
        return new BindingVariableId(bindingId, Kind.BONE_EXTRA, bone, param);
    }

    public static BindingVariableId channelWeight(String bindingId, String channel)
    {
        return new BindingVariableId(bindingId, Kind.CHANNEL_WEIGHT, channel, "");
    }

    public static BindingVariableId boneWeight(String bindingId, String bone)
    {
        return new BindingVariableId(bindingId, Kind.BONE_WEIGHT, bone, "");
    }

    public static BindingVariableId maskWeight(String bindingId, String component)
    {
        return new BindingVariableId(bindingId, Kind.MASK_WEIGHT, component, "");
    }

    /**
     * @param params parameter ids of the type's per-target extras; the longest one that ends the id wins
     * @return {@code null} when the id is not a binding variable
     */
    public static BindingVariableId parse(String id, Collection<String> params)
    {
        if (id == null || !id.startsWith(BINDING))
        {
            return null;
        }

        int dot = id.indexOf('.', BINDING.length());

        if (dot <= BINDING.length())
        {
            return null;
        }

        String bindingId = id.substring(BINDING.length(), dot);
        String rest = id.substring(dot + 1);

        if (rest.startsWith(WEIGHT_CHANNEL))
        {
            return leafOf(bindingId, Kind.CHANNEL_WEIGHT, rest.substring(WEIGHT_CHANNEL.length()));
        }

        if (rest.startsWith(WEIGHT_BONE))
        {
            return leafOf(bindingId, Kind.BONE_WEIGHT, rest.substring(WEIGHT_BONE.length()));
        }

        if (rest.startsWith(WEIGHT_MASK))
        {
            return leafOf(bindingId, Kind.MASK_WEIGHT, rest.substring(WEIGHT_MASK.length()));
        }

        if (params.contains(rest))
        {
            return extra(bindingId, rest);
        }

        if (!rest.startsWith(BONE))
        {
            return null;
        }

        String boneAndParam = rest.substring(BONE.length());
        String match = null;

        for (String param : params)
        {
            boolean ends = boneAndParam.length() > param.length() + 1 && boneAndParam.endsWith("." + param);

            if (ends && (match == null || param.length() > match.length()))
            {
                match = param;
            }
        }

        return match == null ? null : boneExtra(bindingId, boneAndParam.substring(0, boneAndParam.length() - match.length() - 1), match);
    }

    private static BindingVariableId leafOf(String bindingId, Kind kind, String leaf)
    {
        return leaf.isEmpty() ? null : new BindingVariableId(bindingId, kind, leaf, "");
    }

    /** The id the runtime reads, the same string {@link ModifierTargetOverrides} builds. */
    public String id()
    {
        switch (this.kind)
        {
            case EXTRA:
                return ModifierTargetOverrides.bindingId(this.bindingId, this.param);
            case BONE_EXTRA:
                return ModifierTargetOverrides.bindingBoneId(this.bindingId, this.leaf, this.param);
            case CHANNEL_WEIGHT:
                return ModifierTargetOverrides.channelWeightId(this.bindingId, this.leaf);
            case BONE_WEIGHT:
                return ModifierTargetOverrides.boneWeightId(this.bindingId, this.leaf);
            default:
                return ModifierTargetOverrides.maskWeightId(this.bindingId, this.leaf);
        }
    }
}
