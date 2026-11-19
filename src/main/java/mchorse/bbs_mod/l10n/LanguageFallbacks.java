package mchorse.bbs_mod.l10n;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Resolves regional sub-language codes (such as {@code es_mx}, {@code es_ar}, {@code fr_ca},
 * {@code de_at}, {@code zh_hk}) to their nearest supported base language code so both BBS UI
 * strings and Minecraft resources inherit full translations without duplicating JSON files.
 */
public final class LanguageFallbacks
{
    public static final String DEFAULT_LANGUAGE = "en_us";

    private static final Map<String, String> EXACT_FALLBACKS = createExactFallbacks();
    private static final Map<String, String> PREFIX_FALLBACKS = createPrefixFallbacks();

    private LanguageFallbacks()
    {}

    private static Map<String, String> createExactFallbacks()
    {
        Map<String, String> map = new HashMap<>();

        /* Spanish regional variants */
        map.put("es_mx", "es_es");
        map.put("es_ar", "es_es");
        map.put("es_cl", "es_es");
        map.put("es_ec", "es_es");
        map.put("es_uy", "es_es");
        map.put("es_ve", "es_es");

        /* French and German regional variants */
        map.put("fr_ca", "fr_fr");
        map.put("de_at", "de_de");
        map.put("de_ch", "de_de");

        /* Chinese Traditional and Portuguese variants */
        map.put("zh_hk", "zh_tw");
        map.put("pt_ao", "pt_pt");

        /* English regional variants (covered by en_us base) */
        map.put("en_gb", DEFAULT_LANGUAGE);
        map.put("en_ca", DEFAULT_LANGUAGE);
        map.put("en_au", DEFAULT_LANGUAGE);
        map.put("en_nz", DEFAULT_LANGUAGE);
        map.put("en_pt", DEFAULT_LANGUAGE);
        map.put("en_ud", DEFAULT_LANGUAGE);

        return Collections.unmodifiableMap(map);
    }

    private static Map<String, String> createPrefixFallbacks()
    {
        Map<String, String> map = new HashMap<>();

        map.put("ar", "ar_ar");
        map.put("az", "az_az");
        map.put("de", "de_de");
        map.put("en", DEFAULT_LANGUAGE);
        map.put("es", "es_es");
        map.put("fa", "fa_ir");
        map.put("fr", "fr_fr");
        map.put("he", "he_il");
        map.put("hu", "hu_hu");
        map.put("id", "id_id");
        map.put("ko", "ko_kr");
        map.put("pl", "pl_pl");
        map.put("ru", "ru_ru");
        map.put("th", "th_th");
        map.put("tr", "tr_tr");
        map.put("uk", "uk_ua");
        map.put("ur", "ur_pk");
        map.put("vi", "vi_vn");

        return Collections.unmodifiableMap(map);
    }

    /**
     * Find the supported fallback parent language for {@code code}, or {@code null} if none.
     */
    public static String getFallback(String code)
    {
        if (code == null || code.isEmpty())
        {
            return null;
        }

        String normalized = code.toLowerCase(Locale.ROOT);
        String exact = EXACT_FALLBACKS.get(normalized);

        if (exact != null)
        {
            return exact;
        }

        int underscore = normalized.indexOf('_');

        if (underscore > 0)
        {
            return PREFIX_FALLBACKS.get(normalized.substring(0, underscore));
        }

        return null;
    }

    /**
     * Return the ordered loading chain for {@code code} after {@link #DEFAULT_LANGUAGE}
     * has already been loaded: {@code [parent, code]} if a non-default parent exists,
     * {@code [code]} otherwise, or an empty list for empty/{@code en_us}.
     */
    public static List<String> resolveChain(String code)
    {
        if (code == null || code.isEmpty())
        {
            return Collections.emptyList();
        }

        String normalized = code.toLowerCase(Locale.ROOT);

        if (DEFAULT_LANGUAGE.equals(normalized))
        {
            return Collections.emptyList();
        }

        String fallback = getFallback(normalized);

        if (fallback != null && !fallback.equals(normalized) && !DEFAULT_LANGUAGE.equals(fallback))
        {
            return Arrays.asList(fallback, normalized);
        }

        return Collections.singletonList(normalized);
    }
}
