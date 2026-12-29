package mchorse.bbs_mod.ui.film.clips;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.clips.misc.CurveClip;
import mchorse.bbs_mod.camera.clips.misc.SkyCurves;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.KeyframeTrackCatalog;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.iris.ShaderCurves;
import mchorse.bbs_mod.utils.shaders.ShaderCurveCatalog;
import mchorse.bbs_mod.utils.shaders.ShaderCurveCatalog.Category;
import mchorse.bbs_mod.utils.shaders.ShaderCurveCatalog.Classification;
import mchorse.bbs_mod.utils.shaders.ShaderCurveCatalog.Subcategory;
import mchorse.bbs_mod.utils.shaders.ShaderMenu;

import java.util.Map;

/**
 * UI adapter metadata catalog for {@link CurveClip} tracks: resolves localized category and
 * subcategory labels, icons, harmonious track colors, and human-readable shader option names.
 */
public final class CurveClipTrackCatalog
{
    public static final class Context
    {
        public final ShaderMenu menu;
        public final Map<String, String> rawLang;

        private Context(ShaderMenu menu, Map<String, String> rawLang)
        {
            this.menu = menu;
            this.rawLang = rawLang;
        }

        public static Context capture()
        {
            ShaderMenu menu = BBSSettings.shaderCurvesEnabled.get() ? BBSRendering.buildShaderMenu() : null;
            Map<String, String> rawLang = BBSRendering.getShadersRawLanguageMap(BBSModClient.getLanguageKey());

            return new Context(menu, rawLang);
        }

        public static Context of(ShaderMenu menu, Map<String, String> rawLang)
        {
            return new Context(menu, rawLang);
        }
    }

    private CurveClipTrackCatalog()
    {}

    public static boolean isCurveSheet(UIKeyframeSheet sheet)
    {
        return sheet != null
            && sheet.property == null
            && sheet.channel != null
            && sheet.channel.getParent() != null
            && sheet.channel.getParent().getParent() instanceof CurveClip;
    }

    public static Classification classify(String channelId, Context context)
    {
        ShaderMenu menu = context == null ? null : context.menu;
        Map<String, String> rawLang = context == null ? null : context.rawLang;

        return ShaderCurveCatalog.classifyChannel(channelId, menu, rawLang);
    }

    public static IKey getCategoryTitle(Category category)
    {
        Category safe = category == null ? Category.OTHER : category;

        if (safe == Category.CHROMA_SKY)
        {
            return UIKeys.CHROMA_SKY_TITLE;
        }

        return L10n.lang("bbs.ui.camera.panels.curves.group." + safe.id);
    }

    public static IKey getSubcategoryTitle(Subcategory subcategory)
    {
        if (subcategory == null)
        {
            return IKey.EMPTY;
        }

        return L10n.lang("bbs.ui.camera.panels.curves.subgroup." + subcategory.id);
    }

    public static Icon getCategoryIcon(Category category)
    {
        if (category == null)
        {
            return Icons.GRAPH;
        }

        return switch (category)
        {
            case WORLD -> Icons.GLOBE;
            case CHROMA_SKY -> Icons.COLOR;
            case CAMERA -> Icons.CAMERA;
            case LIGHTING -> Icons.SUN;
            case ATMOSPHERE -> Icons.SPHERE;
            case POSTPROCESS -> Icons.LIGHT;
            case MATERIALS -> Icons.MATERIAL;
            case OTHER -> Icons.GRAPH;
        };
    }

    public static Icon getSubcategoryIcon(Subcategory subcategory)
    {
        if (subcategory == null)
        {
            return Icons.GRAPH;
        }

        return switch (subcategory)
        {
            case DOF -> Icons.VISIBLE;
            case EXPOSURE -> Icons.LIGHT;
            case MOTION_BLUR -> Icons.REFRESH;
            case LENS -> Icons.CAMERA;
            case SUN_MOON -> Icons.SUN;
            case SHADOWS -> Icons.MATERIAL;
            case BLOCKLIGHT -> Icons.LIGHT;
            case AMBIENT -> Icons.SPHERE;
            case SKY -> Icons.GLOBE;
            case CLOUDS -> Icons.SPHERE;
            case FOG -> Icons.PARTICLE;
            case WEATHER_FX -> Icons.DROP;
            case BLOOM -> Icons.LIGHT;
            case COLOR -> Icons.COLOR;
            case STYLIZED -> Icons.SHARD;
            case WATER -> Icons.DROP;
            case PBR -> Icons.BLOCK;
            case FOLIAGE -> Icons.PARTICLE;
        };
    }

    public static int getCategoryColor(Category category)
    {
        return category == null ? Category.OTHER.color : category.color;
    }

    public static int getSubcategoryColor(Subcategory subcategory)
    {
        if (subcategory == null)
        {
            return Category.OTHER.color;
        }

        return KeyframeTrackCatalog.subcategoryTone(subcategory.category.color, subcategory.order);
    }

    public static IKey getSkyTitle(String id)
    {
        return L10n.lang("bbs.ui.camera.panels.curves." + id);
    }

    public static IKey getTrackTitle(String channelId, Context context)
    {
        if (channelId == null)
        {
            return IKey.EMPTY;
        }

        IKey builtin = switch (channelId)
        {
            case CurveClip.SUN_PATH_ROTATION -> UIKeys.WORLD_SUN_PATH_ROTATION;
            case ShaderCurves.SUN_ROTATION -> UIKeys.CAMERA_PANELS_CURVES_SUN_ROTATION;
            case ShaderCurves.BRIGHTNESS -> UIKeys.CAMERA_PANELS_CURVES_BRIGHTNESS;
            case ShaderCurves.WEATHER -> UIKeys.CAMERA_PANELS_CURVES_WEATHER;
            case CurveClip.CHROMA_SKY_ENABLED -> UIKeys.CHROMA_SKY_ENABLED;
            case CurveClip.CHROMA_SKY_TERRAIN -> UIKeys.CHROMA_SKY_TERRAIN;
            case CurveClip.CHROMA_SKY_CLOUDS -> UIKeys.CHROMA_SKY_CLOUDS;
            case CurveClip.CHROMA_SKY_BILLBOARD -> UIKeys.CHROMA_SKY_BILLBOARD;
            case CurveClip.CHROMA_SKY_COLOR -> UIKeys.CHROMA_SKY_COLOR;
            default -> null;
        };

        if (builtin != null)
        {
            return builtin;
        }

        if (SkyCurves.isSky(channelId))
        {
            return getSkyTitle(channelId);
        }

        String optionId = ShaderCurveCatalog.stripShaderPrefix(channelId);
        Map<String, String> rawLang = context == null ? null : context.rawLang;

        if (rawLang != null)
        {
            String translated = ShaderMenu.translateOption(optionId, rawLang);

            if (!translated.isEmpty() && !translated.equals(optionId))
            {
                return IKey.constant(translated);
            }
        }

        return IKey.constant(ShaderCurveCatalog.prettifyOptionId(optionId));
    }

    public static Icon getTrackIcon(Classification classification)
    {
        if (classification == null)
        {
            return Icons.GRAPH;
        }

        return classification.subcategory != null
            ? getSubcategoryIcon(classification.subcategory)
            : getCategoryIcon(classification.category);
    }

    public static int getTrackColor(String channelId, Classification classification)
    {
        if (channelId != null)
        {
            int explicit = switch (channelId)
            {
                case ShaderCurves.SUN_ROTATION -> 0xF5C84C;
                case CurveClip.SUN_PATH_ROTATION -> 0xEFA04A;
                case ShaderCurves.BRIGHTNESS -> 0xF5E98A;
                case ShaderCurves.WEATHER -> 0x67C6F0;
                case CurveClip.CHROMA_SKY_ENABLED -> 0xEEEEEE;
                case CurveClip.CHROMA_SKY_COLOR -> 0xEA80FC;
                case CurveClip.CHROMA_SKY_TERRAIN -> 0x74C66A;
                case CurveClip.CHROMA_SKY_CLOUDS -> 0x84C9EF;
                case CurveClip.CHROMA_SKY_BILLBOARD -> 0xE9B45A;
                default -> -1;
            };

            if (explicit != -1)
            {
                return explicit;
            }
        }

        int base = classification == null
            ? Category.OTHER.color
            : (classification.subcategory != null
                ? getSubcategoryColor(classification.subcategory)
                : getCategoryColor(classification.category));

        return KeyframeTrackCatalog.shade(base, channelId == null ? "" : channelId);
    }
}
