package mchorse.bbs_mod.utils.ffmpeg;

import mchorse.bbs_mod.utils.OS;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure-Java parser for the remote FFmpeg download manifest hosted in CML-NEWS.
 */
public record FFmpegManifest(int format, String version, Map<String, PlatformEntry> platforms)
{
    public static final int SUPPORTED_FORMAT = 1;

    private static final Set<String> ALLOWED_HOSTS = Set.of(
        "raw.githubusercontent.com",
        "github.com"
    );

    public static FFmpegManifest parse(String json)
    {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        int format = root.has("format") ? root.get("format").getAsInt() : 0;

        if (format != SUPPORTED_FORMAT)
        {
            throw new IllegalArgumentException("Unsupported FFmpeg manifest format: " + format);
        }

        String version = text(root, "version");

        if (version.isBlank())
        {
            throw new IllegalArgumentException("FFmpeg manifest version is missing");
        }

        Map<String, PlatformEntry> platforms = parsePlatforms(root);

        if (platforms.isEmpty())
        {
            throw new IllegalArgumentException("FFmpeg manifest has no valid platforms");
        }

        return new FFmpegManifest(format, version, Collections.unmodifiableMap(platforms));
    }

    public static String currentPlatformKey()
    {
        return currentOsKey() + "-" + currentArchKey();
    }

    public static String currentOsKey()
    {
        if (OS.CURRENT == OS.WINDOWS)
        {
            return "windows";
        }

        if (OS.CURRENT == OS.MACOS)
        {
            return "macos";
        }

        return "linux";
    }

    public static String currentArchKey()
    {
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);

        if (arch.contains("aarch64") || arch.contains("arm64"))
        {
            return "arm64";
        }

        if (arch.contains("64"))
        {
            return "x64";
        }

        return arch.isBlank() ? "unknown" : arch;
    }

    private static Map<String, PlatformEntry> parsePlatforms(JsonObject root)
    {
        Map<String, PlatformEntry> entries = new LinkedHashMap<>();

        if (!root.has("platforms") || !root.get("platforms").isJsonObject())
        {
            return entries;
        }

        JsonObject platformsObject = root.getAsJsonObject("platforms");

        for (Map.Entry<String, JsonElement> entry : platformsObject.entrySet())
        {
            if (!entry.getValue().isJsonObject())
            {
                continue;
            }

            try
            {
                PlatformEntry parsed = parsePlatformEntry(entry.getValue().getAsJsonObject());
                entries.put(entry.getKey().toLowerCase(Locale.ROOT), parsed);
            }
            catch (RuntimeException exception)
            {
                /* Skip malformed platform entries so other supported platforms keep working. */
            }
        }

        return entries;
    }

    private static PlatformEntry parsePlatformEntry(JsonObject object)
    {
        String url = text(object, "url");
        String sha256 = text(object, "sha256").toLowerCase(Locale.ROOT);
        String entry = text(object, "entry");
        long size = object.has("size") ? object.get("size").getAsLong() : -1L;

        if (!isAllowedUrl(url))
        {
            throw new IllegalArgumentException("Disallowed FFmpeg download URL");
        }

        if (!isValidSha256(sha256))
        {
            throw new IllegalArgumentException("Invalid FFmpeg SHA-256 digest");
        }

        if (!isSafeEntryName(entry))
        {
            throw new IllegalArgumentException("Unsafe FFmpeg entry filename");
        }

        return new PlatformEntry(url, sha256, entry, size);
    }

    private static boolean isAllowedUrl(String url)
    {
        if (url.isBlank())
        {
            return false;
        }

        URI uri = URI.create(url);
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);

        return "https".equalsIgnoreCase(uri.getScheme()) && ALLOWED_HOSTS.contains(host);
    }

    private static boolean isValidSha256(String sha256)
    {
        if (sha256.length() != 64)
        {
            return false;
        }

        for (int i = 0; i < sha256.length(); i++)
        {
            char c = sha256.charAt(i);
            boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f');

            if (!hex)
            {
                return false;
            }
        }

        return true;
    }

    private static boolean isSafeEntryName(String entry)
    {
        return !entry.isBlank() && !entry.contains("/") && !entry.contains("\\") && !entry.contains("..");
    }

    private static String text(JsonObject object, String key)
    {
        return object.has(key) && object.get(key).isJsonPrimitive() ? object.get(key).getAsString().trim() : "";
    }

    public PlatformEntry resolveCurrentPlatform()
    {
        PlatformEntry exact = this.platforms.get(currentPlatformKey());

        if (exact != null)
        {
            return exact;
        }

        return this.platforms.get(currentOsKey());
    }

    public record PlatformEntry(String url, String sha256, String entry, long size)
    {}
}
