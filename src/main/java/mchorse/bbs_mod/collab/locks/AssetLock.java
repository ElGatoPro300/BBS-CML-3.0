package mchorse.bbs_mod.collab.locks;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Per-asset lock rule specifying mode and player whitelist/blacklist exceptions.
 */
public class AssetLock
{
    public final AssetLockType type;
    public final String assetId;

    public UUID owner;
    public String ownerName = "";
    public AssetLockMode mode = AssetLockMode.ALL;

    public final Map<UUID, String> whitelist = new LinkedHashMap<>();
    public final Map<UUID, String> blacklist = new LinkedHashMap<>();

    public static String cleanName(String name)
    {
        if (name == null)
        {
            return "";
        }

        String cleaned = name.replaceAll("[\\r\\n\\t]", " ").trim();

        return cleaned.length() > 64 ? cleaned.substring(0, 64) : cleaned;
    }

    public AssetLock(AssetLockType type, String assetId)
    {
        this.type = type;
        this.assetId = assetId;
    }

    public boolean allows(UUID playerId)
    {
        if (playerId == null)
        {
            return false;
        }

        if (this.mode == AssetLockMode.ALL)
        {
            return false;
        }

        if (this.mode == AssetLockMode.WHITELIST)
        {
            return this.whitelist.containsKey(playerId);
        }

        return !this.blacklist.containsKey(playerId);
    }

    public Map<UUID, String> listFor(AssetLockMode targetMode)
    {
        return targetMode == AssetLockMode.WHITELIST ? this.whitelist : this.blacklist;
    }

    public AssetLock copy(String targetAssetId)
    {
        AssetLock copy = new AssetLock(this.type, targetAssetId);

        copy.owner = this.owner;
        copy.ownerName = this.ownerName;
        copy.mode = this.mode;
        copy.whitelist.putAll(this.whitelist);
        copy.blacklist.putAll(this.blacklist);

        return copy;
    }
}
