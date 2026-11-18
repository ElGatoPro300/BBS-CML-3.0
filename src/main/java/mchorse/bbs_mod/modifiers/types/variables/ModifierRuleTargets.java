package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.modifiers.instances.BindingVariableId;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableFamily;
import mchorse.bbs_mod.modifiers.instances.ExposedVariableRegistry;
import mchorse.bbs_mod.modifiers.instances.LimbVariableId;
import mchorse.bbs_mod.modifiers.keyframes.ModifierTargetWeights;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * What a rule can write to: the animatable numeric / boolean parameters of the
 * modifiers of the host, and the writable instance variables of their types.
 * Variables modifiers themselves are not targets (their parameters are only
 * {@code enabled}). Zero-UI.
 */
public final class ModifierRuleTargets
{
    /**
     * @param modifierId instance id of the owner modifier
     * @param paramId    parameter id, or instance variable id
     * @param type       how overrides combine with the value
     * @param instance   whether it is an instance variable of a generator
     */
    public record Target(String modifierId, String paramId, ValueType type, boolean instance, List<String> options)
    {
        public Target(String modifierId, String paramId, ValueType type, boolean instance)
        {
            this(modifierId, paramId, type, instance, List.of());
        }

        /** The bone set of a Limbs modifier. */
        public boolean isSet()
        {
            return this.type == ValueType.SET;
        }
    }

    private ModifierRuleTargets()
    {
    }

    public static List<Target> list(List<Modifier> host)
    {
        List<Target> targets = new ArrayList<>();

        for (Modifier modifier : host)
        {
            IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

            if (type == null || modifier instanceof VariablesModifier)
            {
                continue;
            }

            for (String param : type.getAnimatableParams())
            {
                ValueType valueType = typeOf(modifier, param);

                if (valueType != null)
                {
                    targets.add(new Target(modifier.instanceId.get(), param, valueType, false));
                }
            }

            if (type.supportsScope(ModifierScope.LIMB))
            {
                targets.add(new Target(modifier.instanceId.get(), ModifierTargetWeights.TARGETS_PARAM, ValueType.SET, false));
            }

            List<ExposedVariable> variables = ExposedVariableRegistry.INSTANCE.variablesOf(type);
            for (ExposedVariable variable : variables)
            {
                /* A variable that is also a keyable parameter is the same target (the same key a rule writes to), listed above */
                if (variable.isWritable() && !type.getAnimatableParams().contains(variable.id()))
                {
                    targets.add(new Target(modifier.instanceId.get(), variable.id(), variable.type(), true, variable.enumOptions()));
                }
            }
        }

        return targets;
    }

    /** Modifiers of the host whose instances accept per-limb transform variables. */
    public static List<Modifier> limbModifiers(List<Modifier> host)
    {
        List<Modifier> out = new ArrayList<>();

        for (Modifier modifier : host)
        {
            IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

            if (type != null && !type.getVariableFamilies().isEmpty() && !(modifier instanceof VariablesModifier))
            {
                out.add(modifier);
            }
        }

        return out;
    }

    /** Modifiers of the host that have at least one Replay binding with a variable. */
    public static List<Modifier> bindingModifiers(List<Modifier> host)
    {
        List<Modifier> out = new ArrayList<>();

        for (Modifier modifier : host)
        {
            IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

            if (type == null || modifier instanceof VariablesModifier || !ModifierBindingVariables.applies(type))
            {
                continue;
            }

            for (ModifierReplayBinding binding : modifier.replayBindings.getAllTyped())
            {
                if (!ModifierBindingVariables.of(type, binding).isEmpty())
                {
                    out.add(modifier);

                    break;
                }
            }
        }

        return out;
    }

    /** A variable of a Replay binding: the id parsed and the binding it names (it may have left the modifier). */
    public record BindingMatch(BindingVariableId id, ModifierReplayBinding binding)
    {
    }

    /** @return the binding variable {@code paramId} names on {@code owner}, or {@code null} when it is not one */
    public static BindingMatch matchBinding(Modifier owner, String paramId)
    {
        IModifierType type = owner == null ? null : ModifierRegistry.INSTANCE.get(owner.getType());

        if (type == null || !ModifierBindingVariables.applies(type))
        {
            return null;
        }

        BindingVariableId id = BindingVariableId.parse(paramId, type.getPerTargetParams());

        return id == null ? null : new BindingMatch(id, owner.replayBindings.findByBindingId(id.bindingId()));
    }

    /** Whether {@code paramId} is a variable of a binding that is still on a modifier of the host, with what it names still selected. */
    public static boolean isBindingTarget(List<Modifier> host, String modifierId, String paramId)
    {
        for (Modifier modifier : host)
        {
            if (!modifier.instanceId.get().equals(modifierId))
            {
                continue;
            }

            BindingMatch match = matchBinding(modifier, paramId);

            return match != null && match.binding() != null
                && ModifierBindingVariables.of(ModifierRegistry.INSTANCE.get(modifier.getType()), match.binding()).contains(match.id());
        }

        return false;
    }

    /** A per-limb variable of a modifier: the id parsed and the descriptor of its parameter. */
    public record LimbMatch(LimbVariableId id, ExposedVariable variable)
    {
    }

    /** @return the per-limb variable {@code paramId} names on {@code owner}, or {@code null} when it is not one */
    public static LimbMatch matchLimb(Modifier owner, String paramId)
    {
        IModifierType type = owner == null ? null : ModifierRegistry.INSTANCE.get(owner.getType());

        if (type == null)
        {
            return null;
        }

        for (ExposedVariableFamily family : type.getVariableFamilies())
        {
            LimbVariableId id = family.parse(paramId);
            ExposedVariable variable = family.find(paramId);

            if (id != null && variable != null)
            {
                return new LimbMatch(id, variable);
            }
        }

        return null;
    }

    /** Whether {@code paramId} is a per-limb variable of a modifier of the host on a bone the form has. */
    public static boolean isLimbTarget(List<Modifier> host, String modifierId, String paramId, Collection<String> bones)
    {
        return isLimbTarget(host, modifierId, paramId, bones, List.of());
    }

    /**
     * Whether {@code paramId} is a per-limb variable of a modifier of the host on a member the form has: a bone, or, for the family
     * of an Action Overlay, an action slot of its model.
     */
    public static boolean isLimbTarget(List<Modifier> host, String modifierId, String paramId, Collection<String> bones, Collection<String> slots)
    {
        for (Modifier modifier : limbModifiers(host))
        {
            if (modifier.instanceId.get().equals(modifierId))
            {
                LimbMatch match = matchLimb(modifier, paramId);

                if (match == null)
                {
                    return false;
                }

                if (membersOf(modifier, paramId) == ExposedVariableFamily.Members.ACTIONS)
                {
                    return match.id().chain().isEmpty() && slots.contains(match.id().bone());
                }

                /* A bone of a body part cannot be checked against the bones of the form */
                return !match.id().chain().isEmpty() || bones.contains(match.id().bone());
            }
        }

        return false;
    }

    /** What the family of the per-limb variable {@code paramId} has one of; the bones when it is not a family variable. */
    public static ExposedVariableFamily.Members membersOf(Modifier owner, String paramId)
    {
        IModifierType type = owner == null ? null : ModifierRegistry.INSTANCE.get(owner.getType());

        if (type != null)
        {
            for (ExposedVariableFamily family : type.getVariableFamilies())
            {
                if (family.parse(paramId) != null && family.find(paramId) != null)
                {
                    return family.members();
                }
            }
        }

        return ExposedVariableFamily.Members.BONES;
    }

    /**
     * Value type of a target of {@code owner}: a parameter (number or boolean) or a writable instance variable of its type
     * (any type, including enum and color); {@code null} when it is neither.
     */
    public static ValueType typeOfTarget(Modifier owner, String paramId)
    {
        IModifierType modifierType = owner == null ? null : ModifierRegistry.INSTANCE.get(owner.getType());

        if (modifierType != null && modifierType.getAnimatableParams().contains(paramId))
        {
            return typeOf(owner, paramId);
        }

        /* Not a keyable parameter: an instance variable of the type (a value with the same id on the modifier is not the target) */
        ExposedVariable variable = variableOf(owner, paramId);

        return variable == null ? null : variable.type();
    }

    /** The options of an enum target of {@code owner}, or an empty list. */
    public static List<String> optionsOfTarget(Modifier owner, String paramId)
    {
        ExposedVariable variable = variableOf(owner, paramId);

        return variable == null ? List.of() : variable.enumOptions();
    }

    private static ExposedVariable variableOf(Modifier owner, String paramId)
    {
        IModifierType type = owner == null ? null : ModifierRegistry.INSTANCE.get(owner.getType());

        return type == null ? null : ExposedVariableRegistry.INSTANCE.find(type, paramId);
    }

    /** Value type of a parameter, or {@code null} when it is not a number or boolean. */
    public static ValueType typeOf(Modifier modifier, String paramId)
    {
        BaseValue value = modifier.get(paramId);

        if (value instanceof ValueBoolean)
        {
            return ValueType.BOOL;
        }

        if (value instanceof ValueInt)
        {
            return ValueType.INT;
        }

        return value instanceof ValueFloat ? ValueType.FLOAT : null;
    }
}
