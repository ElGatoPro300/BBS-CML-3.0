package mchorse.bbs_mod.modifiers.model;

public enum ModifierFilterMode
{
    WHITELIST("whitelist"),
    BLACKLIST("blacklist");

    public final String id;

    public static ModifierFilterMode fromId(String id)
    {
        for (ModifierFilterMode mode : values())
        {
            if (mode.id.equals(id))
            {
                return mode;
            }
        }

        return WHITELIST;
    }

    ModifierFilterMode(String id)
    {
        this.id = id;
    }
}
