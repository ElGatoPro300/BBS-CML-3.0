package mchorse.bbs_mod.news;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure-Java parser for the CML-NEWS addon directory manifest ({@code Addons_Panel/addons.json}).
 * Strictly suggests external download pages; never downloads or installs executable artifacts.
 */
public record AddonCatalogManifest(List<RemoteAddonEntry> addons, boolean remote)
{
    private static final int MAX_ADDONS = 100;
    private static final int MAX_DOWNLOADS = 8;
    private static final int DEFAULT_COLOR = 0xFF3A86FF;

    public AddonCatalogManifest
    {
        addons = addons == null ? List.of() : List.copyOf(addons);
    }

    public static AddonCatalogManifest parse(String json)
    {
        JsonElement rootElement = JsonParser.parseString(json);
        JsonArray array;

        if (rootElement.isJsonObject())
        {
            JsonObject root = rootElement.getAsJsonObject();

            if (!root.has("addons") || !root.get("addons").isJsonArray())
            {
                return new AddonCatalogManifest(List.of(), true);
            }

            array = root.getAsJsonArray("addons");
        }
        else if (rootElement.isJsonArray())
        {
            array = rootElement.getAsJsonArray();
        }
        else
        {
            return new AddonCatalogManifest(List.of(), true);
        }

        List<RemoteAddonEntry> entries = new ArrayList<>();

        for (JsonElement element : array)
        {
            if (entries.size() >= MAX_ADDONS)
            {
                break;
            }

            try
            {
                if (!element.isJsonObject())
                {
                    continue;
                }

                RemoteAddonEntry entry = parseEntry(element.getAsJsonObject());

                if (entry != null)
                {
                    entries.add(entry);
                }
            }
            catch (RuntimeException ignored)
            {
                /* Ignore malformed entries so the rest of the catalog still loads. */
            }
        }

        return new AddonCatalogManifest(entries, true);
    }

    public static AddonCatalogManifest merge(AddonCatalogManifest base, AddonCatalogManifest localized)
    {
        if (base == null)
        {
            return localized == null ? defaults() : localized;
        }

        if (localized == null || localized.addons.isEmpty())
        {
            return base;
        }

        Map<String, RemoteAddonEntry> byId = new LinkedHashMap<>();

        for (RemoteAddonEntry entry : localized.addons)
        {
            byId.put(RemoteAddonEntry.normalizeKey(entry.id()), entry);
        }

        List<RemoteAddonEntry> merged = new ArrayList<>(base.addons.size());

        for (RemoteAddonEntry entry : base.addons)
        {
            RemoteAddonEntry override = byId.get(RemoteAddonEntry.normalizeKey(entry.id()));

            merged.add(override != null ? entry.localize(override) : entry);
        }

        return new AddonCatalogManifest(merged, base.remote || localized.remote);
    }

    public static AddonCatalogManifest defaults()
    {
        return new AddonCatalogManifest(List.of(
            new RemoteAddonEntry(
                "bbs-aaaddon",
                List.of("bbs_aaaddon", "bbs_aaa", "aaaddon", "bbsaaaddon"),
                "BBS AAAddon",
                List.of("Diobede", "ElGatoPro300"),
                "AAA particle compatibility for use as forms in BBS CML EDITION.",
                "particles",
                "https://raw.githubusercontent.com/BBSCommunity/CML-NEWS/main/images/addons/bbs-aaaddon.png",
                "",
                0xFFFF8C00,
                true,
                "3.0",
                List.of(
                    new AddonCompatibilityRule(List.of("1.20.1"), List.of(AddonLoader.FABRIC, AddonLoader.FORGE)),
                    new AddonCompatibilityRule(List.of("1.21.1", "26.1.2"), List.of(AddonLoader.FABRIC, AddonLoader.NEOFORGE))
                ),
                List.of(
                    new AddonDownloadLink(AddonPlatform.MODRINTH, "", "https://modrinth.com/mod/bbs-aaaddon"),
                    new AddonDownloadLink(AddonPlatform.CURSEFORGE, "", "https://www.curseforge.com/minecraft/mc-mods/bbs-aaaddon"),
                    new AddonDownloadLink(AddonPlatform.DISCORD, "", "https://discord.gg/MAHVQBSce6")
                )
            ),
            new RemoteAddonEntry(
                "bbs-photon-addon",
                List.of("bbs_photon_addon", "bbs_photon", "bbsphoton", "photon_addon"),
                "BBS Photon Addon",
                List.of("ElGatoPro300"),
                "Integration between BBS CML EDITION and Photon Editor.",
                "particles",
                "https://raw.githubusercontent.com/BBSCommunity/CML-NEWS/main/images/addons/bbs-photon-addon.png",
                "",
                0xFF9932CC,
                true,
                "3.0",
                List.of(
                    new AddonCompatibilityRule(List.of("1.21.1", "26.1.2"), List.of(AddonLoader.NEOFORGE))
                ),
                List.of(
                    new AddonDownloadLink(AddonPlatform.MODRINTH, "", "https://modrinth.com/mod/bbs-photon-addon"),
                    new AddonDownloadLink(AddonPlatform.CURSEFORGE, "", "https://www.curseforge.com/minecraft/mc-mods/bbs-photon-addon"),
                    new AddonDownloadLink(AddonPlatform.GITHUB, "", "https://github.com/ElGatoPro300/bbs-photon-addon"),
                    new AddonDownloadLink(AddonPlatform.DISCORD, "", "https://discord.gg/MAHVQBSce6")
                )
            ),
            new RemoteAddonEntry(
                "irlcal",
                List.of("irl-cal", "irlcal_editor", "irlite", "irl-core"),
                "IRL CAL",
                List.of("ElGatoPro300", "Qualet"),
                "A lighting graphics engine created specifically for animation.",
                "lighting",
                "https://raw.githubusercontent.com/BBSCommunity/CML-NEWS/main/images/addons/irl-cal.png",
                "",
                0xFF00C49A,
                true,
                "3.0",
                List.of(
                    new AddonCompatibilityRule(List.of("1.21.1"), List.of(AddonLoader.FABRIC, AddonLoader.NEOFORGE)),
                    new AddonCompatibilityRule(List.of("1.20.1", "1.20.4", "1.21.4", "1.21.11", "26.1", "26.1.1", "26.1.2", "26.2", "26.3"), List.of(AddonLoader.FABRIC))
                ),
                List.of(
                    new AddonDownloadLink(AddonPlatform.MODRINTH, "", "https://modrinth.com/mod/irl-cal"),
                    new AddonDownloadLink(AddonPlatform.CURSEFORGE, "", "https://www.curseforge.com/minecraft/mc-mods/irl-cal-editor"),
                    new AddonDownloadLink(AddonPlatform.GITHUB, "", "https://github.com/ElGatoPro300/IRL-CAL-Editor"),
                    new AddonDownloadLink(AddonPlatform.DISCORD, "", "https://discord.gg/MAHVQBSce6")
                )
            )
        ), false);
    }

    private static RemoteAddonEntry parseEntry(JsonObject object)
    {
        String id = text(object, "id");
        String name = text(object, "name");

        if (id.isBlank() && name.isBlank())
        {
            return null;
        }

        if (id.isBlank())
        {
            id = RemoteAddonEntry.normalizeKey(name);
        }

        List<String> aliases = stringList(object, "aliases");
        List<String> authors = stringList(object, "authors");
        String summary = text(object, "summary");
        String category = text(object, "category");
        String icon = text(object, "icon");
        String banner = text(object, "banner");
        int color = parseColor(object.get("color"), DEFAULT_COLOR);
        boolean featured = object.has("featured") && object.get("featured").isJsonPrimitive() && object.get("featured").getAsBoolean();
        String bbsVersion = text(object, "bbs");
        List<AddonCompatibilityRule> compatibility = parseCompatibility(object);
        List<AddonDownloadLink> downloads = parseDownloads(object);

        return new RemoteAddonEntry(id, aliases, name, authors, summary, category, icon, banner, color, featured, bbsVersion, compatibility, downloads);
    }

    private static List<AddonCompatibilityRule> parseCompatibility(JsonObject object)
    {
        List<AddonCompatibilityRule> rules = new ArrayList<>();

        if (object.has("compatibility") && object.get("compatibility").isJsonArray())
        {
            for (JsonElement element : object.getAsJsonArray("compatibility"))
            {
                if (!element.isJsonObject())
                {
                    continue;
                }

                JsonObject ruleObj = element.getAsJsonObject();
                List<String> versions = stringList(ruleObj, "minecraft");
                List<AddonLoader> loaders = parseLoaders(ruleObj, "loaders");

                if (!versions.isEmpty() || !loaders.isEmpty())
                {
                    rules.add(new AddonCompatibilityRule(versions, loaders));
                }
            }
        }

        if (rules.isEmpty())
        {
            List<String> versions = stringList(object, "minecraft");
            List<AddonLoader> loaders = parseLoaders(object, "loaders");

            if (!versions.isEmpty() || !loaders.isEmpty())
            {
                rules.add(new AddonCompatibilityRule(versions, loaders));
            }
        }

        return rules;
    }

    private static List<AddonLoader> parseLoaders(JsonObject object, String key)
    {
        List<AddonLoader> loaders = new ArrayList<>();

        for (String raw : stringList(object, key))
        {
            AddonLoader loader = AddonLoader.fromId(raw);

            if (loader != null && !loaders.contains(loader))
            {
                loaders.add(loader);
            }
        }

        return loaders;
    }

    private static List<AddonDownloadLink> parseDownloads(JsonObject object)
    {
        List<AddonDownloadLink> links = new ArrayList<>();

        if (!object.has("downloads") || !object.get("downloads").isJsonArray())
        {
            return links;
        }

        for (JsonElement element : object.getAsJsonArray("downloads"))
        {
            if (links.size() >= MAX_DOWNLOADS)
            {
                break;
            }

            if (!element.isJsonObject())
            {
                continue;
            }

            JsonObject linkObj = element.getAsJsonObject();
            String url = text(linkObj, "url");

            if (!isSafeWebUrl(url))
            {
                continue;
            }

            AddonPlatform platform = AddonPlatform.resolve(text(linkObj, "platform"), url);
            String label = text(linkObj, "label");

            links.add(new AddonDownloadLink(platform, label, url));
        }

        return links;
    }

    private static boolean isSafeWebUrl(String url)
    {
        if (url == null || url.isBlank())
        {
            return false;
        }

        String lower = url.trim().toLowerCase(Locale.ROOT);

        return lower.startsWith("https://") || lower.startsWith("http://");
    }

    private static List<String> stringList(JsonObject object, String key)
    {
        List<String> list = new ArrayList<>();

        if (!object.has(key))
        {
            return list;
        }

        JsonElement element = object.get(key);

        if (element.isJsonPrimitive())
        {
            String value = element.getAsString().trim();

            if (!value.isEmpty())
            {
                list.add(value);
            }
        }
        else if (element.isJsonArray())
        {
            for (JsonElement item : element.getAsJsonArray())
            {
                if (item.isJsonPrimitive())
                {
                    String value = item.getAsString().trim();

                    if (!value.isEmpty())
                    {
                        list.add(value);
                    }
                }
            }
        }

        return list;
    }

    private static int parseColor(JsonElement element, int fallback)
    {
        if (element == null || element.isJsonNull())
        {
            return fallback;
        }

        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber())
        {
            return element.getAsInt() | 0xFF000000;
        }

        String raw = element.getAsString().trim();

        if (raw.startsWith("#"))
        {
            raw = raw.substring(1);
        }
        else if (raw.startsWith("0x") || raw.startsWith("0X"))
        {
            raw = raw.substring(2);
        }

        try
        {
            int parsed = Integer.parseUnsignedInt(raw, 16);

            return raw.length() <= 6 ? parsed | 0xFF000000 : parsed;
        }
        catch (NumberFormatException exception)
        {
            return fallback;
        }
    }

    private static String text(JsonObject object, String key)
    {
        JsonElement value = object.get(key);

        return value == null || value.isJsonNull() ? "" : value.getAsString().trim();
    }
}
