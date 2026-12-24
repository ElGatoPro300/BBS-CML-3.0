package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.variables.VariableReferences;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Gives some limbs of a modifier values of their own: it chooses them as its targets, and makes the variables and the rules that write those values. It reads
 * back what it made, so it can be changed later, and leaves the rules of the author alone. Zero-UI.
 *
 * <p>What is asked for is the whole of it: a limb or a value that is not there any more is taken out.</p>
 */
public final class LimbRulesEdit
{
    private final Modifier target;
    private final List<Modifier> host;
    private final ModifierKeyframeMaps maps;
    private final List<LimbRule> rules;
    /** The modifier the values are in, or {@code null} when there are none yet. */
    private final VariablesModifier owner;

    /**
     * @param target the modifier; it does not have to be in a stack yet
     * @param host   every modifier that runs with it
     * @param maps   the keys of the host, or {@code null} without them
     */
    public LimbRulesEdit(Modifier target, List<Modifier> host, ModifierKeyframeMaps maps)
    {
        this.target = target;
        this.host = host;
        this.maps = maps;
        this.rules = LimbRule.of(target, host);
        this.owner = this.rules.isEmpty() ? null : this.rules.get(0).owner();
    }

    /** @return the limbs it acts on: the stored ones and the ones that are keyed */
    public Set<String> limbs()
    {
        Set<String> limbs = new LinkedHashSet<>(this.target.targetFilter.targets.get());

        if (this.maps != null)
        {
            this.maps.forEachPath((path) ->
            {
                if (ModifierKeyframePaths.isTargetPath(path) && ModifierKeyframePaths.extractInstanceId(path).equals(this.target.instanceId.get()) && this.maps.decides(path))
                {
                    limbs.add(ModifierKeyframePaths.extractTargetLimbPath(path));
                }
            });
        }

        return limbs;
    }

    /** @return the values some limb has of its own */
    public Set<String> params()
    {
        Set<String> params = new LinkedHashSet<>();

        this.rules.forEach((rule) -> params.add(rule.param()));

        return params;
    }

    /** @return the names of the variables with keys that would be lost */
    public List<String> losses(Collection<String> limbs, Collection<String> params)
    {
        List<String> names = new ArrayList<>();

        for (LimbRule rule : this.unused(limbs, params))
        {
            if (this.maps != null && this.maps.decides(pathOf(rule)))
            {
                names.add(rule.variable().name.get());
            }
        }

        return names;
    }

    /**
     * @param together one variable for the limbs that are new (the one the others share, if they do), instead of one for each. The ones that are there keep theirs
     * @return the Variables modifier the values are in, or {@code null} when there are none
     */
    public VariablesModifier apply(Collection<String> limbs, Collection<String> params, boolean together)
    {
        ModifierStack stack = this.target.getParent() instanceof ModifierStack parent ? parent : null;

        if (stack == null)
        {
            throw new IllegalStateException("the modifier has to be in a stack");
        }

        /* The whole stack is one change, so one undo takes all of it back */
        stack.preNotify(IValueListener.FLAG_UNMERGEABLE);

        try
        {
            this.choose(limbs);
            this.remove(limbs, params);

            VariablesModifier owner = this.add(stack, limbs, params, together);

            return this.clear(owner) ? null : owner;
        }
        finally
        {
            stack.postNotify(IValueListener.FLAG_UNMERGEABLE);
        }
    }

    private void choose(Collection<String> limbs)
    {
        List<String> keyed = new ArrayList<>();

        for (String limb : this.limbs())
        {
            String path = ModifierKeyframePaths.targetPath(this.target.instanceId.get(), limb);

            if (!limbs.contains(limb) && this.maps != null && this.maps.get(path) != null)
            {
                keyed.add(path);
            }
        }

        if (!keyed.isEmpty())
        {
            this.maps.removeChannels(keyed);
        }

        this.target.targetFilter.scope.set(ModifierScope.LIMB.id);
        this.target.targetFilter.targets.set(new HashSet<>(limbs));
    }

    private void remove(Collection<String> limbs, Collection<String> params)
    {
        List<LimbRule> unused = this.unused(limbs, params);

        for (LimbRule rule : List.copyOf(this.rules))
        {
            if (!limbs.contains(rule.limb()) || !params.contains(rule.param()))
            {
                rule.owner().rules.removeRule(rule.rule());
                this.rules.remove(rule);
            }
        }

        List<String> paths = new ArrayList<>();

        for (LimbRule rule : unused)
        {
            String path = pathOf(rule);

            if (this.maps != null && this.maps.decides(path))
            {
                this.maps.setExpression(path, "");
                paths.add(path);
            }

            rule.owner().variables.removeVariable(rule.variable());
        }

        if (!paths.isEmpty())
        {
            this.maps.removeChannels(paths);
        }
    }

    /** One rule for each variable that nothing would read any more. */
    private List<LimbRule> unused(Collection<String> limbs, Collection<String> params)
    {
        Set<VariableRule> leaving = new HashSet<>();
        List<LimbRule> unused = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        for (LimbRule rule : this.rules)
        {
            if (!limbs.contains(rule.limb()) || !params.contains(rule.param()))
            {
                leaving.add(rule.rule());
            }
        }

        for (LimbRule rule : this.rules)
        {
            if (leaving.contains(rule.rule()) && seen.add(rule.variable().uid.get()) && !this.isRead(rule, leaving))
            {
                unused.add(rule);
            }
        }

        return unused;
    }

    private boolean isRead(LimbRule of, Set<VariableRule> leaving)
    {
        String name = of.variable().name.get();

        for (Modifier modifier : this.host)
        {
            if (!(modifier instanceof VariablesModifier variables) || variables != of.owner() && !of.variable().published.get())
            {
                continue;
            }

            List<String> texts = new ArrayList<>();

            for (VariableRule rule : variables.rules.getAllTyped())
            {
                if (!leaving.contains(rule))
                {
                    texts.add(rule.condition.get());
                    texts.add(rule.expression.get());
                }
            }

            if (VariableReferences.count("var." + name, texts) > 0 || VariableReferences.count("var." + of.owner().name.get() + "." + name, texts) > 0)
            {
                return true;
            }
        }

        return false;
    }

    /** @return the variable several limbs have for a value already, or {@code null} */
    private DeclaredVariable shared(String param)
    {
        Set<String> seen = new HashSet<>();

        for (LimbRule rule : this.rules)
        {
            if (rule.owner() == this.owner && rule.param().equals(param) && !seen.add(rule.variable().uid.get()))
            {
                return rule.variable();
            }
        }

        return null;
    }

    private VariablesModifier add(ModifierStack stack, Collection<String> limbs, Collection<String> params, boolean together)
    {
        VariablesModifier owner = this.owner;
        VariablesModifier made = null;

        for (String param : params)
        {
            DeclaredVariable shared = together ? this.shared(param) : null;

            for (String limb : limbs)
            {
                if (this.rules.stream().anyMatch((rule) -> rule.limb().equals(limb) && rule.param().equals(param)) || LimbRule.isByHand(this.target, this.host, limb, param))
                {
                    continue;
                }

                if (owner == null)
                {
                    owner = made = new VariablesModifier();
                    owner.name.set(this.freeModifierName());
                }

                DeclaredVariable variable = shared == null ? this.declare(owner, together ? param : nameOf(limb) + "_" + param, param) : shared;

                shared = together ? variable : null;
                owner.rules.addRule(LimbRule.create(this.target, limb, param, variable));
            }
        }

        if (made != null)
        {
            stack.addModifier(stack.getAllTyped().indexOf(this.target) + 1, made);
        }

        return owner;
    }

    /**
     * Takes the modifier the values were in out of its stack when nothing is left in it.
     *
     * @return whether it did
     */
    private boolean clear(VariablesModifier owner)
    {
        if (owner == null || owner != this.owner || !owner.variables.getAllTyped().isEmpty() || !owner.rules.getAllTyped().isEmpty()
            || this.isKeyed(owner) || !(owner.getParent() instanceof ModifierStack stack))
        {
            return false;
        }

        stack.removeModifier(owner);

        return true;
    }

    private boolean isKeyed(Modifier modifier)
    {
        boolean[] keyed = {false};

        if (this.maps != null)
        {
            this.maps.forEachPath((path) -> keyed[0] |= modifier.instanceId.get().equals(ModifierKeyframePaths.extractInstanceId(path)));
        }

        return keyed[0];
    }

    /** A variable that starts as the modifier is, with its keys too, so nothing changes until it does. */
    private DeclaredVariable declare(VariablesModifier owner, String wanted, String param)
    {
        DeclaredVariable variable = new DeclaredVariable();
        Set<String> names = new HashSet<>();

        owner.variables.getAllTyped().forEach((other) -> names.add(other.name.get()));

        String name = wanted;

        for (int i = 2; VariableNames.check(name, names, null, false) != VariableNames.Result.OK; i++)
        {
            name = wanted + "_" + i;
        }

        variable.name.set(name);
        variable.value.set(this.target.get(param) instanceof BaseValue value && value.toData().isNumeric() ? value.toData().asNumeric().floatValue() : 0F);
        owner.variables.addVariable(variable);
        this.copyKeys(param, ModifierKeyframePaths.variablePath(owner.instanceId.get(), variable.uid.get()));

        return variable;
    }

    private void copyKeys(String param, String to)
    {
        String from = ModifierKeyframePaths.path(this.target.instanceId.get(), param);

        if (this.maps == null || !this.maps.decides(from))
        {
            return;
        }

        KeyframeChannel<?> channel = this.maps.get(from);
        BaseType keys = channel == null || channel.isEmpty() ? null : channel.toData();

        this.maps.importChannels(keys instanceof MapType map ? Map.of(to, map) : Map.of(), Map.of(to, this.maps.getExpression(from)));
    }

    private String freeModifierName()
    {
        Set<String> names = new HashSet<>();

        for (Modifier modifier : this.host)
        {
            if (modifier instanceof VariablesModifier variables)
            {
                names.add(variables.name.get());
            }
        }

        String name = VariablesModifier.DEFAULT_NAME;

        for (int i = 2; names.contains(name); i++)
        {
            name = VariablesModifier.DEFAULT_NAME + "_" + i;
        }

        return name;
    }

    /** The name of a limb as a formula can have it, with the body parts it is in. */
    private static String nameOf(String limb)
    {
        LimbTarget target = LimbTarget.parse(limb);
        StringBuilder name = new StringBuilder();

        for (String part : target.getChain())
        {
            name.append("part").append(part).append('_');
        }

        String safe = name.append(target.isSelf() ? LimbTarget.SELF_SEGMENT : target.getBone()).toString().replaceAll("[^A-Za-z0-9_]", "_");

        /* A name in another alphabet leaves nothing to read */
        safe = safe.matches("_+") ? LimbTarget.LIMB_SEGMENT : safe;

        return Character.isDigit(safe.charAt(0)) ? "_" + safe : safe;
    }

    private static String pathOf(LimbRule rule)
    {
        return ModifierKeyframePaths.variablePath(rule.owner().instanceId.get(), rule.variable().uid.get());
    }
}
