package mchorse.bbs_mod.news;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;

/** Pure-Java About manifest parser; sections come strictly from CML-NEWS and its local cache. */
public record AboutManifest(List<AboutQuickLink> links, List<AboutSection> sections, boolean remote)
{
    private static final int MAX_LINKS = 16;
    private static final int MAX_SECTIONS = 32;
    private static final int MAX_ENTRIES = 200;

    private static final int COLOR_DEVELOPERS = 0xFF9932CC;
    private static final int COLOR_CONTRIBUTORS = 0xFF00C49A;
    private static final int COLOR_FOUNDERS = 0xFFFF8C00;
    private static final int COLOR_THANKS = 0xFF1E90FF;

    public static AboutManifest parse(String json)
    {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        List<AboutQuickLink> links = parseLinks(root);
        List<AboutSection> sections = parseSections(root);

        if (sections.isEmpty())
        {
            throw new IllegalArgumentException("About manifest contains no valid sections");
        }

        if (links.isEmpty())
        {
            links = defaultLinks();
        }

        return new AboutManifest(links, sections, true);
    }

    public static AboutManifest empty()
    {
        return new AboutManifest(defaultLinks(), List.of(), false);
    }

    private static List<AboutQuickLink> defaultLinks()
    {
        return List.of(
            new AboutQuickLink("community", "Community", "https://discord.gg/MAHVQBSce6"),
            new AboutQuickLink("tutorials", "Tutorials", "https://www.youtube.com/@BBSCML"),
            new AboutQuickLink("wiki", "Wiki", "https://github.com/ElGatoPro300/BBS-CML-3.0/wiki"),
            new AboutQuickLink("donate", "Donate", "https://www.patreon.com/ElGatoPro300")
        );
    }

    private static List<AboutQuickLink> parseLinks(JsonObject root)
    {
        List<AboutQuickLink> links = new ArrayList<>();

        if (!root.has("links") || !root.get("links").isJsonArray())
        {
            return links;
        }

        JsonArray array = root.getAsJsonArray("links");

        for (JsonElement element : array)
        {
            if (links.size() >= MAX_LINKS)
            {
                break;
            }

            try
            {
                JsonObject object = element.getAsJsonObject();
                String id = text(object, "id");
                String label = text(object, "label");
                String url = text(object, "url");

                if (!url.isBlank() && (!id.isBlank() || !label.isBlank()))
                {
                    links.add(new AboutQuickLink(id, label, url));
                }
            }
            catch (RuntimeException exception)
            {
                /* Ignore malformed link entries so valid links remain visible. */
            }
        }

        return links;
    }

    private static List<AboutSection> parseSections(JsonObject root)
    {
        List<AboutSection> sections = new ArrayList<>();

        if (!root.has("sections") || !root.get("sections").isJsonArray())
        {
            return sections;
        }

        JsonArray array = root.getAsJsonArray("sections");

        for (JsonElement element : array)
        {
            if (sections.size() >= MAX_SECTIONS)
            {
                break;
            }

            try
            {
                JsonObject object = element.getAsJsonObject();
                String id = text(object, "id");
                String title = text(object, "title");
                int color = parseColor(object.get("color"), defaultColor(id));
                List<AboutEntry> entries = parseEntries(object);

                if ((!id.isBlank() || !title.isBlank()) && !entries.isEmpty())
                {
                    sections.add(new AboutSection(id, title, color, entries));
                }
            }
            catch (RuntimeException exception)
            {
                /* Keep remaining sections if one section fails validation. */
            }
        }

        return sections;
    }

    private static List<AboutEntry> parseEntries(JsonObject section)
    {
        List<AboutEntry> entries = new ArrayList<>();

        if (!section.has("entries") || !section.get("entries").isJsonArray())
        {
            return entries;
        }

        JsonArray array = section.getAsJsonArray("entries");

        for (JsonElement element : array)
        {
            if (entries.size() >= MAX_ENTRIES)
            {
                break;
            }

            try
            {
                JsonObject object = element.getAsJsonObject();
                String name = text(object, "name");

                if (!name.isBlank())
                {
                    entries.add(new AboutEntry(name, text(object, "link"), text(object, "banner"), text(object, "role")));
                }
            }
            catch (RuntimeException exception)
            {
                /* Skip malformed entry rather than dropping the whole section. */
            }
        }

        return entries;
    }

    private static int defaultColor(String id)
    {
        if ("developers".equalsIgnoreCase(id))
        {
            return COLOR_DEVELOPERS;
        }
        else if ("contributors".equalsIgnoreCase(id))
        {
            return COLOR_CONTRIBUTORS;
        }
        else if ("founders".equalsIgnoreCase(id))
        {
            return COLOR_FOUNDERS;
        }
        else if ("thanks".equalsIgnoreCase(id))
        {
            return COLOR_THANKS;
        }

        return 0xFF44AAFF;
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

        return value == null || value.isJsonNull() ? "" : value.getAsString();
    }

    public AboutManifest
    {
        links = links == null ? List.of() : List.copyOf(links);
        sections = sections == null ? List.of() : List.copyOf(sections);
    }
}
