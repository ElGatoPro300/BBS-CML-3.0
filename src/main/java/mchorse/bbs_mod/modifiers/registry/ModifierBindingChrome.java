package mchorse.bbs_mod.modifiers.registry;

import mchorse.bbs_mod.modifiers.model.Modifier;

/** Whether the bindings of a modifier are shown and used: in a channel-overlay scope, or always for a type that asks for it. */
public final class ModifierBindingChrome
{
    private ModifierBindingChrome()
    {}

    public static boolean shown(Modifier modifier)
    {
        if (modifier == null)
        {
            return false;
        }

        if (modifier.targetFilter.getScope().isChannelOverlay())
        {
            return true;
        }

        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

        return type != null && type.alwaysShowsBindings();
    }
}
