package mchorse.bbs_mod.models.cache;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Pure domain utility for deterministic model cache fingerprints and safe cache file names.
 * Zero Minecraft or OpenGL imports.
 */
public final class ModelCacheFingerprint
{
    public static final class Entry
    {
        public final String key;
        public final long size;
        public final long lastModified;

        public Entry(String key, long size, long lastModified)
        {
            this.key = key == null ? "" : key;
            this.size = size;
            this.lastModified = lastModified;
        }
    }

    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private ModelCacheFingerprint()
    {}

    /**
     * Computes a deterministic SHA-256 hex fingerprint from a format tag and a list of
     * file/resource entries (sorted by key so traversal order never causes spurious misses).
     */
    public static String compute(String tag, List<Entry> entries)
    {
        List<Entry> sorted = new ArrayList<>(entries == null ? List.of() : entries);

        sorted.sort(Comparator.comparing((e) -> e.key));

        StringBuilder sb = new StringBuilder();

        sb.append(tag == null ? "" : tag).append('\n');

        for (Entry entry : sorted)
        {
            sb.append(entry.key)
                .append('|')
                .append(entry.size)
                .append('|')
                .append(entry.lastModified)
                .append('\n');
        }

        return sha256Hex(sb.toString());
    }

    /**
     * Produces a filesystem-safe deterministic cache filename for the given namespace and model ID.
     */
    public static String cacheFileName(String namespace, String id)
    {
        String ns = namespace == null ? "model" : namespace;
        String hash = sha256Hex(ns + "::" + (id == null ? "" : id));

        return ns + "_" + hash.substring(0, 24) + ".bin";
    }

    public static String sha256Hex(String input)
    {
        try
        {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest((input == null ? "" : input).getBytes(StandardCharsets.UTF_8));
            char[] out = new char[bytes.length * 2];

            for (int i = 0; i < bytes.length; i++)
            {
                int v = bytes[i] & 0xFF;

                out[i * 2] = HEX[v >>> 4];
                out[i * 2 + 1] = HEX[v & 0x0F];
            }

            return new String(out);
        }
        catch (NoSuchAlgorithmException e)
        {
            return Integer.toHexString((input == null ? "" : input).hashCode());
        }
    }
}
