package mchorse.bbs_mod.modifiers.model;

/**
 * Part of a form a modifier instance targets. Replay-root world pose is
 * never a modifier target.
 */
public enum ModifierScope
{
    FORM("form"),
    LIMB("limb"),
    BODY_PART("body_part");

    public final String id;

    public static ModifierScope fromId(String id)
    {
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
