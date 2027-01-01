package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.variables.VariableReferences;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Makes and takes out the variables of a host for the guided menus, with their keys. Zero-UI.
 *
 * @param host every modifier that runs together
 * @param maps the keys of the host, or {@code null} without them
 */
public record RuleVariables(List<Modifier> host, ModifierKeyframeMaps maps)
{
    private static String pathOf(VariablesModifier owner, DeclaredVariable variable)
    {
        return ModifierKeyframePaths.variablePath(owner.instanceId.get(), variable.uid.get());
    }

    /** @return a new modifier, in no stack yet, with a name no other one has */
    public VariablesModifier make()
    {
        VariablesModifier made = new VariablesModifier();

        made.name.set(freeName(this.host));

        return made;
    }

    /** @return the default name, with a number when another one of the host has it */
    static String freeName(List<Modifier> host)
    {
        Set<String> names = new HashSet<>();

        for (Modifier modifier : host)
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

    /**
     * @param wanted its name, which gets a number when it is taken
     * @param from   the path of the keys it starts with, or {@code null}
     */
    public DeclaredVariable declare(VariablesModifier owner, String wanted, float value, String from)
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
        variable.value.set(value);
        owner.variables.addVariable(variable);

        if (from != null)
        {
            this.copyKeys(from, pathOf(owner, variable));
        }

        return variable;
    }

    private void copyKeys(String from, String to)
    {
        if (this.maps == null || !this.maps.decides(from))
        {
            return;
        }

        KeyframeChannel<?> channel = this.maps.get(from);
        BaseType keys = channel == null || channel.isEmpty() ? null : channel.toData();

        this.maps.importChannels(keys instanceof MapType map ? Map.of(to, map) : Map.of(), Map.of(to, this.maps.getExpression(from)));
    }

    public boolean isKeyed(RuleLink link)
    {
        return this.maps != null && this.maps.decides(pathOf(link.owner(), link.variable()));
    }

    /** @return one link for each variable that nothing would read without some rules */
    public List<RuleLink> unused(Collection<RuleLink> leaving)
    {
        Set<VariableRule> rules = new HashSet<>();
        Set<String> seen = new HashSet<>();
        List<RuleLink> unused = new ArrayList<>();

        leaving.forEach((link) -> rules.add(link.rule()));

        for (RuleLink link : leaving)
        {
            if (seen.add(link.variable().uid.get()) && !this.isRead(link, rules))
            {
                unused.add(link);
            }
        }

        return unused;
    }

    private boolean isRead(RuleLink of, Set<VariableRule> leaving)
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

    /** @return the names of the variables with keys that go away with some rules */
    public List<String> losses(Collection<RuleLink> leaving)
    {
        return this.unused(leaving).stream().filter(this::isKeyed).map((link) -> link.variable().name.get()).toList();
    }

    /** Takes some rules out, and the variables nothing else reads with their keys. */
    public void remove(Collection<RuleLink> leaving)
    {
        List<RuleLink> unused = this.unused(leaving);
        List<String> paths = new ArrayList<>();

        leaving.forEach((link) -> link.owner().rules.removeRule(link.rule()));

        for (RuleLink link : unused)
        {
            if (this.isKeyed(link))
            {
                String path = pathOf(link.owner(), link.variable());

                this.maps.setExpression(path, "");
                paths.add(path);
            }

            link.owner().variables.removeVariable(link.variable());
        }

        if (!paths.isEmpty())
        {
            this.maps.removeChannels(paths);
        }
    }

    /**
     * Takes a modifier out of its stack when nothing is left in it.
     *
     * @return whether it did
     */
    public boolean clear(VariablesModifier owner)
    {
        if (!owner.variables.getAllTyped().isEmpty() || !owner.rules.getAllTyped().isEmpty() || this.hasKeys(owner) || !(owner.getParent() instanceof ModifierStack stack))
        {
            return false;
        }

        stack.removeModifier(owner);

        return true;
    }

    private boolean hasKeys(Modifier modifier)
    {
        boolean[] keyed = {false};

        if (this.maps != null)
        {
            this.maps.forEachPath((path) -> keyed[0] |= modifier.instanceId.get().equals(ModifierKeyframePaths.extractInstanceId(path)));
        }

        return keyed[0];
    }
}
