package mchorse.bbs_mod.api.events;

import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;

/** Common-side startup event; the registry is frozen right after it is posted. */
public record RegisterModifierTypesEvent(ModifierRegistry registry)
{
    public void register(IModifierType type)
    {
        this.registry.register(type);
    }
}
