package mchorse.bbs_mod.audio;

import mchorse.bbs_mod.utils.NaturalOrderComparator;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure domain helpers for categorizing, filtering, and formatting audio entries across
 * local asset files, built-in Minecraft / mod sounds, and user favorites.
 */
public final class SoundCatalog
{
    public static final String CATEGORY_ALL = "";
    public static final String CATEGORY_AMBIENT = "ambient";
    public static final String CATEGORY_BLOCK = "block";
    public static final String CATEGORY_ENTITY = "entity";
    public static final String CATEGORY_ITEM = "item";
    public static final String CATEGORY_MUSIC = "music";
    public static final String CATEGORY_RECORD = "record";
    public static final String CATEGORY_UI = "ui";
    public static final String CATEGORY_WEATHER = "weather";
    public static final String CATEGORY_OTHER = "other";

    public static final String MINECRAFT_NAMESPACE = "minecraft";
    public static final String ASSETS_AUDIO_PREFIX = "assets:audio/";

    public enum Tab
    {
        FOLDER,
        MINECRAFT,
        FAVORITES
    }

    public record Entry(
        String id,
        String displayName,
        String category,
        String namespace,
        String soundPath,
        boolean local,
        boolean missing
    )
    {
        public static Entry local(String assetLink, boolean missing)
        {
            return new Entry(
                assetLink,
                formatLocalDisplayName(assetLink),
                "",
                "assets",
                "",
                true,
                missing
            );
        }

        public static Entry resource(String namespace, String soundPath, String category)
        {
            String id = namespace + ":" + soundPath;
            String display = MINECRAFT_NAMESPACE.equals(namespace) ? soundPath : id;

            return new Entry(id, display, category, namespace, soundPath, false, false);
        }

        public Entry asMissing()
        {
            return new Entry(this.id, this.displayName, this.category, this.namespace, this.soundPath, this.local, true);
        }
    }

    public static String extractCategory(String namespace, String eventPath, String soundPath)
    {
        if (namespace != null && !namespace.isEmpty() && !MINECRAFT_NAMESPACE.equals(namespace))
        {
            return namespace;
        }

        String probe = eventPath != null && !eventPath.isEmpty() ? eventPath : (soundPath == null ? "" : soundPath);
        String lower = probe.toLowerCase(Locale.ROOT);

        if (lower.startsWith("music_disc.") || lower.startsWith("record.") || lower.startsWith("records/"))
        {
            return CATEGORY_RECORD;
        }
        else if (lower.startsWith("music.") || lower.startsWith("music/"))
        {
            return CATEGORY_MUSIC;
        }
        else if (lower.startsWith("ambient.") || lower.startsWith("ambient/"))
        {
            return CATEGORY_AMBIENT;
        }
        else if (lower.startsWith("block.") || lower.startsWith("block/") || lower.startsWith("dig/") || lower.startsWith("step/"))
        {
            return CATEGORY_BLOCK;
        }
        else if (lower.startsWith("entity.") || lower.startsWith("mob/"))
        {
            return CATEGORY_ENTITY;
        }
        else if (lower.startsWith("item.") || lower.startsWith("item/"))
        {
            return CATEGORY_ITEM;
        }
        else if (lower.startsWith("ui.") || lower.startsWith("ui/"))
        {
            return CATEGORY_UI;
        }
        else if (lower.startsWith("weather.") || lower.startsWith("weather/"))
        {
            return CATEGORY_WEATHER;
        }

        return CATEGORY_OTHER;
    }

    public static boolean isBuiltInCategory(String category)
    {
        return CATEGORY_AMBIENT.equals(category)
            || CATEGORY_BLOCK.equals(category)
            || CATEGORY_ENTITY.equals(category)
            || CATEGORY_ITEM.equals(category)
            || CATEGORY_MUSIC.equals(category)
            || CATEGORY_RECORD.equals(category)
            || CATEGORY_UI.equals(category)
            || CATEGORY_WEATHER.equals(category)
            || CATEGORY_OTHER.equals(category);
    }

    public static Map<String, Integer> countCategories(Collection<Entry> entries)
    {
        Map<String, Integer> unsorted = new LinkedHashMap<>();

        if (entries != null)
        {
            for (Entry entry : entries)
            {
                String cat = entry.category();

                if (cat != null && !cat.isEmpty())
                {
                    unsorted.put(cat, unsorted.getOrDefault(cat, 0) + 1);
                }
            }
        }

        List<String> keys = new ArrayList<>(unsorted.keySet());

        keys.sort((a, b) ->
        {
            boolean aBuiltIn = isBuiltInCategory(a);
            boolean bBuiltIn = isBuiltInCategory(b);

            if (aBuiltIn != bBuiltIn)
            {
                return aBuiltIn ? -1 : 1;
            }

            return NaturalOrderComparator.compare(true, a, b);
        });

        Map<String, Integer> sorted = new LinkedHashMap<>();

        for (String key : keys)
        {
            sorted.put(key, unsorted.get(key));
        }

        return sorted;
    }

    public static List<Entry> filterByCategory(Collection<Entry> entries, String category)
    {
        List<Entry> result = new ArrayList<>();

        if (entries == null)
        {
            return result;
        }

        boolean all = category == null || category.isEmpty();

        for (Entry entry : entries)
        {
            if (all || category.equals(entry.category()))
            {
                result.add(entry);
            }
        }

        return result;
    }

    public static String formatLocalDisplayName(String assetLink)
    {
        if (assetLink == null)
        {
            return "";
        }

        if (assetLink.startsWith(ASSETS_AUDIO_PREFIX))
        {
            return assetLink.substring(ASSETS_AUDIO_PREFIX.length());
        }

        return assetLink;
    }

    /**
     * Dedicated subfolder inside {@code assets/audio/} for an imported Minecraft or mod sound
     * (e.g. {@code minecraft/block}, {@code minecraft/entity}, or {@code <modid>}).
     */
    public static String suggestImportFolder(Entry entry)
    {
        if (entry == null)
        {
            return MINECRAFT_NAMESPACE;
        }

        String ns = sanitizePathSegment(entry.namespace());

        if (ns.isEmpty())
        {
            ns = MINECRAFT_NAMESPACE;
        }

        if (MINECRAFT_NAMESPACE.equals(ns))
        {
            String cat = sanitizePathSegment(entry.category());

            return cat.isEmpty() ? MINECRAFT_NAMESPACE + "/" + CATEGORY_OTHER : MINECRAFT_NAMESPACE + "/" + cat;
        }

        return ns;
    }

    /**
     * File base name (without extension) to store inside {@link #suggestImportFolder(Entry)},
     * stripping redundant leading category segments such as {@code block/} or {@code records/}.
     */
    public static String suggestImportFileName(Entry entry)
    {
        if (entry == null)
        {
            return "sound";
        }

        String raw = stripExtension(entry.soundPath() == null ? "" : entry.soundPath());

        if (MINECRAFT_NAMESPACE.equals(entry.namespace()))
        {
            raw = stripRedundantCategoryPrefix(raw, entry.category());
        }

        String cleaned = sanitizePathSegment(raw.replace('/', '_').replace('\\', '_').replace(':', '_'));

        return cleaned.isEmpty() ? "sound" : cleaned;
    }

    /**
     * Full relative base path (folder + base name, without extension) inside {@code assets/audio/},
     * e.g. {@code minecraft/block/stone_break1}.
     */
    public static String suggestImportRelativeBase(Entry entry)
    {
        return suggestImportFolder(entry) + "/" + suggestImportFileName(entry);
    }

    /**
     * Legacy flat base name used before dedicated import folders were introduced, kept so
     * previously imported sounds remain detected automatically.
     */
    public static String suggestLegacyImportBaseName(Entry entry)
    {
        if (entry == null)
        {
            return "sound";
        }

        String raw = MINECRAFT_NAMESPACE.equals(entry.namespace())
            ? entry.soundPath()
            : entry.namespace() + "_" + entry.soundPath();

        String cleaned = sanitizePathSegment(stripExtension(raw).replace('/', '_').replace('\\', '_').replace(':', '_'));

        return cleaned.isEmpty() ? "sound" : cleaned;
    }

    private static String stripRedundantCategoryPrefix(String path, String category)
    {
        if (path == null || path.isEmpty() || category == null || category.isEmpty())
        {
            return path == null ? "" : path;
        }

        String lower = path.toLowerCase(Locale.ROOT);
        String directPrefix = category + "/";

        if (lower.startsWith(directPrefix) && path.length() > directPrefix.length())
        {
            return path.substring(directPrefix.length());
        }

        if (CATEGORY_RECORD.equals(category) && lower.startsWith("records/") && path.length() > "records/".length())
        {
            return path.substring("records/".length());
        }

        return path;
    }

    private static String sanitizePathSegment(String value)
    {
        if (value == null || value.isEmpty())
        {
            return "";
        }

        return value.replaceAll("[^a-zA-Z0-9._\\-]", "_");
    }

    public static boolean isSupportedExtension(String path)
    {
        if (path == null)
        {
            return false;
        }

        String lower = path.toLowerCase(Locale.ROOT);

        return lower.endsWith(".ogg") || lower.endsWith(".wav");
    }

    public static String extractExtension(String path)
    {
        if (path == null)
        {
            return ".ogg";
        }

        String lower = path.toLowerCase(Locale.ROOT);

        if (lower.endsWith(".wav"))
        {
            return ".wav";
        }

        return ".ogg";
    }

    public static String stripExtension(String path)
    {
        if (path == null)
        {
            return "";
        }

        String lower = path.toLowerCase(Locale.ROOT);

        if (lower.endsWith(".ogg") || lower.endsWith(".wav"))
        {
            return path.substring(0, path.length() - 4);
        }

        return path;
    }

    public static String formatDuration(float seconds)
    {
        if (seconds < 0F || Float.isNaN(seconds) || Float.isInfinite(seconds))
        {
            return "0:00.0";
        }

        int mins = (int) (seconds / 60F);
        float rem = seconds - mins * 60F;

        return String.format(Locale.ROOT, "%d:%04.1f", mins, rem);
    }

    private SoundCatalog()
    {}
}
