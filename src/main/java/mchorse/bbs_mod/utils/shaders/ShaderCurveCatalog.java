package mchorse.bbs_mod.utils.shaders;

import mchorse.bbs_mod.camera.clips.misc.CurveClip;
import mchorse.bbs_mod.camera.clips.misc.SkyCurves;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Engine-agnostic intelligent 2-level semantic classifier for {@link CurveClip} tracks
 * (built-in world curves, chroma sky, and any Iris/OptiFine shader pack option).
 *
 * Combines three signals:
 * 1. Exact built-in BBS world & chroma sky keys.
 * 2. Active shader pack menu hierarchy ({@link ShaderMenu#findOptionPath(String)}) and translated titles.
 * 3. Weighted token & phrase analysis across option IDs and translated names (works even offline or with flat menus).
 */
public final class ShaderCurveCatalog
{
    public static final String SUN_ROTATION = "sun_rotation";
    public static final String BRIGHTNESS = "brightness";
    public static final String WEATHER = "weather";

    public static final List<String> WORLD_CHANNEL_ORDER = List.of(
        SUN_ROTATION,
        CurveClip.SUN_PATH_ROTATION,
        BRIGHTNESS,
        WEATHER
    );

    public static final List<String> CHROMA_CHANNEL_ORDER = List.of(
        CurveClip.CHROMA_SKY_ENABLED,
        CurveClip.CHROMA_SKY_COLOR,
        CurveClip.CHROMA_SKY_TERRAIN,
        CurveClip.CHROMA_SKY_CLOUDS,
        CurveClip.CHROMA_SKY_BILLBOARD
    );

    public enum Category
    {
        WORLD("world", 0x5CC8FF),
        CHROMA_SKY("chroma_sky", 0xD874FF),
        CAMERA("camera", 0x38B6C8),
        LIGHTING("lighting", 0xF5B942),
        ATMOSPHERE("atmosphere", 0x5A9BF0),
        POSTPROCESS("postprocess", 0xE6649B),
        MATERIALS("materials", 0x4FC48A),
        OTHER("other", 0x9AA6C0);

        public final String id;
        public final int color;

        Category(String id, int color)
        {
            this.id = id;
            this.color = color;
        }
    }

    public enum Subcategory
    {
        /* Camera & Lens */
        DOF(Category.CAMERA, "dof", 0),
        EXPOSURE(Category.CAMERA, "exposure", 1),
        MOTION_BLUR(Category.CAMERA, "motion_blur", 2),
        LENS(Category.CAMERA, "lens", 3),

        /* Lighting & Shadows */
        SUN_MOON(Category.LIGHTING, "sun_moon", 0),
        SHADOWS(Category.LIGHTING, "shadows", 1),
        BLOCKLIGHT(Category.LIGHTING, "blocklight", 2),
        AMBIENT(Category.LIGHTING, "ambient", 3),

        /* Atmosphere & Weather */
        SKY(Category.ATMOSPHERE, "sky", 0),
        CLOUDS(Category.ATMOSPHERE, "clouds", 1),
        FOG(Category.ATMOSPHERE, "fog", 2),
        WEATHER_FX(Category.ATMOSPHERE, "weather", 3),

        /* Post-Processing & Color */
        BLOOM(Category.POSTPROCESS, "bloom", 0),
        COLOR(Category.POSTPROCESS, "color", 1),
        STYLIZED(Category.POSTPROCESS, "stylized", 2),

        /* Water & Materials */
        WATER(Category.MATERIALS, "water", 0),
        PBR(Category.MATERIALS, "pbr", 1),
        FOLIAGE(Category.MATERIALS, "foliage", 2);

        public final Category category;
        public final String id;
        public final int order;

        Subcategory(Category category, String id, int order)
        {
            this.category = category;
            this.id = id;
            this.order = order;
        }
    }

    public static final class Classification
    {
        public final Category category;
        public final Subcategory subcategory;

        public Classification(Category category, Subcategory subcategory)
        {
            this.category = category;
            this.subcategory = subcategory;
        }

        public String groupKey()
        {
            return this.category.id;
        }

        public String subgroupKey()
        {
            return this.subcategory != null ? this.subcategory.id : null;
        }
    }

    private static final class Rule
    {
        final Subcategory target;
        final String needle;
        final int weight;
        final boolean phrase;

        Rule(Subcategory target, String needle, int weight, boolean phrase)
        {
            this.target = target;
            this.needle = needle;
            this.weight = weight;
            this.phrase = phrase;
        }
    }

    private static final List<Rule> RULES = buildRules();

    private static final Map<String, Category> BROAD_CATEGORY_HINTS = buildBroadHints();

    private ShaderCurveCatalog()
    {}

    public static boolean isWorldChannel(String channelId)
    {
        return channelId != null && WORLD_CHANNEL_ORDER.contains(channelId);
    }

    public static boolean isChromaChannel(String channelId)
    {
        return channelId != null
            && (CurveClip.CHROMA_SKY.equals(channelId) || channelId.startsWith(CurveClip.CHROMA_SKY + "_"));
    }

    public static boolean isShaderChannel(String channelId)
    {
        return channelId != null && channelId.startsWith(CurveClip.SHADER_CURVES_PREFIX);
    }

    public static String stripShaderPrefix(String channelId)
    {
        if (isShaderChannel(channelId))
        {
            return channelId.substring(CurveClip.SHADER_CURVES_PREFIX.length());
        }

        return channelId == null ? "" : channelId;
    }

    /**
     * Classifies a {@link CurveClip} channel ID into a universal category and optional subcategory.
     */
    public static Classification classifyChannel(String channelId, ShaderMenu menu, Map<String, String> rawLang)
    {
        if (channelId == null || channelId.isEmpty())
        {
            return new Classification(Category.OTHER, null);
        }

        if (isWorldChannel(channelId))
        {
            return new Classification(Category.WORLD, null);
        }

        if (isChromaChannel(channelId))
        {
            return new Classification(Category.CHROMA_SKY, null);
        }

        if (SkyCurves.isSky(channelId))
        {
            Subcategory subcategory = getSkySubcategory(channelId);

            return new Classification(subcategory.category, subcategory);
        }

        String optionId = stripShaderPrefix(channelId);

        return classifyShaderOption(optionId, menu, rawLang);
    }

    private static Subcategory getSkySubcategory(String channelId)
    {
        if (SkyCurves.isSunOrMoon(channelId))
        {
            return Subcategory.SUN_MOON;
        }

        return channelId.startsWith("fog") ? Subcategory.FOG : channelId.startsWith("clouds") ? Subcategory.CLOUDS : Subcategory.SKY;
    }

    /**
     * Classifies a raw Iris shader option identifier (without the {@code curve.} prefix).
     */
    public static Classification classifyShaderOption(String optionId, ShaderMenu menu, Map<String, String> rawLang)
    {
        if (optionId == null || optionId.isEmpty())
        {
            return new Classification(Category.OTHER, null);
        }

        int[] subScores = new int[Subcategory.values().length];
        int[] catScores = new int[Category.values().length];

        /* Signal 1: option identifier (highest specificity) */
        scoreText(optionId, 3, subScores, catScores);

        /* Signal 2: translated shader option display label */
        if (rawLang != null)
        {
            String translated = ShaderMenu.translateOption(optionId, rawLang);

            if (!translated.isEmpty() && !translated.equals(optionId))
            {
                scoreText(translated, 2, subScores, catScores);
            }
        }

        /* Signal 3: active shader pack menu breadcrumb path (raw screen IDs + translated names) */
        if (menu != null)
        {
            List<String> path = menu.findOptionPath(optionId);

            for (int i = 0; i < path.size(); i++)
            {
                String screenId = path.get(i);
                /* Deeper submenus carry stronger specificity than top-level screens */
                int screenWeight = (i == path.size() - 1) ? 2 : 1;

                scoreText(screenId, screenWeight, subScores, catScores);

                if (rawLang != null)
                {
                    String screenLabel = ShaderMenu.translateScreen(screenId, rawLang);

                    if (!screenLabel.isEmpty() && !screenLabel.equals(screenId))
                    {
                        scoreText(screenLabel, screenWeight, subScores, catScores);
                    }
                }
            }
        }

        Subcategory bestSub = null;
        int bestSubScore = 0;

        for (Subcategory sub : Subcategory.values())
        {
            int score = subScores[sub.ordinal()];

            /* Fold broad category score as a small tiebreaker when the subcategory already has a direct match */
            if (score > 0)
            {
                int combined = score * 10 + Math.min(9, catScores[sub.category.ordinal()]);

                if (combined > bestSubScore)
                {
                    bestSubScore = combined;
                    bestSub = sub;
                }
            }
        }

        if (bestSub != null)
        {
            return new Classification(bestSub.category, bestSub);
        }

        /* Fallback to broad category match (e.g. a generic option inside a "Lighting" or "Materials" menu) */
        Category bestCat = Category.OTHER;
        int bestCatScore = 0;

        for (Category cat : Category.values())
        {
            if (cat == Category.WORLD || cat == Category.CHROMA_SKY || cat == Category.OTHER)
            {
                continue;
            }

            int score = catScores[cat.ordinal()];

            if (score > bestCatScore)
            {
                bestCatScore = score;
                bestCat = cat;
            }
        }

        if (bestCat != Category.OTHER)
        {
            return new Classification(bestCat, defaultSubcategory(bestCat));
        }

        return new Classification(Category.OTHER, null);
    }

    public static int getCategoryOrderIndex(Category category)
    {
        return category == null ? Category.OTHER.ordinal() : category.ordinal();
    }

    public static int getChannelOrderWithinGroup(String channelId)
    {
        if (isWorldChannel(channelId))
        {
            return WORLD_CHANNEL_ORDER.indexOf(channelId);
        }

        if (isChromaChannel(channelId))
        {
            return CHROMA_CHANNEL_ORDER.indexOf(channelId);
        }

        if (SkyCurves.isSky(channelId))
        {
            return SkyCurves.getIds().indexOf(channelId);
        }

        return Integer.MAX_VALUE;
    }

    /**
     * Converts a raw shader option ID into a clean human-readable fallback title when the shader pack
     * does not provide a localization entry (e.g. {@code DOF_FOCUS_DISTANCE -> Dof Focus Distance}).
     */
    public static String prettifyOptionId(String optionId)
    {
        if (optionId == null || optionId.isEmpty())
        {
            return "";
        }

        List<String> tokens = tokenizeRaw(optionId);

        if (tokens.isEmpty())
        {
            return optionId;
        }

        StringBuilder sb = new StringBuilder();

        for (String token : tokens)
        {
            if (token.isEmpty())
            {
                continue;
            }

            if (sb.length() > 0)
            {
                sb.append(' ');
            }

            if (token.length() <= 3 && token.equals(token.toUpperCase(Locale.ROOT)))
            {
                sb.append(token);
            }
            else
            {
                sb.append(Character.toUpperCase(token.charAt(0)));

                if (token.length() > 1)
                {
                    sb.append(token.substring(1).toLowerCase(Locale.ROOT));
                }
            }
        }

        return sb.toString();
    }

    private static Subcategory defaultSubcategory(Category category)
    {
        return switch (category)
        {
            case CAMERA -> Subcategory.LENS;
            case LIGHTING -> Subcategory.AMBIENT;
            case ATMOSPHERE -> Subcategory.SKY;
            case POSTPROCESS -> Subcategory.COLOR;
            case MATERIALS -> Subcategory.PBR;
            default -> null;
        };
    }

    private static void scoreText(String raw, int multiplier, int[] subScores, int[] catScores)
    {
        if (raw == null || raw.isEmpty())
        {
            return;
        }

        List<String> tokens = tokenizeLower(raw);

        if (tokens.isEmpty())
        {
            return;
        }

        Set<String> tokenSet = new LinkedHashSet<>(tokens);
        String joined = String.join(" ", tokens);

        for (String token : tokenSet)
        {
            Category broad = BROAD_CATEGORY_HINTS.get(token);

            if (broad != null)
            {
                catScores[broad.ordinal()] += 3 * multiplier;
            }
        }

        for (Rule rule : RULES)
        {
            boolean matched = rule.phrase
                ? containsPhrase(joined, rule.needle)
                : tokenSet.contains(rule.needle);

            if (matched)
            {
                int delta = rule.weight * multiplier;

                subScores[rule.target.ordinal()] += delta;
                catScores[rule.target.category.ordinal()] += delta;
            }
        }
    }

    private static boolean containsPhrase(String joined, String phrase)
    {
        int idx = joined.indexOf(phrase);

        while (idx >= 0)
        {
            boolean startOk = idx == 0 || joined.charAt(idx - 1) == ' ';
            int end = idx + phrase.length();
            boolean endOk = end == joined.length() || joined.charAt(end) == ' ';

            if (startOk && endOk)
            {
                return true;
            }

            idx = joined.indexOf(phrase, idx + 1);
        }

        return false;
    }

    private static List<String> tokenizeLower(String raw)
    {
        List<String> rawTokens = tokenizeRaw(raw);
        List<String> lower = new ArrayList<>(rawTokens.size());

        for (String t : rawTokens)
        {
            lower.add(t.toLowerCase(Locale.ROOT));
        }

        return lower;
    }

    private static List<String> tokenizeRaw(String raw)
    {
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();

        for (int i = 0; i < raw.length(); i++)
        {
            char c = raw.charAt(i);

            if (!Character.isLetterOrDigit(c))
            {
                if (current.length() > 0)
                {
                    tokens.add(current.toString());
                    current.setLength(0);
                }

                continue;
            }

            /* Split camelCase transitions like cloudHeight or DOFStrength */
            if (current.length() > 0)
            {
                char prev = current.charAt(current.length() - 1);
                boolean lowerToUpper = Character.isLowerCase(prev) && Character.isUpperCase(c);
                boolean acronymToWord = Character.isUpperCase(prev) && Character.isUpperCase(c)
                    && i + 1 < raw.length() && Character.isLowerCase(raw.charAt(i + 1));

                if (lowerToUpper || acronymToWord)
                {
                    tokens.add(current.toString());
                    current.setLength(0);
                }
            }

            current.append(c);
        }

        if (current.length() > 0)
        {
            tokens.add(current.toString());
        }

        return tokens;
    }

    private static Map<String, Category> buildBroadHints()
    {
        Map<String, Category> hints = new HashMap<>();

        addHints(hints, Category.CAMERA, "camera", "cam", "optics", "cinematic");
        addHints(hints, Category.LIGHTING, "lighting", "light", "lights", "illumination", "radiance");
        addHints(hints, Category.ATMOSPHERE, "atmosphere", "atmospheric", "atmospherics", "environment", "world");
        addHints(hints, Category.POSTPROCESS, "post", "postprocess", "postprocessing", "effects", "visuals", "image");
        addHints(hints, Category.MATERIALS, "material", "materials", "surface", "surfaces", "blocks", "entities", "terrain");

        return hints;
    }

    private static void addHints(Map<String, Category> map, Category category, String... keys)
    {
        for (String key : keys)
        {
            map.put(key, category);
        }
    }

    private static List<Rule> buildRules()
    {
        List<Rule> r = new ArrayList<>();

        /* Camera -> Depth of Field */
        addPhrases(r, Subcategory.DOF, 8, "depth of field", "focus distance", "focal length", "focal distance", "dof blur", "auto focus");
        addTokens(r, Subcategory.DOF, 7, "dof", "bokeh", "aperture", "autofocus", "focal", "coc", "hyperfocal");
        addTokens(r, Subcategory.DOF, 4, "focus", "fstop", "defocus");

        /* Camera -> Exposure */
        addPhrases(r, Subcategory.EXPOSURE, 8, "auto exposure", "shutter speed", "exposure compensation", "eye adaptation");
        addTokens(r, Subcategory.EXPOSURE, 7, "exposure", "autoexposure", "ae", "iso", "shutter", "ev", "adaptation");
        addTokens(r, Subcategory.EXPOSURE, 3, "luminance", "brightness");

        /* Camera -> Motion Blur */
        addPhrases(r, Subcategory.MOTION_BLUR, 9, "motion blur", "camera blur", "velocity blur");
        addTokens(r, Subcategory.MOTION_BLUR, 8, "motionblur", "mb");

        /* Camera -> Lens & Optics */
        addPhrases(r, Subcategory.LENS, 8, "chromatic aberration", "lens flare", "lens distortion", "tilt shift", "lens dirt", "camera fov");
        addTokens(r, Subcategory.LENS, 7, "vignette", "aberration", "chromatic", "anamorphic", "fisheye", "flare", "lens", "fov");
        addTokens(r, Subcategory.LENS, 4, "distortion", "zoom", "tilt");

        /* Lighting -> Sun & Moon */
        addPhrases(r, Subcategory.SUN_MOON, 8, "sun path", "sun angle", "sun light", "moon light", "sun color", "moon color", "sun size", "moon size");
        addTokens(r, Subcategory.SUN_MOON, 7, "sun", "moon", "sunlight", "moonlight", "solar", "lunar", "eclipse", "sunrise", "sunset", "noon", "midnight");
        addTokens(r, Subcategory.SUN_MOON, 4, "morning", "evening", "daylight", "day", "night");

        /* Lighting -> Shadows & AO */
        addPhrases(r, Subcategory.SHADOWS, 8, "ambient occlusion", "shadow map", "shadow distance", "shadow bias", "colored shadows", "soft shadows", "contact shadows");
        addTokens(r, Subcategory.SHADOWS, 7, "shadow", "shadows", "pcss", "ssao", "gtao", "hbao", "rtao", "ao", "penumbra", "occlusion", "cascade", "cascades");
        addTokens(r, Subcategory.SHADOWS, 3, "bias");

        /* Lighting -> Blocklight, Emissives & GI */
        addPhrases(r, Subcategory.BLOCKLIGHT, 8, "block light", "handheld light", "dynamic light", "global illumination", "colored lighting", "ore glow", "lava light");
        addTokens(r, Subcategory.BLOCKLIGHT, 7, "blocklight", "torch", "emissive", "emissives", "emission", "handheld", "glowstone", "lantern", "lamp", "gi", "rsm", "floodfill", "lightmap", "bounce");
        addTokens(r, Subcategory.BLOCKLIGHT, 4, "glow", "fire", "lava", "ore", "beacon", "redstone");

        /* Lighting -> Ambient & Specular */
        addPhrases(r, Subcategory.AMBIENT, 8, "minimum light", "night vision", "cave light", "sky light", "direct light", "indirect light");
        addTokens(r, Subcategory.AMBIENT, 6, "ambient", "skylight", "cave", "caves", "nether", "specular", "subsurface", "indirect", "direct");
        addTokens(r, Subcategory.AMBIENT, 3, "end", "minlight", "minimum");

        /* Atmosphere -> Sky & Stars */
        addPhrases(r, Subcategory.SKY, 8, "milky way", "night sky", "end sky", "nether sky", "sky color", "sky gradient", "shooting star", "northern lights");
        addTokens(r, Subcategory.SKY, 7, "sky", "skies", "zenith", "horizon", "star", "stars", "starfield", "galaxy", "nebula", "aurora", "rainbow", "rayleigh", "mie", "scattering", "celestial");

        /* Atmosphere -> Clouds */
        addPhrases(r, Subcategory.CLOUDS, 9, "volumetric clouds", "cloud height", "cloud speed", "cloud coverage", "cloud density", "cloud altitude", "cloud thickness");
        addTokens(r, Subcategory.CLOUDS, 8, "cloud", "clouds", "cirrus", "cumulus", "stratus", "altostratus", "cloudmap", "puff");

        /* Atmosphere -> Fog & Volumetrics */
        addPhrases(r, Subcategory.FOG, 9, "volumetric fog", "volumetric light", "light shaft", "light shafts", "god rays", "aerial perspective", "border fog", "cave fog", "atmospheric fog", "distance fog");
        addTokens(r, Subcategory.FOG, 8, "fog", "mist", "haze", "volumetric", "volumetrics", "vl", "godray", "godrays", "crepuscular", "shaft", "shafts", "aerial", "blindness");

        /* Atmosphere -> Weather & Rain */
        addPhrases(r, Subcategory.WEATHER_FX, 8, "rain puddles", "wet ground", "rain strength", "snow storm");
        addTokens(r, Subcategory.WEATHER_FX, 7, "weather", "rain", "rainy", "snow", "storm", "thunder", "lightning", "puddle", "puddles", "wet", "wetness", "blizzard");

        /* Post-Processing -> Bloom */
        addPhrases(r, Subcategory.BLOOM, 9, "bloom strength", "bloom intensity", "bloom radius", "bloom threshold");
        addTokens(r, Subcategory.BLOOM, 8, "bloom", "halation", "glare", "bloomy");

        /* Post-Processing -> Color Grading & Tonemap */
        addPhrases(r, Subcategory.COLOR, 8, "color grading", "color balance", "white balance", "color temperature", "tone map", "black level", "purkinje shift");
        addTokens(r, Subcategory.COLOR, 7, "tonemap", "tonemapping", "saturation", "vibrance", "contrast", "gamma", "tint", "temperature", "lut", "grade", "grading", "hue", "sepia", "monochrome", "purkinje", "filmic", "aces", "agx", "reinhard");
        addTokens(r, Subcategory.COLOR, 4, "color", "colors", "colour", "lift", "gain", "red", "green", "blue", "rgb", "warmth");

        /* Post-Processing -> Stylized & Sharpening */
        addPhrases(r, Subcategory.STYLIZED, 8, "film grain", "cel shading", "black outline", "edge outline", "screen border", "retro filter");
        addTokens(r, Subcategory.STYLIZED, 7, "outline", "outlines", "cel", "toon", "sharpen", "sharpening", "cas", "grain", "dither", "dithering", "retro", "crt", "vhs", "scanline", "scanlines", "pixel", "pixelate", "posterize", "letterbox", "crossprocess");

        /* Materials -> Water & Reflections */
        addPhrases(r, Subcategory.WATER, 9, "water waves", "water wave", "water fog", "water color", "water opacity", "water caustics", "water reflection", "screen space reflections", "underwater distortion");
        addTokens(r, Subcategory.WATER, 8, "water", "wave", "waves", "caustic", "caustics", "foam", "refraction", "reflection", "reflections", "ssr", "ripple", "ripples", "underwater", "ocean", "absorption", "fresnel");

        /* Materials -> PBR & Surfaces */
        addPhrases(r, Subcategory.PBR, 8, "parallax occlusion", "normal map", "specular map", "subsurface scattering", "integrated pbr", "entity glint");
        addTokens(r, Subcategory.PBR, 7, "pbr", "labpbr", "ipbr", "rp", "normal", "normals", "bump", "parallax", "pom", "roughness", "smoothness", "metallic", "metal", "porosity", "sss", "glint", "translucent", "portal");
        addTokens(r, Subcategory.PBR, 4, "ice", "glass", "crystal", "ore", "metalness", "material", "materials", "surface");

        /* Materials -> Foliage & Waving */
        addPhrases(r, Subcategory.FOLIAGE, 8, "waving leaves", "waving grass", "waving plants", "waving foliage", "wind speed", "wind strength");
        addTokens(r, Subcategory.FOLIAGE, 7, "foliage", "leaf", "leaves", "grass", "plant", "plants", "crop", "crops", "vine", "vines", "lily", "waving", "sway", "wind", "flower", "flowers", "banner");

        return r;
    }

    private static void addTokens(List<Rule> rules, Subcategory target, int weight, String... tokens)
    {
        for (String token : tokens)
        {
            rules.add(new Rule(target, token, weight, false));
        }
    }

    private static void addPhrases(List<Rule> rules, Subcategory target, int weight, String... phrases)
    {
        for (String phrase : phrases)
        {
            rules.add(new Rule(target, phrase, weight, true));
        }
    }
}
