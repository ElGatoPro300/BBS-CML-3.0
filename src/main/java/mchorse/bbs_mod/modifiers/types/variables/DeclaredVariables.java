package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.settings.values.core.ValueList;

/**
 * Ordered list of the variables a {@link VariablesModifier} declares.
 */
public class DeclaredVariables extends ValueList<DeclaredVariable>
{
    public DeclaredVariables(String id)
    {
        super(id);
    }

    public int size()
    {
        return this.list.size();
    }

    public DeclaredVariable findByUid(String uid)
    {
        if (uid == null || uid.isEmpty())
        {
            return null;
        }

        for (DeclaredVariable variable : this.list)
        {
            if (uid.equals(variable.uid.get()))
            {
                return variable;
            }
        }

        return null;
    }

    public DeclaredVariable findByName(String name)
    {
        if (name == null || name.isEmpty())
        {
            return null;
        }

        for (DeclaredVariable variable : this.list)
        {
            if (name.equals(variable.name.get()))
            {
                return variable;
            }
        }

        return null;
    }

    public void addVariable(DeclaredVariable variable)
    {
        if (variable == null || this.list.contains(variable))
        {
            return;
        }

        this.preNotify();

        if (this.findByUid(variable.uid.get()) != null)
        {
            variable.regenerateUid();
        }

        this.add(variable);
        this.sync();
        this.postNotify();
    }

    public void removeVariable(DeclaredVariable variable)
    {
        if (variable == null || !this.list.contains(variable))
        {
            return;
        }

        this.preNotify();
        this.list.remove(variable);
        this.sync();
        this.postNotify();
    }

    @Override
    protected DeclaredVariable create(String id)
    {
        return new DeclaredVariable(id);
    }
}
