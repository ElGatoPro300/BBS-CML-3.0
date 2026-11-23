package mchorse.bbs_mod.collab.locks;

/**
 * Access mode for a locked asset.
 */
public enum AssetLockMode
{
    ALL,
    WHITELIST,
    BLACKLIST;

    public static AssetLockMode byOrdinal(int ordinal)
    {
        AssetLockMode[] values = values();

        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : null;
    }
}
