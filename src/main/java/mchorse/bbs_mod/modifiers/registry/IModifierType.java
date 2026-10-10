package mchorse.bbs_mod.modifiers.registry;

import mchorse.bbs_mod.modifiers.model.FormCapabilities;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.model.ModifierPipelineCategory;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.resources.Link;

import java.util.Collections;
import java.util.List;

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
     * Serialized parameter ids that appear as keyframe channels / expanded
     * timeline tracks (e.g. {@code amount}, {@code speed}). Must match child
     * value ids on the modifier instance. Default: none.
     */
    public default List<String> getAnimatableParams()
    {
        return Collections.emptyList();
    }

    /**
     * Picker gate against a form capability snapshot. Default: always compatible
     * (types refine this as the matrix lands).
     */
    public default ModifierCompatibility evaluateCompatibility(FormCapabilities form)
    {
        return ModifierCompatibility.OK;
    }
}
