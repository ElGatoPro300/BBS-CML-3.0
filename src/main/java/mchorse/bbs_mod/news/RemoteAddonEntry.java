package mchorse.bbs_mod.news;

import java.util.List;
import java.util.Locale;

/**
 * Pure-Java representation of a suggested addon listed in CML-NEWS.
 */
public record RemoteAddonEntry(
    String id,
    List<String> aliases,
    String name,
    List<String> authors,
    String summary,
    String category,
    String icon,
    String banner,
    int color,
    boolean featured,
    String bbsVersion,
    List<AddonCompatibilityRule> compatibility,
    List<AddonDownloadLink> downloads
)
{
    public RemoteAddonEntry
    {
        id = id == null ? "" : id.trim();
        aliases = aliases == null ? List.of() : List.copyOf(aliases);
        name = name == null ? "" : name.trim();
        authors = authors == null ? List.of() : List.copyOf(authors);
        summary = summary == null ? "" : summary.trim();
        category = category == null ? "" : category.trim();
        icon = icon == null ? "" : icon.trim();
        banner = banner == null ? "" : banner.trim();
        bbsVersion = bbsVersion == null ? "" : bbsVersion.trim();
        compatibility = compatibility == null ? List.of() : List.copyOf(compatibility);
        downloads = downloads == null ? List.of() : List.copyOf(downloads);
    }

    public String displayName()
    {
        return this.name.isEmpty() ? this.id : this.name;
    }

    public boolean matchesInstalled(String installedId, String installedName)
    {
        String normId = normalizeKey(installedId);
        String normName = normalizeKey(installedName);

        if (!normId.isEmpty())
        {
            if (normId.equals(normalizeKey(this.id)))
            {
                return true;
            }

            for (String alias : this.aliases)
            {
                if (normId.equals(normalizeKey(alias)))
                {
                    return true;
                }
            }
        }

        return !normName.isEmpty() && normName.equals(normalizeKey(this.name));
    }

    public RemoteAddonEntry localize(RemoteAddonEntry localized)
    {
        if (localized == null)
        {
            return this;
        }

        return new RemoteAddonEntry(
            this.id,
            this.aliases,
            localized.name.isEmpty() ? this.name : localized.name,
            this.authors,
            localized.summary.isEmpty() ? this.summary : localized.summary,
            localized.category.isEmpty() ? this.category : localized.category,
            localized.icon.isEmpty() ? this.icon : localized.icon,
            localized.banner.isEmpty() ? this.banner : localized.banner,
            this.color,
            this.featured,
            localized.bbsVersion.isEmpty() ? this.bbsVersion : localized.bbsVersion,
            localized.compatibility.isEmpty() ? this.compatibility : localized.compatibility,
            localized.downloads.isEmpty() ? this.downloads : localized.downloads
        );
    }

    public static String normalizeKey(String raw)
    {
        if (raw == null || raw.isBlank())
        {
            return "";
        }

        StringBuilder out = new StringBuilder(raw.length());
        String lower = raw.toLowerCase(Locale.ROOT);

        for (int i = 0; i < lower.length(); i++)
        {
            char c = lower.charAt(i);

            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9'))
            {
                out.append(c);
            }
        }

        return out.toString();
    }
}
