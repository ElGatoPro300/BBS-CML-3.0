package mchorse.bbs_mod.news;

import java.util.Locale;

/**
 * Supported external distribution platforms for suggested BBS addons.
 */
public enum AddonPlatform
{
    MODRINTH("modrinth", "Modrinth", 0xFF1BD96A),
    CURSEFORGE("curseforge", "CurseForge", 0xFFF16436),
    GITHUB("github", "GitHub", 0xFFE2E8F0),
    DISCORD("discord", "Discord", 0xFF5865F2),
    WEBSITE("website", "Web", 0xFF38BDF8);

    private final String id;
    private final String displayName;
    private final int brandColor;

    AddonPlatform(String id, String displayName, int brandColor)
    {
        this.id = id;
        this.displayName = displayName;
        this.brandColor = brandColor;
    }

    public String id()
    {
        return this.id;
    }

    public String displayName()
    {
        return this.displayName;
    }

    public int brandColor()
    {
        return this.brandColor;
    }

    public static AddonPlatform resolve(String platformId, String url)
    {
        if (platformId != null && !platformId.isBlank())
        {
            String normalized = platformId.trim().toLowerCase(Locale.ROOT);

            for (AddonPlatform platform : values())
            {
                if (platform.id.equals(normalized))
                {
                    return platform;
                }
            }
        }

        if (url != null && !url.isBlank())
        {
            String lower = url.toLowerCase(Locale.ROOT);

            if (lower.contains("modrinth.com"))
            {
                return MODRINTH;
            }
            else if (lower.contains("curseforge.com"))
            {
                return CURSEFORGE;
            }
            else if (lower.contains("github.com"))
            {
                return GITHUB;
            }
            else if (lower.contains("discord.gg") || lower.contains("discord.com"))
            {
                return DISCORD;
            }
        }

        return WEBSITE;
    }
}
