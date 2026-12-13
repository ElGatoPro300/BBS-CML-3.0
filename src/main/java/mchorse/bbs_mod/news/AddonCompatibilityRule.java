package mchorse.bbs_mod.news;

import java.util.List;

/**
 * Single compatibility rule pairing supported Minecraft versions with supported mod loaders.
 */
public record AddonCompatibilityRule(List<String> minecraftVersions, List<AddonLoader> loaders)
{
    public AddonCompatibilityRule
    {
        minecraftVersions = minecraftVersions == null ? List.of() : List.copyOf(minecraftVersions);
        loaders = loaders == null ? List.of() : List.copyOf(loaders);
    }

    public boolean matchesMinecraft(String currentVersion)
    {
        if (this.minecraftVersions.isEmpty())
        {
            return true;
        }

        if (currentVersion == null || currentVersion.isBlank())
        {
            return false;
        }

        String target = currentVersion.trim();

        for (String version : this.minecraftVersions)
        {
            if (version.equalsIgnoreCase(target))
            {
                return true;
            }

            if (version.endsWith(".*"))
            {
                String prefix = version.substring(0, version.length() - 1);

                if (target.startsWith(prefix))
                {
                    return true;
                }
            }
        }

        return false;
    }

    public boolean matchesLoader(AddonLoader currentLoader)
    {
        if (this.loaders.isEmpty())
        {
            return true;
        }

        return currentLoader != null && this.loaders.contains(currentLoader);
    }

    public boolean matches(String currentVersion, AddonLoader currentLoader)
    {
        return this.matchesMinecraft(currentVersion) && this.matchesLoader(currentLoader);
    }
}
