package mchorse.bbs_mod.collab.locks;

/**
 * Asset categories that support per-asset ownership/list locks.
 */
public enum AssetLockType
{
    MODEL("model"),
    FILM("film"),
    MODEL_BLOCK("model_block");

    public final String id;

    public static AssetLockType byId(String id)
    {
        if (id == null)
        {
            return null;
        }

        for (AssetLockType type : values())
        {
            if (type.id.equals(id))
            {
                return type;
            }
        }

        return null;
    }

    AssetLockType(String id)
    {
        this.id = id;
    }
}
