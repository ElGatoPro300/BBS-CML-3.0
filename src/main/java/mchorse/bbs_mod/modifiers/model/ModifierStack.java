package mchorse.bbs_mod.modifiers.model;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueList;
import mchorse.bbs_mod.utils.CollectionUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Ordered, polymorphic list of modifiers. Index 0 is the top of the stack
 * (the first row of the panel) and is evaluated first, as in Blender. Elements are serialized with a type key through
 * {@link ModifierRegistry}, so use the modifier methods below instead of
 * {@code add(...)} to keep ids and instance ids consistent.
 */
public class ModifierStack extends ValueList<Modifier>
{
    private final ModifierStackKind kind;

    public ModifierStack(String id, ModifierStackKind kind)
    {
        super(id);

        this.kind = kind;
    }

    public ModifierStackKind getKind()
    {
        return this.kind;
    }

    /**
     * Whether the type of the modifier may live in this kind of stack. Unknown types are kept (their data must survive).
     */
    public boolean accepts(Modifier modifier)
    {
        IModifierType type = modifier == null ? null : ModifierRegistry.INSTANCE.getData(modifier);

        return type == null || type.supportsStack(this.kind);
    }

    public int size()
    {
        return this.list.size();
    }

    public Modifier findByInstanceId(String instanceId)
    {
        for (Modifier modifier : this.list)
        {
            if (modifier.instanceId.get().equals(instanceId))
            {
                return modifier;
            }
        }

        return null;
    }

    public void addModifier(Modifier modifier)
    {
        this.addModifier(this.list.size(), modifier);
    }

    public void addModifier(int index, Modifier modifier)
    {
        /* A type that does not belong in this kind of stack never gets in (see IModifierType#supportsStack) */
        if (this.list.contains(modifier) || !this.accepts(modifier))
        {
            return;
        }

        this.preNotify();

        if (this.findByInstanceId(modifier.instanceId.get()) != null)
        {
            modifier.regenerateInstanceId();
        }

        this.add(index, modifier);
        this.sync();
        this.postNotify();
    }

    /**
     * Puts several modifiers in at an index (the end when it is out of range), as one change. The ones that do not belong in this kind
     * of stack, or are in it already, are left out; one whose instance id is taken gets another.
     *
     * @return the modifiers that went in, in order
     */
    public List<Modifier> addModifiers(int index, List<Modifier> modifiers)
    {
        List<Modifier> accepted = new ArrayList<>();

        for (Modifier modifier : modifiers)
        {
            if (modifier != null && !this.list.contains(modifier) && !accepted.contains(modifier) && this.accepts(modifier))
            {
                accepted.add(modifier);
            }
        }

        if (accepted.isEmpty())
        {
            return accepted;
        }

        int at = index < 0 || index > this.list.size() ? this.list.size() : index;

        this.preNotify();

        for (Modifier modifier : accepted)
        {
            if (this.findByInstanceId(modifier.instanceId.get()) != null)
            {
                modifier.regenerateInstanceId();
            }

            this.add(at, modifier);
            at += 1;
        }

        this.sync();
        this.postNotify();

        return accepted;
    }

    public void removeModifier(Modifier modifier)
    {
        if (!this.list.contains(modifier))
        {
            return;
        }

        this.preNotify();
        this.list.remove(modifier);
        this.sync();
        this.postNotify();
    }

    public void moveModifier(int from, int to)
    {
        if (from == to || !CollectionUtils.inRange(this.list, from) || !CollectionUtils.inRange(this.list, to))
        {
            return;
        }

        if (!ModifierLockRules.allowsMove(this.list, from, to))
        {
            return;
        }

        this.preNotify();
        this.list.add(to, this.list.remove(from));
        this.sync();
        this.postNotify();
    }

    /**
     * Puts the modifiers in another order, as one change. The order is a permutation of the modifiers of the stack (the same ones);
     * anything else is refused. The lock rules are not applied here: the caller decides (a folder moves whole).
     *
     * @return whether the order changed
     */
    public boolean reorder(List<Modifier> order)
    {
        if (order == null || order.size() != this.list.size())
        {
            return false;
        }

        boolean same = true;

        for (int i = 0; i < order.size(); i++)
        {
            boolean present = false;

            for (Modifier modifier : this.list)
            {
                present |= modifier == order.get(i);
            }

            if (!present)
            {
                return false;
            }

            same &= order.get(i) == this.list.get(i);
        }

        if (same)
        {
            return false;
        }

        List<Modifier> next = new ArrayList<>(order);

        this.preNotify();
        this.list.clear();
        this.list.addAll(next);
        this.sync();
        this.postNotify();

        return true;
    }

    @Override
    protected Modifier create(String id)
    {
        throw new UnsupportedOperationException("Modifier stack elements are created from their type key");
    }

    @Override
    public void copy(BaseValueGroup group)
    {
        this.fromData(group.toData());
    }

    @Override
    public BaseType toData()
    {
        ListType list = new ListType();

        for (Modifier modifier : this.list)
        {
            list.add(ModifierRegistry.INSTANCE.toData(modifier));
        }

        return list;
    }

    @Override
    public void fromData(BaseType data)
    {
        this.list.clear();

        if (!data.isList())
        {
            return;
        }

        for (BaseType element : data.asList())
        {
            if (element.isMap())
            {
                Modifier modifier = this.readModifier(element.asMap());

                /* Saved data cannot put a type in a stack it does not belong in either */
                if (this.accepts(modifier))
                {
                    this.list.add(modifier);
                }
            }
        }

        this.sync();
    }

    private Modifier readModifier(MapType data)
    {
        try
        {
            return ModifierRegistry.INSTANCE.fromData(data);
        }
        catch (Exception e)
        {
            Modifier fallback = new UnknownModifier(Link.create(data.getString(ModifierRegistry.INSTANCE.getTypeKey())));

            fallback.fromData(data);

            return fallback;
        }
    }
}
