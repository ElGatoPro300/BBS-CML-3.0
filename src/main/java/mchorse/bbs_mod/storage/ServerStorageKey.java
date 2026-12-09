package mchorse.bbs_mod.storage;

import java.util.Locale;
import java.util.Set;

/**
 * Pure domain helper that derives a safe, cross-platform directory key from a
 * multiplayer server address or name for isolated local film storage.
 */
public final class ServerStorageKey
{
    public static final String DEFAULT_KEY = "default";

    private static final int MAX_LENGTH = 64;
    private static final Set<String> WINDOWS_RESERVED = Set.of(
        "con", "prn", "aux", "nul",
        "com1", "com2", "com3", "com4", "com5", "com6", "com7", "com8", "com9",
        "lpt1", "lpt2", "lpt3", "lpt4", "lpt5", "lpt6", "lpt7", "lpt8", "lpt9"
    );

    public static String fromAddress(String address, String fallbackName)
    {
        String raw = isNonBlank(address) ? address : fallbackName;

        if (!isNonBlank(raw))
        {
            return DEFAULT_KEY;
        }

        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        StringBuilder clean = new StringBuilder(normalized.length());
        boolean lastUnderscore = false;

        for (int i = 0; i < normalized.length(); i++)
        {
            char c = normalized.charAt(i);
            boolean safe = (c >= 'a' && c <= 'z')
                || (c >= '0' && c <= '9')
                || c == '.' || c == '-' || c == '_';

            if (safe)
            {
                clean.append(c);
                lastUnderscore = (c == '_');
            }
            else if (!lastUnderscore)
            {
                clean.append('_');
                lastUnderscore = true;
            }
        }

        String result = trimEdgeNoise(clean.toString());

        if (result.isEmpty())
        {
            return DEFAULT_KEY;
        }

        if (result.length() > MAX_LENGTH)
        {
            String hash = Integer.toHexString(normalized.hashCode());

            result = trimEdgeNoise(result.substring(0, MAX_LENGTH - hash.length() - 1)) + "_" + hash;
        }

        if (WINDOWS_RESERVED.contains(result))
        {
            result = "srv_" + result;
        }

        return result;
    }

    private static boolean isNonBlank(String value)
    {
        return value != null && !value.trim().isEmpty();
    }

    private static String trimEdgeNoise(String value)
    {
        int start = 0;
        int end = value.length();

        while (start < end && isEdgeNoise(value.charAt(start)))
        {
            start += 1;
        }

        while (end > start && isEdgeNoise(value.charAt(end - 1)))
        {
            end -= 1;
        }

        return value.substring(start, end);
    }

    private static boolean isEdgeNoise(char c)
    {
        return c == '.' || c == '_' || c == '-' || c == ' ';
    }

    private ServerStorageKey()
    {}
}
