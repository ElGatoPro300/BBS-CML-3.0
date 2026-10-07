package mchorse.bbs_mod.modifiers.registry;

import mchorse.bbs_mod.modifiers.model.FormCapabilities;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.model.ModifierPipelineCategory;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.resources.Link;

/**
 * Common-side definition of a modifier type. Client descriptors (icon, panel)
 * are registered separately.
 */
public interface IModifierType
{
    public Link getId();

    public ModifierPipelineCategory getPipelineCategory();

    public ModifierUiCategory getUiCategory();

    /**
     * Must return a fresh instance whose {@link Modifier#getType()} equals
     * {@link #getId()}.
     */
    public Modifier create();

    /**
     * Picker gate against a form capability snapshot. Default: always compatible
     * (types refine this as the matrix lands).
     */
    public default ModifierCompatibility evaluateCompatibility(FormCapabilities form)
    {
        return ModifierCompatibility.OK;
    }
}
