package mchorse.bbs_mod.text;

import mchorse.bbs_mod.BBSModClient;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Prepares UI strings for the languages that are written in Arabic script (Persian, Arabic, Urdu): the letters are given their connected forms
 * and the text is put in visual order, for the case that the font renderer of the game has to draw it ({@link RtlAwtTextRenderer} does it
 * properly when its font is there).
 */
public final class RtlTextEngine
{
    private static final int CACHE_LIMIT = 512;

    private static final Map<String, String> CACHE = new LinkedHashMap<>(CACHE_LIMIT, 0.75F, true)
    {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, String> eldest)
        {
            return this.size() > CACHE_LIMIT;
        }
    };

    private RtlTextEngine()
    {}

    public static boolean isActive()
    {
        return isRtlLanguage(BBSModClient.getLanguageKey());
    }

    public static boolean isRtlLanguage(String language)
    {
        if (language == null || language.isEmpty())
        {
            return false;
        }

        String lang = language.toLowerCase();

        return lang.equals("fa_ir") || lang.equals("ar_ar") || lang.equals("ur_pk");
    }

    public static void clearCache()
    {
        synchronized (CACHE)
        {
            CACHE.clear();
        }
    }

    /** Shapes the letters and reorders the text for drawing from left to right. */
    public static String prepare(String text)
    {
        if (text == null || text.isEmpty() || !isActive() || !ArabicShaper.containsArabicScript(text))
        {
            return text;
        }

        synchronized (CACHE)
        {
            String cached = CACHE.get(text);

            if (cached == null)
            {
                cached = RtlVisualOrder.of(ArabicShaper.shape(text));
                CACHE.put(text, cached);
            }

            return cached;
        }
    }
}
