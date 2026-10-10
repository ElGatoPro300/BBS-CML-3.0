package mchorse.bbs_mod.modifiers.model;

/**
 * Part of a form a modifier instance targets. Replay-root world pose is
 * never a modifier target. Nested body parts are selected under {@link #LIMB}
 * (phase 4g), not via a separate scope.
 */
public enum ModifierScope
{
    FORM("form"),
    LIMB("limb");

    public final String id;

    /**
     * Resolves a persisted scope id. Legacy {@code body_part} maps to {@link #LIMB}.
     */
    public static ModifierScope fromId(String id)
    {
        if ("body_part".equals(id))
        {
            return LIMB;
        }

        for (ModifierScope scope : values())
        {
            if (scope.id.equals(id))
            {
                return scope;
            }
        }

        return FORM;
    }

    ModifierScope(String id)
    {
        this.id = id;
    }
}
