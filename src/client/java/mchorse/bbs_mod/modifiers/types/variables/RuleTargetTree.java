package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.instances.BindingVariableId;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableFamily;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableRegistry;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierFamily;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.registry.DopeParamGroup;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.ui.ModifierLabels;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.client.ModifierClientDescriptors;
import mchorse.bbs_mod.ui.UIKeys;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The targets a rule can write to, as the tree its picker shows: one group per modifier of the host (in stack order) holding
 * its parameters and variables, and, for the modifiers that have them, a group of limbs (each bone with its channels) and a
 * group of bindings (each binding with what it exposes). What can be picked is what {@link ModifierRuleTargets} lists; this
 * class only arranges it.
 */
public final class RuleTargetTree
{
    /** What picking a leaf does; the block of the rule writes the target. */
    public interface Picks
    {
        void target(ModifierRuleTargets.Target target);

        void limb(Modifier modifier, String bone, ExposedVariable param);

        void binding(Modifier modifier, BindingVariableId id);
    }

    private RuleTargetTree()
    {
    }

    /**
     * @param first the family whose modifiers go before the others
     * @param slots the action slots of the form, the members of the family of an Action Overlay (the other families have the bones)
     */
    public static List<RuleTargetNode> build(List<Modifier> host, ModifierFamily first, List<String> bones, List<String> slots, Picks picks)
    {
        List<ModifierRuleTargets.Target> targets = ModifierRuleTargets.list(host);
        List<Modifier> limbOwners = ModifierRuleTargets.limbModifiers(host);
        List<Modifier> bindingOwners = ModifierRuleTargets.bindingModifiers(host);
        List<RuleTargetNode> roots = new ArrayList<>();
        List<RuleTargetNode> others = new ArrayList<>();

        for (int i = 0; i < host.size(); i++)
        {
            Modifier modifier = host.get(i);
            int position = i + 1;
            String id = modifier.instanceId.get();
            List<RuleTargetNode> children = params(modifier, targets, picks);

            if (limbOwners.contains(modifier))
            {
                RuleTargetNode limbs = limbs(modifier, bones, slots, picks);

                if (limbs != null)
                {
                    children.add(limbs);
                }
            }

            if (bindingOwners.contains(modifier))
            {
                children.add(bindings(modifier, picks));
            }

            if (!children.isEmpty())
            {
                IModifierClientDescriptor descriptor = ModifierClientDescriptors.INSTANCE.get(modifier.getType());
                int accent = descriptor == null ? 0xA9B5CF : descriptor.getMenuAccentColor();

                (first.has(modifier) ? roots : others).add(RuleTargetNode.group(id, () -> IKey.constant(position + ". " + typeName(modifier).get()), accent, () -> children));
            }
        }

        roots.addAll(others);

        return roots;
    }

    /**
     * The parameters of a modifier: the ones that are in a group the type declares for its tracks (the channels of a color, say)
     * go under a row with the name of the group, as the timeline has them, so repeated names can be told apart; the others stay
     * as plain rows, before the groups.
     */
    private static List<RuleTargetNode> params(Modifier modifier, List<ModifierRuleTargets.Target> targets, Picks picks)
    {
        String id = modifier.instanceId.get();
        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());
        IModifierClientDescriptor descriptor = ModifierClientDescriptors.INSTANCE.get(modifier.getType());
        List<DopeParamGroup> groups = type == null ? List.of() : type.getDopeParamGroups();
        Set<String> grouped = new HashSet<>();
        List<ModifierRuleTargets.Target> own = new ArrayList<>();
        List<RuleTargetNode> rows = new ArrayList<>();

        for (DopeParamGroup group : groups)
        {
            grouped.addAll(group.params());
        }

        for (ModifierRuleTargets.Target target : targets)
        {
            if (target.modifierId().equals(id))
            {
                own.add(target);

                if (!grouped.contains(target.paramId()))
                {
                    rows.add(paramLeaf(modifier, target, id + "/" + target.paramId(), picks));
                }
            }
        }

        for (DopeParamGroup group : groups)
        {
            List<RuleTargetNode> leaves = new ArrayList<>();

            for (String paramId : group.params())
            {
                for (ModifierRuleTargets.Target target : own)
                {
                    if (target.paramId().equals(paramId))
                    {
                        leaves.add(paramLeaf(modifier, target, id + "/" + target.paramId(), picks));
                    }
                }
            }

            if (!leaves.isEmpty())
            {
                IKey label = descriptor == null ? IKey.constant(group.id()) : descriptor.getDopeParamGroupLabel(group.id());

                rows.add(RuleTargetNode.group(id + "/group." + group.id(), () -> label, () -> leaves));
            }
        }

        return rows;
    }

    private static RuleTargetNode paramLeaf(Modifier modifier, ModifierRuleTargets.Target target, String id, Picks picks)
    {
        return RuleTargetNode.leaf(id, () -> paramLabel(modifier, target), () -> picks.target(target));
    }

    /** The limbs of a modifier: a leaf per bone when the family has one parameter, else a group per bone with a leaf per channel. */
    private static RuleTargetNode limbs(Modifier modifier, List<String> bones, List<String> slots, Picks picks)
    {
        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());
        List<ExposedVariable> params = new ArrayList<>();
        boolean actions = false;

        if (type == null)
        {
            return null;
        }

        for (ExposedVariableFamily family : type.getVariableFamilies())
        {
            params.addAll(family.params());
            actions |= family.members() == ExposedVariableFamily.Members.ACTIONS;
        }

        /* The family of an Action Overlay has the action slots of the form for members; the others have its bones */
        List<String> members = actions ? slots : bones;
        boolean ofActions = actions;

        if (params.isEmpty() || members.isEmpty())
        {
            return null;
        }

        String base = modifier.instanceId.get() + "/limbs";

        return RuleTargetNode.group(base, () -> ofActions ? UIKeys.FORMS_EDITORS_MODEL_ACTIONS : UIKeys.FORMS_EDITORS_MODIFIERS_LIMBS, () ->
        {
            List<RuleTargetNode> rows = new ArrayList<>();

            for (String bone : members)
            {
                if (params.size() == 1)
                {
                    rows.add(RuleTargetNode.leaf(base + "/" + bone, () -> IKey.constant(bone), () -> picks.limb(modifier, bone, params.get(0))));

                    continue;
                }

                rows.add(RuleTargetNode.group(base + "/" + bone, () -> IKey.constant(bone), () ->
                {
                    List<RuleTargetNode> channels = new ArrayList<>();

                    for (ExposedVariable param : params)
                    {
                        channels.add(RuleTargetNode.leaf(base + "/" + bone + "/" + param.id(), () -> L10n.lang(param.nameKey()), () -> picks.limb(modifier, bone, param)));
                    }

                    return channels;
                }));
            }

            return rows;
        });
    }

    /** The bindings of a modifier that expose variables: a group per binding with a leaf per variable. */
    private static RuleTargetNode bindings(Modifier modifier, Picks picks)
    {
        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());
        String base = modifier.instanceId.get() + "/bindings";

        return RuleTargetNode.group(base, () -> UIKeys.FORMS_EDITORS_MODIFIERS_BINDINGS, () ->
        {
            List<RuleTargetNode> rows = new ArrayList<>();
            int position = 0;

            for (ModifierReplayBinding binding : modifier.replayBindings.getAllTyped())
            {
                List<BindingVariableId> variables = ModifierBindingVariables.of(type, binding);

                if (variables.isEmpty())
                {
                    continue;
                }

                position += 1;

                String id = base + "/" + binding.bindingId.get();
                int number = position;

                rows.add(RuleTargetNode.group(id, () -> IKey.constant(number + ". " + bindingName(binding)), () ->
                {
                    List<RuleTargetNode> leaves = new ArrayList<>();

                    for (BindingVariableId variable : variables)
                    {
                        leaves.add(RuleTargetNode.leaf(id + "/" + variable.id(), () -> bindingVariableLabel(modifier, binding, variable), () -> picks.binding(modifier, variable)));
                    }

                    return leaves;
                }));
            }

            return rows;
        });
    }

    public static IKey typeName(Modifier modifier)
    {
        IModifierClientDescriptor descriptor = modifier == null ? null : ModifierClientDescriptors.INSTANCE.get(modifier.getType());

        return descriptor == null ? IKey.constant("?") : ModifierLabels.of(modifier, descriptor.getDisplayName());
    }

    /** The name of a target inside its modifier: a parameter as the tracks name it, a variable as the catalog names it, or the limbs set. */
    public static IKey paramLabel(Modifier modifier, ModifierRuleTargets.Target target)
    {
        IModifierClientDescriptor descriptor = modifier == null ? null : ModifierClientDescriptors.INSTANCE.get(modifier.getType());

        if (target.isSet())
        {
            return UIKeys.FORMS_EDITORS_MODIFIERS_RULES_TARGET_BONES;
        }

        if (target.instance())
        {
            IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());
            ExposedVariable variable = ExposedVariableRegistry.INSTANCE.find(type, target.paramId());

            return variable == null ? IKey.constant(target.paramId()) : L10n.lang(variable.nameKey());
        }

        return descriptor == null ? IKey.constant(target.paramId()) : descriptor.getAnimatableParamLabel(target.paramId());
    }

    public static String bindingName(ModifierReplayBinding binding)
    {
        String path = binding.targetPath.get();

        return path == null || path.isEmpty() ? binding.bindingId.get() : path;
    }

    /** What a binding variable is about, named as the Bindings tracks of the timeline name them. */
    public static IKey bindingVariableLabel(Modifier modifier, ModifierReplayBinding binding, BindingVariableId id)
    {
        IModifierClientDescriptor descriptor = modifier == null ? null : ModifierClientDescriptors.INSTANCE.get(modifier.getType());
        IKey param = descriptor == null ? IKey.constant(id.param()) : descriptor.getAnimatableParamLabel(id.param());
        IKey weight = UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_CHANNEL_WEIGHT;

        switch (id.kind())
        {
            case EXTRA:
                return param;
            case BONE_EXTRA:
                return IKey.constant(id.leaf() + " · " + param.get());
            case CHANNEL_WEIGHT:
                return UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_WEIGHT.format(
                    IKey.constant("*".equals(id.leaf()) ? bindingName(binding) : id.leaf()), weight
                );
            default:
                return UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_WEIGHT.format(IKey.constant(id.leaf()), weight);
        }
    }
}
