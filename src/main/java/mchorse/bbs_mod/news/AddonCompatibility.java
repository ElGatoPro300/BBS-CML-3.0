package mchorse.bbs_mod.news;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure-Java compatibility evaluator comparing a remote addon's declared Minecraft versions
 * and mod loaders against the running game instance.
 */
public final class AddonCompatibility
{
    public enum Status
    {
        COMPATIBLE,
        INCOMPATIBLE_LOADER,
        INCOMPATIBLE_VERSION,
        INCOMPATIBLE,
        UNKNOWN
    }

    public record Result(Status status, List<AddonLoader> supportedLoaders, List<String> supportedVersions)
    {
        public boolean isCompatible()
        {
            return this.status == Status.COMPATIBLE;
        }

        public boolean isIncompatible()
        {
            return this.status == Status.INCOMPATIBLE
                || this.status == Status.INCOMPATIBLE_LOADER
                || this.status == Status.INCOMPATIBLE_VERSION;
        }
    }

    private AddonCompatibility()
    {}

    public static Result evaluate(RemoteAddonEntry entry, String currentMcVersion, AddonLoader currentLoader)
    {
        if (entry == null || entry.compatibility().isEmpty())
        {
            return new Result(Status.UNKNOWN, List.of(), List.of());
        }

        Set<AddonLoader> loaders = new LinkedHashSet<>();
        Set<String> versions = new LinkedHashSet<>();
        boolean matchedBoth = false;
        boolean matchedVersion = false;
        boolean matchedLoader = false;

        for (AddonCompatibilityRule rule : entry.compatibility())
        {
            loaders.addAll(rule.loaders());
            versions.addAll(rule.minecraftVersions());

            boolean v = rule.matchesMinecraft(currentMcVersion);
            boolean l = rule.matchesLoader(currentLoader);

            if (v && l)
            {
                matchedBoth = true;
            }

            if (v)
            {
                matchedVersion = true;
            }

            if (l)
            {
                matchedLoader = true;
            }
        }

        List<AddonLoader> loaderList = new ArrayList<>(loaders);
        List<String> versionList = new ArrayList<>(versions);

        if (matchedBoth)
        {
            return new Result(Status.COMPATIBLE, loaderList, versionList);
        }

        if (matchedVersion && !matchedLoader)
        {
            return new Result(Status.INCOMPATIBLE_LOADER, loaderList, versionList);
        }

        if (!matchedVersion && matchedLoader)
        {
            return new Result(Status.INCOMPATIBLE_VERSION, loaderList, versionList);
        }

        return new Result(Status.INCOMPATIBLE, loaderList, versionList);
    }

    public static String formatVersions(List<String> versions, String currentMcVersion)
    {
        if (versions == null || versions.isEmpty())
        {
            return "";
        }

        if (versions.size() <= 4)
        {
            return String.join(", ", versions);
        }

        List<String> picked = new ArrayList<>();

        picked.add(versions.get(0));

        if (currentMcVersion != null && versions.contains(currentMcVersion) && !picked.contains(currentMcVersion))
        {
            picked.add(currentMcVersion);
        }

        String latest = versions.get(versions.size() - 1);

        if (!picked.contains(latest))
        {
            picked.add(latest);
        }

        int extra = versions.size() - picked.size();

        return extra > 0 ? String.join(", ", picked) + " +" + extra : String.join(", ", picked);
    }

    public static String formatLoaders(List<AddonLoader> loaders)
    {
        if (loaders == null || loaders.isEmpty())
        {
            return "";
        }

        List<String> names = new ArrayList<>(loaders.size());

        for (AddonLoader loader : loaders)
        {
            names.add(loader.displayName());
        }

        return String.join(" / ", names);
    }
}
