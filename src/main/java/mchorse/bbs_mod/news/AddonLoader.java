package mchorse.bbs_mod.news;

import java.util.Locale;

/**
 * Supported Minecraft mod loader / instance types for addon compatibility checks.
 */
public enum AddonLoader
{
    FABRIC("fabric", "Fabric", 0xFFDBD0B4),
    FORGE("forge", "Forge", 0xFFDF8542),
    NEOFORGE("neoforge", "NeoForge", 0xFFF27C38),
    QUILT("quilt", "Quilt", 0xFFA855F7);

    private final String id;
    private final String displayName;
    private final int color;

    AddonLoader(String id, String displayName, int color)
    {
        this.id = id;
        this.displayName = displayName;
        this.color = color;
    }

    public String id()
    {
        return this.id;
    }

    public String displayName()
    {
        return this.displayName;
    }

    public int color()
    {
        return this.color;
    }

    public static AddonLoader fromId(String raw)
    {
        if (raw == null || raw.isBlank())
        {
            return null;
        }

        String normalized = raw.trim().toLowerCase(Locale.ROOT);

        for (AddonLoader loader : values())
        {
            if (loader.id.equals(normalized))
            {
                return loader;
            }
        }

        return null;
    }
}
