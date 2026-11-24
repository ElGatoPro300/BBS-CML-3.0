package mchorse.bbs_mod.modifiers.instances;

import mchorse.bbs_mod.modifiers.overrides.ModifierOwnTime;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.resources.Link;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Open registry of extra exposed variables per modifier type. A type declares
 * its own through {@link IModifierType#getExposedVariables()}; a later change,
 * a forgotten variable or an addon adds more here without touching the type.
 * {@link #variablesOf(IModifierType)} returns both.
 */
public final class ExposedVariableRegistry
{
    public static final ExposedVariableRegistry INSTANCE = new ExposedVariableRegistry();

    private final Map<Link, List<ExposedVariable>> extras = new HashMap<>();

    private ExposedVariableRegistry()
    {
    }

    /**
     * @return {@code false} when the type (or an earlier extra) already has a
     *         variable with that id; nothing is added then
     */
    public synchronized boolean register(IModifierType type, ExposedVariable variable)
    {
        if (type == null || variable == null || variable.id() == null || variable.id().isEmpty())
        {
            return false;
        }

        for (ExposedVariable existing : this.variablesOf(type))
        {
            if (existing.id().equals(variable.id()))
            {
                return false;
            }
        }

        this.extras.computeIfAbsent(type.getId(), (id) -> new ArrayList<>()).add(variable);

        return true;
    }

    /** Own variables of the type followed by the registered extras and, for a type that reads its own time, the universal {@code time}. */
    public synchronized List<ExposedVariable> variablesOf(IModifierType type)
    {
        List<ExposedVariable> all = new ArrayList<>();

        if (type == null)
        {
            return all;
        }

        all.addAll(type.getExposedVariables());
        all.addAll(this.extras.getOrDefault(type.getId(), List.of()));

        /* A type that declares a variable with that id itself keeps its own */
        if (type.readsOwnTime() && all.stream().noneMatch((variable) -> variable.id().equals(ModifierOwnTime.ID)))
        {
            all.add(ModifierOwnTime.VARIABLE);
        }

        return all;
    }

    public synchronized ExposedVariable find(IModifierType type, String id)
    {
        for (ExposedVariable variable : this.variablesOf(type))
        {
            if (variable.id().equals(id))
            {
                return variable;
            }
        }

        return null;
    }

    /**
     * The descriptor of a variable of the type: an own or extra variable by its id, or a
     * parameter of one of its families when the id is a per-limb variable.
     */
    public synchronized ExposedVariable findVariable(IModifierType type, String id)
    {
        ExposedVariable variable = this.find(type, id);

        if (variable != null || type == null)
        {
            return variable;
        }

        for (ExposedVariableFamily family : type.getVariableFamilies())
        {
            variable = family.find(id);

            if (variable != null)
            {
                return variable;
            }
        }

        return null;
    }

    /** Removes every extra (tests, resource reloads). */
    public synchronized void clearExtras()
    {
        this.extras.clear();
    }
}
