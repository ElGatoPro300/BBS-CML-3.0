package mchorse.bbs_mod.modifiers.model;

import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.ui.ValueStringKeys;

/**
 * One scope per modifier instance; limb / body part scopes filter target
 * names through a whitelist or blacklist.
 */
public class ModifierTargetFilter extends ValueGroup
{
    public final ValueString scope = new ValueString("scope", ModifierScope.FORM.id);
    public final ValueString mode = new ValueString("mode", ModifierFilterMode.WHITELIST.id);
    public final ValueStringKeys targets = new ValueStringKeys("targets");

    public ModifierTargetFilter(String id)
    {
        super(id);

        this.add(this.scope);
        this.add(this.mode);
        this.add(this.targets);
    }

    public ModifierScope getScope()
    {
        return ModifierScope.fromId(this.scope.get());
    }

    public ModifierFilterMode getMode()
    {
        return ModifierFilterMode.fromId(this.mode.get());
    }

    public boolean matches(ModifierScope scope, String target)
    {
        ModifierScope own = this.getScope();

        if (own != scope)
        {
            return false;
        }

        if (own == ModifierScope.FORM)
        {
            return true;
        }

        boolean listed = this.targets.get().contains(target);

        return this.getMode() == ModifierFilterMode.WHITELIST ? listed : !listed;
    }
}
