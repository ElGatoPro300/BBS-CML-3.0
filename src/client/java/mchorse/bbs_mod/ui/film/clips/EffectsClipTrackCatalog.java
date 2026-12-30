package mchorse.bbs_mod.ui.film.clips;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.camera.clips.effects.EffectsClip.EffectFamily;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UILabelListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.Label;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Catalog of effects clip track metadata (titles, icons, colors, families)
 * and picker overlays for {@link UIEffectsClip}.
 */
public final class EffectsClipTrackCatalog
{
    private EffectsClipTrackCatalog()
    {}

    public static IKey getFamilyTitle(EffectFamily family)
    {
        EffectFamily safe = family == null ? EffectFamily.STYLIZED : family;

        return L10n.lang("bbs.ui.camera.panels.effects.family." + safe.id);
    }

    static void offerEffectsPicker(
        UIContext context,
        UIEffectsPickerOverlayPanel.Tab initialTab,
        List<String> existingChannels,
        Consumer<UIEffectsClip.EffectGroup> onAddGroup,
        Consumer<UIEffectsClip.EffectGroup> onRemoveGroup,
        Consumer<String> onAddChannel,
        Consumer<String> onRemoveChannel
    )
    {
        Runnable openClassic = () ->
        {
            if (initialTab == UIEffectsPickerOverlayPanel.Tab.CHANNELS)
            {
                offerEffectsKeys(context, existingChannels, onAddChannel);
            }
            else
            {
                Set<String> existingCategories = new HashSet<>();

                if (existingChannels != null)
                {
                    for (String id : existingChannels)
                    {
                        existingCategories.add(EffectsClip.getChannelCategory(id));
                    }
                }

                offerEffectsGroups(context, existingCategories, onAddGroup);
            }
        };

        UIEffectsPickerOverlayPanel picker = new UIEffectsPickerOverlayPanel(
            initialTab,
            existingChannels,
            onAddGroup,
            onRemoveGroup,
            onAddChannel,
            onRemoveChannel,
            openClassic
        );

        UIOverlay.addOverlay(context, picker, 0.78F, 0.78F);
    }

    static void offerEffectsGroups(UIContext context, Set<String> existingCategories, Consumer<UIEffectsClip.EffectGroup> callback)
    {
        List<Label<String>> list = new ArrayList<>();

        for (int i = 0; i < UIEffectsClip.EFFECT_GROUPS.size(); i++)
        {
            UIEffectsClip.EffectGroup group = UIEffectsClip.EFFECT_GROUPS.get(i);
            String category = group.channels.isEmpty() ? "" : EffectsClip.getChannelCategory(group.channels.get(0));

            if (existingCategories != null && existingCategories.contains(category))
            {
                continue;
            }

            list.add(new Label<>(group.title, String.valueOf(i)));
        }

        UILabelListOverlayPanel panel = new UILabelListOverlayPanel(UIKeys.CAMERA_PANELS_PICK_KEY, list, (indexStr) ->
        {
            try
            {
                int index = Integer.parseInt(indexStr);

                if (index >= 0 && index < UIEffectsClip.EFFECT_GROUPS.size())
                {
                    callback.accept(UIEffectsClip.EFFECT_GROUPS.get(index));
                }
            }
            catch (Exception ignored)
            {}
        });

        panel.strings.list.sort();

        UIOverlay.addOverlay(context, panel, 0.9F, 0.5F);
    }

    static void offerEffectsKeys(UIContext context, List<String> existing, Consumer<String> callback)
    {
        List<Label<String>> list = new ArrayList<>();

        for (UIEffectsClip.EffectGroup group : UIEffectsClip.EFFECT_GROUPS)
        {
            for (String id : group.channels)
            {
                if (!existing.contains(id))
                {
                    list.add(new Label<>(getTrackTitle(id), id));
                }
            }
        }

        UILabelListOverlayPanel panel = new UILabelListOverlayPanel(UIKeys.CAMERA_PANELS_PICK_KEY, list, callback);

        panel.strings.list.sort();

        UIOverlay.addOverlay(context, panel, 0.9F, 0.5F);
    }

    static IKey getTrackTitle(String channelId)
    {
        return switch (channelId)
        {
            /* Aberration */
            case EffectsClip.ABERRATION_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_ABERRATION_STRENGTH;
            case EffectsClip.ABERRATION_ANGLE -> UIKeys.CAMERA_PANELS_EFFECTS_ABERRATION_ANGLE;
            case EffectsClip.ABERRATION_DIRECTIONAL -> UIKeys.CAMERA_PANELS_EFFECTS_ABERRATION_DIRECTIONAL;
            case EffectsClip.ABERRATION_RADIUS -> UIKeys.CAMERA_PANELS_EFFECTS_ABERRATION_RADIUS;
            case EffectsClip.ABERRATION_HARDNESS -> UIKeys.CAMERA_PANELS_EFFECTS_ABERRATION_HARDNESS;
            case EffectsClip.ABERRATION_BALANCE -> UIKeys.CAMERA_PANELS_EFFECTS_ABERRATION_BALANCE;
            case EffectsClip.ABERRATION_SPECTRUM -> UIKeys.CAMERA_PANELS_EFFECTS_ABERRATION_SPECTRUM;
            case EffectsClip.ABERRATION_GREEN -> UIKeys.CAMERA_PANELS_EFFECTS_ABERRATION_GREEN;

            /* Lens Distortion */
            case EffectsClip.LENS_DISTORTION -> UIKeys.CAMERA_PANELS_EFFECTS_LENS_DISTORTION;
            case EffectsClip.LENS_RADIUS_X -> UIKeys.CAMERA_PANELS_EFFECTS_LENS_RADIUS_X;
            case EffectsClip.LENS_RADIUS_Y -> UIKeys.CAMERA_PANELS_EFFECTS_LENS_RADIUS_Y;
            case EffectsClip.LENS_HARDNESS -> UIKeys.CAMERA_PANELS_EFFECTS_LENS_HARDNESS;
            case EffectsClip.LENS_SHARPEN -> UIKeys.CAMERA_PANELS_EFFECTS_LENS_SHARPEN;
            case EffectsClip.LENS_DISTANCE_FACTOR -> UIKeys.CAMERA_PANELS_EFFECTS_LENS_DISTANCE_FACTOR;

            /* Color Grading */
            case EffectsClip.GRADE_EXPOSURE -> UIKeys.CAMERA_PANELS_EFFECTS_GRADE_EXPOSURE;
            case EffectsClip.GRADE_BRIGHTNESS -> UIKeys.CAMERA_PANELS_EFFECTS_GRADE_BRIGHTNESS;
            case EffectsClip.GRADE_CONTRAST -> UIKeys.CAMERA_PANELS_EFFECTS_GRADE_CONTRAST;
            case EffectsClip.GRADE_SATURATION -> UIKeys.CAMERA_PANELS_EFFECTS_GRADE_SATURATION;
            case EffectsClip.GRADE_VIBRANCE -> UIKeys.CAMERA_PANELS_EFFECTS_GRADE_VIBRANCE;
            case EffectsClip.GRADE_HUE -> UIKeys.CAMERA_PANELS_EFFECTS_GRADE_HUE;
            case EffectsClip.GRADE_INVERT -> UIKeys.CAMERA_PANELS_EFFECTS_GRADE_INVERT;
            case EffectsClip.GRADE_FILM -> UIKeys.CAMERA_PANELS_EFFECTS_GRADE_FILM;
            case EffectsClip.GRADE_FILM_CURVE -> UIKeys.CAMERA_PANELS_EFFECTS_GRADE_FILM_CURVE;
            case EffectsClip.GRADE_TEMPERATURE -> UIKeys.CAMERA_PANELS_EFFECTS_GRADE_TEMPERATURE;
            case EffectsClip.GRADE_TINT -> UIKeys.CAMERA_PANELS_EFFECTS_GRADE_TINT;
            case EffectsClip.GRADE_LEVELS_BLACK -> UIKeys.CAMERA_PANELS_EFFECTS_GRADE_LEVELS_BLACK;
            case EffectsClip.GRADE_LEVELS_WHITE -> UIKeys.CAMERA_PANELS_EFFECTS_GRADE_LEVELS_WHITE;
            case EffectsClip.GRADE_LEVELS_GAMMA -> UIKeys.CAMERA_PANELS_EFFECTS_GRADE_LEVELS_GAMMA;
            case EffectsClip.GRADE_LIFT -> UIKeys.CAMERA_PANELS_EFFECTS_GRADE_LIFT;
            case EffectsClip.GRADE_GAMMA -> UIKeys.CAMERA_PANELS_EFFECTS_GRADE_GAMMA;
            case EffectsClip.GRADE_GAIN -> UIKeys.CAMERA_PANELS_EFFECTS_GRADE_GAIN;

            /* Bloom */
            case EffectsClip.BLOOM_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_BLOOM_STRENGTH;
            case EffectsClip.BLOOM_THRESHOLD -> UIKeys.CAMERA_PANELS_EFFECTS_BLOOM_THRESHOLD;
            case EffectsClip.BLOOM_RADIUS -> UIKeys.CAMERA_PANELS_EFFECTS_BLOOM_RADIUS;
            case EffectsClip.BLOOM_DIRT -> UIKeys.CAMERA_PANELS_EFFECTS_BLOOM_DIRT;
            case EffectsClip.BLOOM_DIRT_SIZE -> UIKeys.CAMERA_PANELS_EFFECTS_BLOOM_DIRT_SIZE;
            case EffectsClip.BLOOM_DIRT_COLOR -> UIKeys.CAMERA_PANELS_EFFECTS_BLOOM_DIRT_COLOR;

            /* Gradient / Colorize */
            case EffectsClip.GRADIENT_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_GRADIENT_STRENGTH;
            case EffectsClip.GRADIENT_COLOR_A -> UIKeys.CAMERA_PANELS_EFFECTS_GRADIENT_COLOR_A;
            case EffectsClip.GRADIENT_COLOR_B -> UIKeys.CAMERA_PANELS_EFFECTS_GRADIENT_COLOR_B;
            case EffectsClip.GRADIENT_ANGLE -> UIKeys.CAMERA_PANELS_EFFECTS_GRADIENT_ANGLE;

            /* Vignette */
            case EffectsClip.VIGNETTE_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_VIGNETTE_STRENGTH;
            case EffectsClip.VIGNETTE_SMOOTHNESS -> UIKeys.CAMERA_PANELS_EFFECTS_VIGNETTE_SMOOTHNESS;
            case EffectsClip.VIGNETTE_COLOR -> UIKeys.CAMERA_PANELS_EFFECTS_VIGNETTE_COLOR;

            /* Film Grain */
            case EffectsClip.GRAIN_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_GRAIN_STRENGTH;
            case EffectsClip.GRAIN_SIZE -> UIKeys.CAMERA_PANELS_EFFECTS_GRAIN_SIZE;

            /* VHS & Vintage */
            case EffectsClip.VHS_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_VHS_STRENGTH;
            case EffectsClip.VINTAGE_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_VINTAGE_STRENGTH;
            case EffectsClip.VINTAGE_DUST -> UIKeys.CAMERA_PANELS_EFFECTS_VINTAGE_DUST;

            /* Blur, Focus, Underwater, Rain, Heat & Light Leak */
            case EffectsClip.BLUR_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_BLUR_STRENGTH;
            case EffectsClip.BLUR_RADIAL -> UIKeys.CAMERA_PANELS_EFFECTS_BLUR_RADIAL;
            case EffectsClip.FOCUS_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_FOCUS_STRENGTH;
            case EffectsClip.FOCUS_DISTANCE -> UIKeys.CAMERA_PANELS_EFFECTS_FOCUS_DISTANCE;
            case EffectsClip.FOCUS_FSTOP -> UIKeys.CAMERA_PANELS_EFFECTS_FOCUS_FSTOP;
            case EffectsClip.FOCUS_SHARP -> UIKeys.CAMERA_PANELS_EFFECTS_FOCUS_SHARP;
            case EffectsClip.FOCUS_SENSOR -> UIKeys.CAMERA_PANELS_EFFECTS_FOCUS_SENSOR;
            case EffectsClip.FOCUS_AUTOFOCUS -> UIKeys.CAMERA_PANELS_EFFECTS_FOCUS_AUTOFOCUS;
            case EffectsClip.UNDERWATER_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_UNDERWATER_STRENGTH;
            case EffectsClip.UNDERWATER_DISTORTION -> UIKeys.CAMERA_PANELS_EFFECTS_UNDERWATER_DISTORTION;
            case EffectsClip.UNDERWATER_CAUSTICS -> UIKeys.CAMERA_PANELS_EFFECTS_UNDERWATER_CAUSTICS;
            case EffectsClip.UNDERWATER_FOG -> UIKeys.CAMERA_PANELS_EFFECTS_UNDERWATER_FOG;
            case EffectsClip.UNDERWATER_COLOR -> UIKeys.CAMERA_PANELS_EFFECTS_UNDERWATER_COLOR;
            case EffectsClip.RAIN_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_RAIN_STRENGTH;
            case EffectsClip.HEAT_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_HEAT_STRENGTH;
            case EffectsClip.HEAT_SPEED -> UIKeys.CAMERA_PANELS_EFFECTS_HEAT_SPEED;
            case EffectsClip.HEAT_SCALE -> UIKeys.CAMERA_PANELS_EFFECTS_HEAT_SCALE;
            case EffectsClip.LIGHT_LEAK_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_LIGHT_LEAK_STRENGTH;

            /* Stylized: Pixelate, Glitch, CRT, Halftone & Speedlines */
            case EffectsClip.PIXELATE_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_PIXELATE_STRENGTH;
            case EffectsClip.PIXELATE_SIZE -> UIKeys.CAMERA_PANELS_EFFECTS_PIXELATE_SIZE;
            case EffectsClip.PIXELATE_COLORS -> UIKeys.CAMERA_PANELS_EFFECTS_PIXELATE_COLORS;
            case EffectsClip.PIXELATE_DITHER -> UIKeys.CAMERA_PANELS_EFFECTS_PIXELATE_DITHER;
            case EffectsClip.GLITCH_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_GLITCH_STRENGTH;
            case EffectsClip.GLITCH_BLOCKS -> UIKeys.CAMERA_PANELS_EFFECTS_GLITCH_BLOCKS;
            case EffectsClip.GLITCH_SPEED -> UIKeys.CAMERA_PANELS_EFFECTS_GLITCH_SPEED;
            case EffectsClip.CRT_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_CRT_STRENGTH;
            case EffectsClip.CRT_CURVATURE -> UIKeys.CAMERA_PANELS_EFFECTS_CRT_CURVATURE;
            case EffectsClip.CRT_SCANLINES -> UIKeys.CAMERA_PANELS_EFFECTS_CRT_SCANLINES;
            case EffectsClip.HALFTONE_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_HALFTONE_STRENGTH;
            case EffectsClip.HALFTONE_SCALE -> UIKeys.CAMERA_PANELS_EFFECTS_HALFTONE_SCALE;
            case EffectsClip.HALFTONE_ANGLE -> UIKeys.CAMERA_PANELS_EFFECTS_HALFTONE_ANGLE;
            case EffectsClip.HALFTONE_HATCHING -> UIKeys.CAMERA_PANELS_EFFECTS_HALFTONE_HATCHING;
            case EffectsClip.HALFTONE_DEPTH -> UIKeys.CAMERA_PANELS_EFFECTS_HALFTONE_DEPTH;
            case EffectsClip.HALFTONE_FOCUS_DISTANCE -> UIKeys.CAMERA_PANELS_EFFECTS_HALFTONE_FOCUS_DISTANCE;
            case EffectsClip.HALFTONE_FOCUS_RANGE -> UIKeys.CAMERA_PANELS_EFFECTS_HALFTONE_FOCUS_RANGE;
            case EffectsClip.HALFTONE_AUTOFOCUS -> UIKeys.CAMERA_PANELS_EFFECTS_HALFTONE_AUTOFOCUS;
            case EffectsClip.HALFTONE_CMYK_SHIFT -> UIKeys.CAMERA_PANELS_EFFECTS_HALFTONE_CMYK_SHIFT;
            case EffectsClip.SPEEDLINES_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_SPEEDLINES_STRENGTH;
            case EffectsClip.SPEEDLINES_DENSITY -> UIKeys.CAMERA_PANELS_EFFECTS_SPEEDLINES_DENSITY;
            case EffectsClip.SPEEDLINES_RADIUS -> UIKeys.CAMERA_PANELS_EFFECTS_SPEEDLINES_RADIUS;
            case EffectsClip.SPEEDLINES_SPEED -> UIKeys.CAMERA_PANELS_EFFECTS_SPEEDLINES_SPEED;
            case EffectsClip.SPEEDLINES_COLOR -> UIKeys.CAMERA_PANELS_EFFECTS_SPEEDLINES_COLOR;

            /* Swirl */
            case EffectsClip.SWIRL_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_SWIRL_STRENGTH;
            case EffectsClip.SWIRL_ANGLE -> UIKeys.CAMERA_PANELS_EFFECTS_SWIRL_ANGLE;
            case EffectsClip.SWIRL_RADIUS -> UIKeys.CAMERA_PANELS_EFFECTS_SWIRL_RADIUS;

            /* Cartoon */
            case EffectsClip.CARTOON_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_CARTOON_STRENGTH;
            case EffectsClip.CARTOON_RADIUS -> UIKeys.CAMERA_PANELS_EFFECTS_CARTOON_RADIUS;
            case EffectsClip.CARTOON_LEVELS -> UIKeys.CAMERA_PANELS_EFFECTS_CARTOON_LEVELS;
            case EffectsClip.CARTOON_BRIGHTNESS -> UIKeys.CAMERA_PANELS_EFFECTS_CARTOON_BRIGHTNESS;
            case EffectsClip.CARTOON_CONTRAST -> UIKeys.CAMERA_PANELS_EFFECTS_CARTOON_CONTRAST;
            case EffectsClip.CARTOON_EDGES -> UIKeys.CAMERA_PANELS_EFFECTS_CARTOON_EDGES;
            case EffectsClip.CARTOON_DOTS -> UIKeys.CAMERA_PANELS_EFFECTS_CARTOON_DOTS;
            case EffectsClip.CARTOON_DOT_SIZE -> UIKeys.CAMERA_PANELS_EFFECTS_CARTOON_DOT_SIZE;
            case EffectsClip.CARTOON_DOT_SOFTNESS -> UIKeys.CAMERA_PANELS_EFFECTS_CARTOON_DOT_SOFTNESS;

            /* Outline of the shapes */
            case EffectsClip.OUTLINE_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_OUTLINE_STRENGTH;
            case EffectsClip.OUTLINE_COLOR -> UIKeys.CAMERA_PANELS_EFFECTS_OUTLINE_COLOR;
            case EffectsClip.OUTLINE_RADIUS -> UIKeys.CAMERA_PANELS_EFFECTS_OUTLINE_RADIUS;
            case EffectsClip.OUTLINE_DEPTH -> UIKeys.CAMERA_PANELS_EFFECTS_OUTLINE_DEPTH;
            case EffectsClip.OUTLINE_DEPTH_FADE -> UIKeys.CAMERA_PANELS_EFFECTS_OUTLINE_DEPTH_FADE;
            case EffectsClip.OUTLINE_NORMAL -> UIKeys.CAMERA_PANELS_EFFECTS_OUTLINE_NORMAL;
            case EffectsClip.OUTLINE_NORMAL_THRESHOLD -> UIKeys.CAMERA_PANELS_EFFECTS_OUTLINE_NORMAL_THRESHOLD;
            case EffectsClip.OUTLINE_NORMAL_FADE -> UIKeys.CAMERA_PANELS_EFFECTS_OUTLINE_NORMAL_FADE;
            case EffectsClip.OUTLINE_BLEND -> UIKeys.CAMERA_PANELS_EFFECTS_OUTLINE_BLEND;

            /* Pixel Sorting */
            case EffectsClip.SORT_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_SORT_STRENGTH;
            case EffectsClip.SORT_LENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_SORT_LENGTH;
            case EffectsClip.SORT_DIRECTION -> UIKeys.CAMERA_PANELS_EFFECTS_SORT_DIRECTION;
            case EffectsClip.SORT_MODE -> UIKeys.CAMERA_PANELS_EFFECTS_SORT_MODE;
            case EffectsClip.SORT_LOW -> UIKeys.CAMERA_PANELS_EFFECTS_SORT_LOW;
            case EffectsClip.SORT_HIGH -> UIKeys.CAMERA_PANELS_EFFECTS_SORT_HIGH;
            case EffectsClip.SORT_INVERT -> UIKeys.CAMERA_PANELS_EFFECTS_SORT_INVERT;

            /* Color Tint */
            case EffectsClip.COLOR_TINT -> UIKeys.CAMERA_PANELS_EFFECTS_COLOR_TINT;
            case EffectsClip.COLOR_OPACITY -> UIKeys.CAMERA_PANELS_EFFECTS_COLOR_OPACITY;

            /* Letterbox */
            case EffectsClip.LETTERBOX_SIZE -> UIKeys.CAMERA_PANELS_EFFECTS_LETTERBOX_SIZE;
            case EffectsClip.LETTERBOX_COLOR -> UIKeys.CAMERA_PANELS_EFFECTS_LETTERBOX_COLOR;
            case EffectsClip.LETTERBOX_ROTATION -> UIKeys.CAMERA_PANELS_EFFECTS_LETTERBOX_ROTATION;
            case EffectsClip.LETTERBOX_ZOOM -> UIKeys.CAMERA_PANELS_EFFECTS_LETTERBOX_ZOOM;
            case EffectsClip.LETTERBOX_OFFSET_X -> UIKeys.CAMERA_PANELS_EFFECTS_LETTERBOX_OFFSET_X;
            case EffectsClip.LETTERBOX_OFFSET_Y -> UIKeys.CAMERA_PANELS_EFFECTS_LETTERBOX_OFFSET_Y;

            /* Eye Mask */
            case EffectsClip.EYE_SIZE -> UIKeys.CAMERA_PANELS_EFFECTS_EYE_SIZE;
            case EffectsClip.EYE_WIDTH -> UIKeys.CAMERA_PANELS_EFFECTS_EYE_WIDTH;
            case EffectsClip.EYE_SMOOTHNESS -> UIKeys.CAMERA_PANELS_EFFECTS_EYE_SMOOTHNESS;
            case EffectsClip.EYE_COLOR -> UIKeys.CAMERA_PANELS_EFFECTS_EYE_COLOR;
            case EffectsClip.EYE_ROTATION -> UIKeys.CAMERA_PANELS_EFFECTS_EYE_ROTATION;
            case EffectsClip.EYE_ZOOM -> UIKeys.CAMERA_PANELS_EFFECTS_EYE_ZOOM;
            case EffectsClip.EYE_OFFSET_X -> UIKeys.CAMERA_PANELS_EFFECTS_EYE_OFFSET_X;
            case EffectsClip.EYE_OFFSET_Y -> UIKeys.CAMERA_PANELS_EFFECTS_EYE_OFFSET_Y;

            /* Impact Frame */
            case EffectsClip.IMPACT_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_IMPACT_STRENGTH;
            case EffectsClip.IMPACT_THRESHOLD -> UIKeys.CAMERA_PANELS_EFFECTS_IMPACT_THRESHOLD;
            case EffectsClip.IMPACT_CONTRAST -> UIKeys.CAMERA_PANELS_EFFECTS_IMPACT_CONTRAST;
            case EffectsClip.IMPACT_EDGE_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_IMPACT_EDGE_STRENGTH;
            case EffectsClip.IMPACT_EDGE_THICKNESS -> UIKeys.CAMERA_PANELS_EFFECTS_IMPACT_EDGE_THICKNESS;
            case EffectsClip.IMPACT_CENTER_X -> UIKeys.CAMERA_PANELS_EFFECTS_IMPACT_CENTER_X;
            case EffectsClip.IMPACT_CENTER_Y -> UIKeys.CAMERA_PANELS_EFFECTS_IMPACT_CENTER_Y;
            case EffectsClip.IMPACT_BLAST_RADIUS -> UIKeys.CAMERA_PANELS_EFFECTS_IMPACT_BLAST_RADIUS;
            case EffectsClip.IMPACT_RAYS_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_IMPACT_RAYS_STRENGTH;
            case EffectsClip.IMPACT_RAYS_DENSITY -> UIKeys.CAMERA_PANELS_EFFECTS_IMPACT_RAYS_DENSITY;
            case EffectsClip.IMPACT_SMEAR_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_IMPACT_SMEAR_STRENGTH;
            case EffectsClip.IMPACT_LIGHTNING_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_IMPACT_LIGHTNING_STRENGTH;
            case EffectsClip.IMPACT_SLASH_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_IMPACT_SLASH_STRENGTH;
            case EffectsClip.IMPACT_SLASH_ANGLE -> UIKeys.CAMERA_PANELS_EFFECTS_IMPACT_SLASH_ANGLE;
            case EffectsClip.IMPACT_SLASH_WIDTH -> UIKeys.CAMERA_PANELS_EFFECTS_IMPACT_SLASH_WIDTH;
            case EffectsClip.IMPACT_DEPTH_SPLIT -> UIKeys.CAMERA_PANELS_EFFECTS_IMPACT_DEPTH_SPLIT;
            case EffectsClip.IMPACT_DEPTH_CUTOFF -> UIKeys.CAMERA_PANELS_EFFECTS_IMPACT_DEPTH_CUTOFF;
            case EffectsClip.IMPACT_CORE_GLOW -> UIKeys.CAMERA_PANELS_EFFECTS_IMPACT_CORE_GLOW;
            case EffectsClip.IMPACT_INVERT -> UIKeys.CAMERA_PANELS_EFFECTS_IMPACT_INVERT;
            case EffectsClip.IMPACT_DARK_COLOR -> UIKeys.CAMERA_PANELS_EFFECTS_IMPACT_DARK_COLOR;
            case EffectsClip.IMPACT_LIGHT_COLOR -> UIKeys.CAMERA_PANELS_EFFECTS_IMPACT_LIGHT_COLOR;
            case EffectsClip.IMPACT_CORE_COLOR -> UIKeys.CAMERA_PANELS_EFFECTS_IMPACT_CORE_COLOR;

            default -> IKey.constant(channelId);
        };
    }

    /** The names of the choices of a parameter, or nothing for one that is an amount. */
    public static List<IKey> getChoices(String channelId)
    {
        return switch (channelId)
        {
            case EffectsClip.GRADE_FILM_CURVE -> List.of(
                UIKeys.CAMERA_PANELS_EFFECTS_GRADE_FILM_SOFT, UIKeys.CAMERA_PANELS_EFFECTS_GRADE_FILM_STRONG, UIKeys.CAMERA_PANELS_EFFECTS_GRADE_FILM_NEUTRAL
            );
            case EffectsClip.OUTLINE_BLEND -> List.of(
                UIKeys.CAMERA_PANELS_IMAGE_BLEND_MODE_NORMAL, UIKeys.CAMERA_PANELS_IMAGE_BLEND_MODE_ADD, UIKeys.CAMERA_PANELS_IMAGE_BLEND_MODE_SCREEN,
                UIKeys.CAMERA_PANELS_IMAGE_BLEND_MODE_MULTIPLY, UIKeys.CAMERA_PANELS_IMAGE_BLEND_MODE_OVERLAY
            );
            case EffectsClip.SORT_DIRECTION -> List.of(
                UIKeys.ENGINE_TASK_BAR_RIGHT, UIKeys.ENGINE_TASK_BAR_LEFT, UIKeys.ACTIONS_BLOCK_DIRECTION_DOWN, UIKeys.ACTIONS_BLOCK_DIRECTION_UP
            );
            case EffectsClip.SORT_MODE -> List.of(
                UIKeys.CAMERA_PANELS_CURVES_BRIGHTNESS, UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_VAR_HUE, UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_VAR_SATURATION
            );
            default -> List.of();
        };
    }

    static Icon getTrackIcon(String channelId)
    {
        String category = EffectsClip.getChannelCategory(channelId);

        return switch (category)
        {
            case "aberration" -> Icons.CAMERA;
            case "lens" -> Icons.SPHERE;
            case "grade" -> Icons.COLOR;
            case "bloom" -> Icons.LIGHT;
            case "gradient" -> Icons.COLOR;
            case "vignette" -> Icons.MATERIAL;
            case "grain" -> Icons.PARTICLE;
            case "vhs" -> Icons.CONSOLE;
            case "vintage" -> Icons.FILM;
            case "blur" -> Icons.REFRESH;
            case "focus" -> Icons.FRUSTUM;
            case "underwater" -> Icons.DROP;
            case "rain" -> Icons.DROP;
            case "heat" -> Icons.SUN;
            case "light_leak" -> Icons.LIGHT;
            case "pixelate" -> Icons.BLOCK;
            case "glitch" -> Icons.CONSOLE;
            case "crt" -> Icons.CAMERA;
            case "halftone" -> Icons.PARTICLE;
            case "swirl" -> Icons.REFRESH;
            case "cartoon" -> Icons.MATERIAL;
            case "outline" -> Icons.POSE;
            case "sort" -> Icons.GRAPH;
            case "speedlines" -> Icons.SHARD;
            case "color" -> Icons.COLOR;
            case "letterbox" -> Icons.FILM;
            case "eye" -> Icons.VISIBLE;
            case "impact" -> Icons.SHARD;
            default -> Icons.GRAPH;
        };
    }

    static int getTrackColor(String channelId)
    {
        String category = EffectsClip.getChannelCategory(channelId);

        return switch (category)
        {
            case "aberration" -> 0xFF8A2BE2;
            case "lens" -> 0xFF20B2AA;
            case "grade" -> 0xFFFFA500;
            case "bloom" -> 0xFFFFE066;
            case "gradient" -> 0xFF2EB8B8;
            case "vignette" -> 0xFF708090;
            case "grain" -> 0xFFDAA520;
            case "vhs" -> 0xFF9370DB;
            case "vintage" -> 0xFFCD853F;
            case "blur" -> 0xFF4682B4;
            case "focus" -> 0xFF7AB8F5;
            case "underwater" -> 0xFF0E7C9C;
            case "rain" -> 0xFF00CED1;
            case "heat" -> 0xFFFF4500;
            case "light_leak" -> 0xFFFFD700;
            case "pixelate" -> 0xFF66CC66;
            case "glitch" -> 0xFFFF33AA;
            case "crt" -> 0xFF44AA88;
            case "halftone" -> 0xFFEE8844;
            case "swirl" -> 0xFF3FA7D6;
            case "cartoon" -> 0xFFFF9F5A;
            case "outline" -> 0xFFA0B0C0;
            case "sort" -> 0xFFE066C2;
            case "speedlines" -> 0xFF66CCFF;
            case "color" -> 0xFFDC143C;
            case "letterbox" -> 0xFF2F4F4F;
            case "eye" -> 0xFFBA55D3;
            case "impact" -> 0xFFFF2442;
            default -> channelId.hashCode() & Colors.RGB;
        };
    }
}
