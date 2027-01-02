package mchorse.bbs_mod.modifiers;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.modifiers.model.ModifierFamily;

/**
 * The switches of the two families of a stack ({@link ModifierFamily}). Each one hides and stops its own family only, so what is about the
 * modifiers asks {@link #isEnabled()}, what is about the constraints {@link #areConstraintsEnabled()}, and what both share (the timeline,
 * the variables, the walk of a stack) {@link #isAnyEnabled()}.
 */
public final class ModifiersFeatures
{
    public static boolean isEnabled()
    {
        return BBSSettings.modifiersEnabled != null && BBSSettings.modifiersEnabled.get();
    }

    /** On while there are no settings yet: the rotation limits of the models are constraints and were always applied. */
    public static boolean areConstraintsEnabled()
    {
        return BBSSettings.constraintsEnabled == null || BBSSettings.constraintsEnabled.get();
    }

    public static boolean isAnyEnabled()
    {
        return isEnabled() || areConstraintsEnabled();
    }

    public static boolean isEnabled(ModifierFamily family)
    {
        return family == ModifierFamily.CONSTRAINT ? areConstraintsEnabled() : isEnabled();
    }

    private ModifiersFeatures()
    {}
}
