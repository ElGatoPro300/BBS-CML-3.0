package mchorse.bbs_mod.modifiers.registry;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.UnknownModifier;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.factory.IFactory;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Startup-scoped modifier types: filled during RegisterModifierTypesEvent and
 * frozen right after, so reads afterwards need no locking. Unregistered type
 * keys deserialize into {@link UnknownModifier} to keep their data.
 */
public final class ModifierRegistry implements IFactory<Modifier, IModifierType>
{
    public static final ModifierRegistry INSTANCE = new ModifierRegistry();

    private final Map<Link, IModifierType> types = new LinkedHashMap<>();
    private boolean frozen;

    public synchronized void register(IModifierType type)
    {
        if (this.frozen)
        {
            throw new IllegalStateException("Modifier types must be registered during RegisterModifierTypesEvent");
        }

        if (this.types.containsKey(type.getId()))
        {
            throw new IllegalArgumentException("Duplicate modifier type: " + type.getId());
        }

        this.types.put(type.getId(), type);
    }

    public void freeze()
    {
        this.frozen = true;
    }

    public boolean isFrozen()
    {
        return this.frozen;
    }

    public IModifierType get(Link id)
    {
        return this.types.get(id);
    }

    public Collection<IModifierType> all()
    {
        return Collections.unmodifiableCollection(this.types.values());
    }

    @Override
    public Link getType(Modifier modifier)
    {
        return modifier.getType();
    }

    @Override
    public Modifier create(Link type)
    {
        IModifierType modifierType = this.types.get(type);

        return modifierType == null ? new UnknownModifier(type) : modifierType.create();
    }

    @Override
    public IModifierType getData(Modifier modifier)
    {
        return this.types.get(modifier.getType());
    }

    @Override
    public IModifierType getData(Link type)
    {
        return this.types.get(type);
    }

    @Override
    public Collection<Link> getKeys()
    {
        return Collections.unmodifiableSet(this.types.keySet());
    }
}
