package mchorse.bbs_mod.ui.film.clips;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.effects.EffectsPropertyEditor;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIFilmKeyframes;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.overlay.UILabelListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.Label;
import mchorse.bbs_mod.ui.utils.TreeGuides;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public class UIEffectsClip extends UIClip<EffectsClip>
{
    public static class EffectGroup
    {
        public final IKey title;
        public final Icon icon;
        public final int color;
        public final List<String> channels;

        public EffectGroup(IKey title, Icon icon, int color, List<String> channels)
        {
            this.title = title;
            this.icon = icon;
            this.color = color;
            this.channels = channels;
        }
    }

    public static final List<EffectGroup> EFFECT_GROUPS = List.of(
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_ABERRATION, Icons.CAMERA, 0xFF8A2BE2, EffectsClip.GROUP_ABERRATION),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_LENS, Icons.SPHERE, 0xFF20B2AA, EffectsClip.GROUP_LENS),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_GRADE, Icons.COLOR, 0xFFFFA500, EffectsClip.GROUP_GRADE),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_BLOOM, Icons.LIGHT, 0xFFFFE066, EffectsClip.GROUP_BLOOM),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_GRADIENT, Icons.COLOR, 0xFF2EB8B8, EffectsClip.GROUP_GRADIENT),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_VIGNETTE, Icons.MATERIAL, 0xFF708090, EffectsClip.GROUP_VIGNETTE),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_GRAIN, Icons.PARTICLE, 0xFFDAA520, EffectsClip.GROUP_GRAIN),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_VHS, Icons.CONSOLE, 0xFF9370DB, EffectsClip.GROUP_VHS),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_VINTAGE, Icons.FILM, 0xFFCD853F, EffectsClip.GROUP_VINTAGE),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_BLUR, Icons.REFRESH, 0xFF4682B4, EffectsClip.GROUP_BLUR),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_DOF, Icons.CAMERA, 0xFF5F9EA0, EffectsClip.GROUP_DOF),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_UNDERWATER, Icons.DROP, 0xFF0E7C9C, EffectsClip.GROUP_UNDERWATER),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_RAIN, Icons.DROP, 0xFF00CED1, EffectsClip.GROUP_RAIN),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_HEAT, Icons.SUN, 0xFFFF4500, EffectsClip.GROUP_HEAT),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_LIGHT_LEAK, Icons.LIGHT, 0xFFFFD700, EffectsClip.GROUP_LIGHT_LEAK),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_PIXELATE, Icons.BLOCK, 0xFF66CC66, EffectsClip.GROUP_PIXELATE),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_GLITCH, Icons.CONSOLE, 0xFFFF33AA, EffectsClip.GROUP_GLITCH),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_CRT, Icons.CAMERA, 0xFF44AA88, EffectsClip.GROUP_CRT),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_HALFTONE, Icons.PARTICLE, 0xFFEE8844, EffectsClip.GROUP_HALFTONE),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_SPEEDLINES, Icons.SHARD, 0xFF66CCFF, EffectsClip.GROUP_SPEEDLINES),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_COLOR, Icons.COLOR, 0xFFDC143C, EffectsClip.GROUP_COLOR),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_LETTERBOX, Icons.FILM, 0xFF2F4F4F, EffectsClip.GROUP_LETTERBOX),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_EYE, Icons.VISIBLE, 0xFFBA55D3, EffectsClip.GROUP_EYE),
        new EffectGroup(UIKeys.CAMERA_PANELS_EFFECTS_GROUP_IMPACT, Icons.SHARD, 0xFFFF2442, EffectsClip.GROUP_IMPACT)
    );

    private final Set<String> expandedGroupIds = new HashSet<>();

    private EffectsPropertyEditor properties;
    public UIKeyframeEditor keyframes;
    public UIButton edit;
    public UISection effectsSection;

    public UIEffectsClip(EffectsClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    public static void offerEffectsGroups(UIContext context, Set<String> existingCategories, Consumer<EffectGroup> callback)
    {
        List<Label<String>> list = new ArrayList<>();

        for (int i = 0; i < EFFECT_GROUPS.size(); i++)
        {
            EffectGroup group = EFFECT_GROUPS.get(i);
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
                if (index >= 0 && index < EFFECT_GROUPS.size())
                {
                    callback.accept(EFFECT_GROUPS.get(index));
                }
            }
            catch (Exception ignored)
            {}
        });

        panel.strings.list.sort();

        UIOverlay.addOverlay(context, panel, 0.9F, 0.5F);
    }

    public static void offerEffectsKeys(UIContext context, List<String> existing, Consumer<String> callback)
    {
        List<Label<String>> list = new ArrayList<>();

        /* Chromatic Aberration */
        if (!existing.contains(EffectsClip.ABERRATION_STRENGTH))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_ABERRATION_STRENGTH, EffectsClip.ABERRATION_STRENGTH));
        }
        if (!existing.contains(EffectsClip.ABERRATION_ANGLE))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_ABERRATION_ANGLE, EffectsClip.ABERRATION_ANGLE));
        }
        if (!existing.contains(EffectsClip.ABERRATION_DIRECTIONAL))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_ABERRATION_DIRECTIONAL, EffectsClip.ABERRATION_DIRECTIONAL));
        }
        if (!existing.contains(EffectsClip.ABERRATION_RADIUS))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_ABERRATION_RADIUS, EffectsClip.ABERRATION_RADIUS));
        }
        if (!existing.contains(EffectsClip.ABERRATION_HARDNESS))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_ABERRATION_HARDNESS, EffectsClip.ABERRATION_HARDNESS));
        }
        if (!existing.contains(EffectsClip.ABERRATION_BALANCE))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_ABERRATION_BALANCE, EffectsClip.ABERRATION_BALANCE));
        }
        if (!existing.contains(EffectsClip.ABERRATION_SPECTRUM))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_ABERRATION_SPECTRUM, EffectsClip.ABERRATION_SPECTRUM));
        }
        if (!existing.contains(EffectsClip.ABERRATION_GREEN))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_ABERRATION_GREEN, EffectsClip.ABERRATION_GREEN));
        }

        /* Lens Distortion / Fisheye */
        if (!existing.contains(EffectsClip.LENS_DISTORTION))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_LENS_DISTORTION, EffectsClip.LENS_DISTORTION));
        }
        if (!existing.contains(EffectsClip.LENS_RADIUS_X))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_LENS_RADIUS_X, EffectsClip.LENS_RADIUS_X));
        }
        if (!existing.contains(EffectsClip.LENS_RADIUS_Y))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_LENS_RADIUS_Y, EffectsClip.LENS_RADIUS_Y));
        }
        if (!existing.contains(EffectsClip.LENS_HARDNESS))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_LENS_HARDNESS, EffectsClip.LENS_HARDNESS));
        }
        if (!existing.contains(EffectsClip.LENS_SHARPEN))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_LENS_SHARPEN, EffectsClip.LENS_SHARPEN));
        }

        /* Color Grading */
        if (!existing.contains(EffectsClip.GRADE_EXPOSURE))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_GRADE_EXPOSURE, EffectsClip.GRADE_EXPOSURE));
        }
        if (!existing.contains(EffectsClip.GRADE_BRIGHTNESS))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_GRADE_BRIGHTNESS, EffectsClip.GRADE_BRIGHTNESS));
        }
        if (!existing.contains(EffectsClip.GRADE_CONTRAST))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_GRADE_CONTRAST, EffectsClip.GRADE_CONTRAST));
        }
        if (!existing.contains(EffectsClip.GRADE_SATURATION))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_GRADE_SATURATION, EffectsClip.GRADE_SATURATION));
        }
        if (!existing.contains(EffectsClip.GRADE_VIBRANCE))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_GRADE_VIBRANCE, EffectsClip.GRADE_VIBRANCE));
        }
        if (!existing.contains(EffectsClip.GRADE_HUE))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_GRADE_HUE, EffectsClip.GRADE_HUE));
        }
        if (!existing.contains(EffectsClip.GRADE_TEMPERATURE))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_GRADE_TEMPERATURE, EffectsClip.GRADE_TEMPERATURE));
        }
        if (!existing.contains(EffectsClip.GRADE_TINT))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_GRADE_TINT, EffectsClip.GRADE_TINT));
        }
        if (!existing.contains(EffectsClip.GRADE_LEVELS_BLACK))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_GRADE_LEVELS_BLACK, EffectsClip.GRADE_LEVELS_BLACK));
        }
        if (!existing.contains(EffectsClip.GRADE_LEVELS_WHITE))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_GRADE_LEVELS_WHITE, EffectsClip.GRADE_LEVELS_WHITE));
        }
        if (!existing.contains(EffectsClip.GRADE_LEVELS_GAMMA))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_GRADE_LEVELS_GAMMA, EffectsClip.GRADE_LEVELS_GAMMA));
        }
        if (!existing.contains(EffectsClip.GRADE_LIFT))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_GRADE_LIFT, EffectsClip.GRADE_LIFT));
        }
        if (!existing.contains(EffectsClip.GRADE_GAMMA))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_GRADE_GAMMA, EffectsClip.GRADE_GAMMA));
        }
        if (!existing.contains(EffectsClip.GRADE_GAIN))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_GRADE_GAIN, EffectsClip.GRADE_GAIN));
        }

        /* Bloom */
        if (!existing.contains(EffectsClip.BLOOM_STRENGTH))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_BLOOM_STRENGTH, EffectsClip.BLOOM_STRENGTH));
        }
        if (!existing.contains(EffectsClip.BLOOM_THRESHOLD))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_BLOOM_THRESHOLD, EffectsClip.BLOOM_THRESHOLD));
        }
        if (!existing.contains(EffectsClip.BLOOM_RADIUS))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_BLOOM_RADIUS, EffectsClip.BLOOM_RADIUS));
        }

        /* Gradient / Colorize */
        if (!existing.contains(EffectsClip.GRADIENT_STRENGTH))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_GRADIENT_STRENGTH, EffectsClip.GRADIENT_STRENGTH));
        }
        if (!existing.contains(EffectsClip.GRADIENT_COLOR_A))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_GRADIENT_COLOR_A, EffectsClip.GRADIENT_COLOR_A));
        }
        if (!existing.contains(EffectsClip.GRADIENT_COLOR_B))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_GRADIENT_COLOR_B, EffectsClip.GRADIENT_COLOR_B));
        }
        if (!existing.contains(EffectsClip.GRADIENT_ANGLE))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_GRADIENT_ANGLE, EffectsClip.GRADIENT_ANGLE));
        }

        /* Vignette */
        if (!existing.contains(EffectsClip.VIGNETTE_STRENGTH))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_VIGNETTE_STRENGTH, EffectsClip.VIGNETTE_STRENGTH));
        }
        if (!existing.contains(EffectsClip.VIGNETTE_SMOOTHNESS))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_VIGNETTE_SMOOTHNESS, EffectsClip.VIGNETTE_SMOOTHNESS));
        }
        if (!existing.contains(EffectsClip.VIGNETTE_COLOR))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_VIGNETTE_COLOR, EffectsClip.VIGNETTE_COLOR));
        }

        /* Film Grain */
        if (!existing.contains(EffectsClip.GRAIN_STRENGTH))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_GRAIN_STRENGTH, EffectsClip.GRAIN_STRENGTH));
        }
        if (!existing.contains(EffectsClip.GRAIN_SIZE))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_GRAIN_SIZE, EffectsClip.GRAIN_SIZE));
        }

        /* VHS & Vintage */
        if (!existing.contains(EffectsClip.VHS_STRENGTH))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_VHS_STRENGTH, EffectsClip.VHS_STRENGTH));
        }
        if (!existing.contains(EffectsClip.VINTAGE_STRENGTH))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_VINTAGE_STRENGTH, EffectsClip.VINTAGE_STRENGTH));
        }
        if (!existing.contains(EffectsClip.VINTAGE_DUST))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_VINTAGE_DUST, EffectsClip.VINTAGE_DUST));
        }

        /* Blur, DoF, Underwater, Rain, Heat & Light Leak */
        if (!existing.contains(EffectsClip.BLUR_STRENGTH))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_BLUR_STRENGTH, EffectsClip.BLUR_STRENGTH));
        }
        if (!existing.contains(EffectsClip.BLUR_RADIAL))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_BLUR_RADIAL, EffectsClip.BLUR_RADIAL));
        }
        if (!existing.contains(EffectsClip.DOF_STRENGTH))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_DOF_STRENGTH, EffectsClip.DOF_STRENGTH));
        }
        if (!existing.contains(EffectsClip.DOF_FOCUS_DISTANCE))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_DOF_FOCUS_DISTANCE, EffectsClip.DOF_FOCUS_DISTANCE));
        }
        if (!existing.contains(EffectsClip.DOF_FOCUS_RANGE))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_DOF_FOCUS_RANGE, EffectsClip.DOF_FOCUS_RANGE));
        }
        if (!existing.contains(EffectsClip.DOF_AUTOFOCUS))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_DOF_AUTOFOCUS, EffectsClip.DOF_AUTOFOCUS));
        }
        if (!existing.contains(EffectsClip.UNDERWATER_STRENGTH))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_UNDERWATER_STRENGTH, EffectsClip.UNDERWATER_STRENGTH));
        }
        if (!existing.contains(EffectsClip.UNDERWATER_DISTORTION))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_UNDERWATER_DISTORTION, EffectsClip.UNDERWATER_DISTORTION));
        }
        if (!existing.contains(EffectsClip.UNDERWATER_CAUSTICS))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_UNDERWATER_CAUSTICS, EffectsClip.UNDERWATER_CAUSTICS));
        }
        if (!existing.contains(EffectsClip.UNDERWATER_FOG))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_UNDERWATER_FOG, EffectsClip.UNDERWATER_FOG));
        }
        if (!existing.contains(EffectsClip.UNDERWATER_COLOR))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_UNDERWATER_COLOR, EffectsClip.UNDERWATER_COLOR));
        }
        if (!existing.contains(EffectsClip.RAIN_STRENGTH))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_RAIN_STRENGTH, EffectsClip.RAIN_STRENGTH));
        }
        if (!existing.contains(EffectsClip.HEAT_STRENGTH))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_HEAT_STRENGTH, EffectsClip.HEAT_STRENGTH));
        }
        if (!existing.contains(EffectsClip.HEAT_SPEED))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_HEAT_SPEED, EffectsClip.HEAT_SPEED));
        }
        if (!existing.contains(EffectsClip.HEAT_SCALE))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_HEAT_SCALE, EffectsClip.HEAT_SCALE));
        }
        if (!existing.contains(EffectsClip.LIGHT_LEAK_STRENGTH))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_LIGHT_LEAK_STRENGTH, EffectsClip.LIGHT_LEAK_STRENGTH));
        }

        /* Stylized: Pixelate, Glitch, CRT, Halftone & Speedlines */
        if (!existing.contains(EffectsClip.PIXELATE_STRENGTH))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_PIXELATE_STRENGTH, EffectsClip.PIXELATE_STRENGTH));
        }
        if (!existing.contains(EffectsClip.PIXELATE_SIZE))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_PIXELATE_SIZE, EffectsClip.PIXELATE_SIZE));
        }
        if (!existing.contains(EffectsClip.PIXELATE_COLORS))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_PIXELATE_COLORS, EffectsClip.PIXELATE_COLORS));
        }
        if (!existing.contains(EffectsClip.PIXELATE_DITHER))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_PIXELATE_DITHER, EffectsClip.PIXELATE_DITHER));
        }
        if (!existing.contains(EffectsClip.GLITCH_STRENGTH))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_GLITCH_STRENGTH, EffectsClip.GLITCH_STRENGTH));
        }
        if (!existing.contains(EffectsClip.GLITCH_BLOCKS))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_GLITCH_BLOCKS, EffectsClip.GLITCH_BLOCKS));
        }
        if (!existing.contains(EffectsClip.GLITCH_SPEED))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_GLITCH_SPEED, EffectsClip.GLITCH_SPEED));
        }
        if (!existing.contains(EffectsClip.CRT_STRENGTH))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_CRT_STRENGTH, EffectsClip.CRT_STRENGTH));
        }
        if (!existing.contains(EffectsClip.CRT_CURVATURE))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_CRT_CURVATURE, EffectsClip.CRT_CURVATURE));
        }
        if (!existing.contains(EffectsClip.CRT_SCANLINES))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_CRT_SCANLINES, EffectsClip.CRT_SCANLINES));
        }
        if (!existing.contains(EffectsClip.HALFTONE_STRENGTH))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_HALFTONE_STRENGTH, EffectsClip.HALFTONE_STRENGTH));
        }
        if (!existing.contains(EffectsClip.HALFTONE_SCALE))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_HALFTONE_SCALE, EffectsClip.HALFTONE_SCALE));
        }
        if (!existing.contains(EffectsClip.HALFTONE_ANGLE))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_HALFTONE_ANGLE, EffectsClip.HALFTONE_ANGLE));
        }
        if (!existing.contains(EffectsClip.SPEEDLINES_STRENGTH))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_SPEEDLINES_STRENGTH, EffectsClip.SPEEDLINES_STRENGTH));
        }
        if (!existing.contains(EffectsClip.SPEEDLINES_DENSITY))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_SPEEDLINES_DENSITY, EffectsClip.SPEEDLINES_DENSITY));
        }
        if (!existing.contains(EffectsClip.SPEEDLINES_RADIUS))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_SPEEDLINES_RADIUS, EffectsClip.SPEEDLINES_RADIUS));
        }
        if (!existing.contains(EffectsClip.SPEEDLINES_SPEED))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_SPEEDLINES_SPEED, EffectsClip.SPEEDLINES_SPEED));
        }
        if (!existing.contains(EffectsClip.SPEEDLINES_COLOR))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_SPEEDLINES_COLOR, EffectsClip.SPEEDLINES_COLOR));
        }

        /* Color Tint */
        if (!existing.contains(EffectsClip.COLOR_TINT))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_COLOR_TINT, EffectsClip.COLOR_TINT));
        }
        if (!existing.contains(EffectsClip.COLOR_OPACITY))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_COLOR_OPACITY, EffectsClip.COLOR_OPACITY));
        }

        /* Letterbox */
        if (!existing.contains(EffectsClip.LETTERBOX_SIZE))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_LETTERBOX_SIZE, EffectsClip.LETTERBOX_SIZE));
        }
        if (!existing.contains(EffectsClip.LETTERBOX_COLOR))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_LETTERBOX_COLOR, EffectsClip.LETTERBOX_COLOR));
        }
        if (!existing.contains(EffectsClip.LETTERBOX_ROTATION))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_LETTERBOX_ROTATION, EffectsClip.LETTERBOX_ROTATION));
        }
        if (!existing.contains(EffectsClip.LETTERBOX_ZOOM))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_LETTERBOX_ZOOM, EffectsClip.LETTERBOX_ZOOM));
        }
        if (!existing.contains(EffectsClip.LETTERBOX_OFFSET_X))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_LETTERBOX_OFFSET_X, EffectsClip.LETTERBOX_OFFSET_X));
        }
        if (!existing.contains(EffectsClip.LETTERBOX_OFFSET_Y))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_LETTERBOX_OFFSET_Y, EffectsClip.LETTERBOX_OFFSET_Y));
        }

        /* Eye Mask */
        if (!existing.contains(EffectsClip.EYE_SIZE))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_EYE_SIZE, EffectsClip.EYE_SIZE));
        }
        if (!existing.contains(EffectsClip.EYE_WIDTH))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_EYE_WIDTH, EffectsClip.EYE_WIDTH));
        }
        if (!existing.contains(EffectsClip.EYE_SMOOTHNESS))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_EYE_SMOOTHNESS, EffectsClip.EYE_SMOOTHNESS));
        }
        if (!existing.contains(EffectsClip.EYE_COLOR))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_EYE_COLOR, EffectsClip.EYE_COLOR));
        }
        if (!existing.contains(EffectsClip.EYE_ROTATION))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_EYE_ROTATION, EffectsClip.EYE_ROTATION));
        }
        if (!existing.contains(EffectsClip.EYE_ZOOM))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_EYE_ZOOM, EffectsClip.EYE_ZOOM));
        }
        if (!existing.contains(EffectsClip.EYE_OFFSET_X))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_EYE_OFFSET_X, EffectsClip.EYE_OFFSET_X));
        }
        if (!existing.contains(EffectsClip.EYE_OFFSET_Y))
        {
            list.add(new Label<>(UIKeys.CAMERA_PANELS_EFFECTS_EYE_OFFSET_Y, EffectsClip.EYE_OFFSET_Y));
        }

        /* Impact Frame */
        for (String id : EffectsClip.GROUP_IMPACT)
        {
            if (!existing.contains(id))
            {
                list.add(new Label<>(getTrackTitle(id), id));
            }
        }

        UILabelListOverlayPanel panel = new UILabelListOverlayPanel(UIKeys.CAMERA_PANELS_PICK_KEY, list, callback);

        panel.strings.list.sort();

        UIOverlay.addOverlay(context, panel, 0.9F, 0.5F);
    }

    public static IKey getTrackTitle(String channelId)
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

            /* Color Grading */
            case EffectsClip.GRADE_EXPOSURE -> UIKeys.CAMERA_PANELS_EFFECTS_GRADE_EXPOSURE;
            case EffectsClip.GRADE_BRIGHTNESS -> UIKeys.CAMERA_PANELS_EFFECTS_GRADE_BRIGHTNESS;
            case EffectsClip.GRADE_CONTRAST -> UIKeys.CAMERA_PANELS_EFFECTS_GRADE_CONTRAST;
            case EffectsClip.GRADE_SATURATION -> UIKeys.CAMERA_PANELS_EFFECTS_GRADE_SATURATION;
            case EffectsClip.GRADE_VIBRANCE -> UIKeys.CAMERA_PANELS_EFFECTS_GRADE_VIBRANCE;
            case EffectsClip.GRADE_HUE -> UIKeys.CAMERA_PANELS_EFFECTS_GRADE_HUE;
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

            /* Blur, DoF, Underwater, Rain, Heat & Light Leak */
            case EffectsClip.BLUR_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_BLUR_STRENGTH;
            case EffectsClip.BLUR_RADIAL -> UIKeys.CAMERA_PANELS_EFFECTS_BLUR_RADIAL;
            case EffectsClip.DOF_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_DOF_STRENGTH;
            case EffectsClip.DOF_FOCUS_DISTANCE -> UIKeys.CAMERA_PANELS_EFFECTS_DOF_FOCUS_DISTANCE;
            case EffectsClip.DOF_FOCUS_RANGE -> UIKeys.CAMERA_PANELS_EFFECTS_DOF_FOCUS_RANGE;
            case EffectsClip.DOF_AUTOFOCUS -> UIKeys.CAMERA_PANELS_EFFECTS_DOF_AUTOFOCUS;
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
            case EffectsClip.SPEEDLINES_STRENGTH -> UIKeys.CAMERA_PANELS_EFFECTS_SPEEDLINES_STRENGTH;
            case EffectsClip.SPEEDLINES_DENSITY -> UIKeys.CAMERA_PANELS_EFFECTS_SPEEDLINES_DENSITY;
            case EffectsClip.SPEEDLINES_RADIUS -> UIKeys.CAMERA_PANELS_EFFECTS_SPEEDLINES_RADIUS;
            case EffectsClip.SPEEDLINES_SPEED -> UIKeys.CAMERA_PANELS_EFFECTS_SPEEDLINES_SPEED;
            case EffectsClip.SPEEDLINES_COLOR -> UIKeys.CAMERA_PANELS_EFFECTS_SPEEDLINES_COLOR;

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

    public static Icon getTrackIcon(String channelId)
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
            case "dof" -> Icons.CAMERA;
            case "underwater" -> Icons.DROP;
            case "rain" -> Icons.DROP;
            case "heat" -> Icons.SUN;
            case "light_leak" -> Icons.LIGHT;
            case "pixelate" -> Icons.BLOCK;
            case "glitch" -> Icons.CONSOLE;
            case "crt" -> Icons.CAMERA;
            case "halftone" -> Icons.PARTICLE;
            case "speedlines" -> Icons.SHARD;
            case "color" -> Icons.COLOR;
            case "letterbox" -> Icons.FILM;
            case "eye" -> Icons.VISIBLE;
            case "impact" -> Icons.SHARD;
            default -> Icons.GRAPH;
        };
    }

    public static int getTrackColor(String channelId)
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
            case "dof" -> 0xFF5F9EA0;
            case "underwater" -> 0xFF0E7C9C;
            case "rain" -> 0xFF00CED1;
            case "heat" -> 0xFFFF4500;
            case "light_leak" -> 0xFFFFD700;
            case "pixelate" -> 0xFF66CC66;
            case "glitch" -> 0xFFFF33AA;
            case "crt" -> 0xFF44AA88;
            case "halftone" -> 0xFFEE8844;
            case "speedlines" -> 0xFF66CCFF;
            case "color" -> 0xFFDC143C;
            case "letterbox" -> 0xFF2F4F4F;
            case "eye" -> 0xFFBA55D3;
            case "impact" -> 0xFFFF2442;
            default -> channelId.hashCode() & Colors.RGB;
        };
    }

    @Override
    protected void registerUI()
    {
        super.registerUI();
        this.properties = new EffectsPropertyEditor(this.clip, this.editor, this::fillData);

        this.keyframes = new UIKeyframeEditor((consumer) -> new UIFilmKeyframes(this.editor, consumer));
        this.keyframes.view.backgroundRenderer((context) ->
        {
            UIReplaysEditor.renderBackground(context, this.keyframes.view, (Clips) this.clip.getParent(), this.clip.tick.get());
        });
        this.keyframes.view.duration(() -> this.clip.duration.get());
        this.keyframes.setUndoId("effects_keyframes");

        this.keyframes.view.context((menu) ->
        {
            menu.action(Icons.ADD, UIKeys.CAMERA_PANELS_EFFECTS_ADD_GROUP, () ->
            {
                Set<String> existingCategories = new HashSet<>();

                for (KeyframeChannel<?> channel : this.clip.channels.getAllKeyframeChannels())
                {
                    existingCategories.add(EffectsClip.getChannelCategory(channel.getId()));
                }

                offerEffectsGroups(this.getContext(), existingCategories, (group) ->
                {
                    for (String channelId : group.channels)
                    {
                        if (this.clip.channels.get(channelId) == null)
                        {
                            if (EffectsClip.isColorChannelId(channelId))
                            {
                                this.clip.channels.addChannel(channelId, KeyframeFactories.COLOR);
                            }
                            else
                            {
                                this.clip.channels.addChannel(channelId, KeyframeFactories.DOUBLE);
                            }
                        }
                    }

                    this.fillData();
                });
            }).order(-4);

            menu.action(Icons.MORE, UIKeys.CAMERA_PANELS_EFFECTS_ADD_CHANNEL, () ->
            {
                List<String> existing = new ArrayList<>();

                for (KeyframeChannel<?> channel : this.clip.channels.getAllKeyframeChannels())
                {
                    existing.add(channel.getId());
                }

                offerEffectsKeys(this.getContext(), existing, (s) ->
                {
                    if (EffectsClip.isColorChannelId(s))
                    {
                        this.clip.channels.addChannel(s, KeyframeFactories.COLOR);
                    }
                    else
                    {
                        this.clip.channels.addChannel(s, KeyframeFactories.DOUBLE);
                    }

                    this.fillData();
                });
            }).order(-3);

            int mouseY = this.getContext().mouseY;
            UIKeyframeSheet sheet = this.keyframes.view.getDopeSheet().getSheet(mouseY);

            if (sheet == null)
            {
                UIKeyframeGroup group = this.keyframes.view.getDopeSheet().getGroup(mouseY);

                if (group != null)
                {
                    sheet = this.findFirstSheet(group);
                }
            }

            if (sheet != null)
            {
                UIKeyframeSheet targetSheet = sheet;

                menu.action(Icons.REMOVE, UIKeys.CAMERA_PANELS_EFFECTS_REMOVE, Colors.RED, () ->
                {
                    this.removeEffectCategory(targetSheet);
                });
            }
        });

        this.edit = new UIButton(UIKeys.CAMERA_PANELS_EDIT_KEYFRAMES, (b) ->
        {
            this.properties.animate();
            this.editor.embedView(this.keyframes);
            this.keyframes.view.resetView();
            this.keyframes.view.getGraph().clearSelection();
        });
        this.edit.keys().register(Keys.FORMS_EDIT, () -> this.edit.clickItself());
    }

    private UIKeyframeSheet findFirstSheet(UIKeyframeGroup group)
    {
        for (UIKeyframeElement child : group.children)
        {
            if (child instanceof UIKeyframeSheet childSheet)
            {
                return childSheet;
            }
            if (child instanceof UIKeyframeGroup childGroup)
            {
                UIKeyframeSheet nested = this.findFirstSheet(childGroup);

                if (nested != null)
                {
                    return nested;
                }
            }
        }

        return null;
    }

    private void removeEffectCategory(UIKeyframeSheet sheet)
    {
        String category = EffectsClip.getChannelCategory(sheet.channel.getId());

        if ("other".equals(category))
        {
            this.clip.channels.removeChannel(sheet.channel);
            this.fillData();

            return;
        }

        BaseValue.edit(this.clip, (clip) ->
        {
            for (KeyframeChannel<?> channel : new ArrayList<>(clip.channels.getAllKeyframeChannels()))
            {
                if (category.equals(EffectsClip.getChannelCategory(channel.getId())))
                {
                    clip.channels.removeChannel(channel);
                }
            }

            for (KeyframeChannel<?> channel : new ArrayList<>(clip.staticValues.getAllKeyframeChannels()))
            {
                if (category.equals(EffectsClip.getChannelCategory(channel.getId())))
                {
                    clip.staticValues.removeChannel(channel);
                }
            }
        });

        this.fillData();
    }

    private UIKeyframeSheet createKeyframeSheet(KeyframeChannel<?> channel, boolean separator)
    {
        int color = getTrackColor(channel.getId());
        Icon icon = getTrackIcon(channel.getId());
        IKey title = getTrackTitle(channel.getId());

        UIKeyframeSheet sheet = new UIKeyframeSheet(channel.getId(), title, color, separator, channel, null);

        sheet.icon(icon);

        return sheet;
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.effectsSection = new UISection(UIKeys.CAMERA_PANELS_KEYFRAMES, this.edit);
        this.panels.add(this.effectsSection);
        for (UISection section : this.properties.sections)
        {
            this.panels.add(section);
        }
    }

    @Override
    public void fillData()
    {
        super.fillData();
        this.properties.fill();

        if (this.keyframes.view.getDopeSheet() != null)
        {
            Set<String> currentExpanded = this.keyframes.view.getDopeSheet().getExpandedPoseTabIds();

            if (!currentExpanded.isEmpty())
            {
                this.expandedGroupIds.addAll(currentExpanded);
            }
        }

        this.keyframes.view.removeAllSheets();

        Map<String, List<KeyframeChannel<?>>> channelsByCategory = new LinkedHashMap<>();

        for (KeyframeChannel<?> channel : this.clip.channels.getAllKeyframeChannels())
        {
            String category = EffectsClip.getChannelCategory(channel.getId());

            channelsByCategory.computeIfAbsent(category, (k) -> new ArrayList<>()).add(channel);
        }

        List<String> categories = new ArrayList<>(channelsByCategory.keySet());

        categories.sort((a, b) -> Integer.compare(EffectsClip.getCategoryOrderIndex(a), EffectsClip.getCategoryOrderIndex(b)));

        List<UIKeyframeSheet> allSheets = new ArrayList<>();
        Map<UIKeyframeSheet, List<UIKeyframeSheet>> poseTabs = new HashMap<>();
        Map<UIKeyframeSheet, TreeGuides.Meta> poseTabMetas = new HashMap<>();
        String lastCategory = null;

        for (String category : categories)
        {
            List<KeyframeChannel<?>> catChannels = channelsByCategory.get(category);

            catChannels.sort((a, b) -> Integer.compare(EffectsClip.getChannelOrderIndex(a.getId()), EffectsClip.getChannelOrderIndex(b.getId())));

            if (catChannels.isEmpty())
            {
                continue;
            }

            boolean separator = lastCategory != null && !lastCategory.equals(category);
            lastCategory = category;

            KeyframeChannel<?> primary = catChannels.get(0);
            boolean hasSubcategories = EffectsClip.getChannelSubcategory(primary.getId()) != null;

            if (hasSubcategories)
            {
                for (int i = 0; i < catChannels.size(); i++)
                {
                    allSheets.add(this.createKeyframeSheet(catChannels.get(i), i == 0 && separator));
                }

                continue;
            }

            UIKeyframeSheet primarySheet = this.createKeyframeSheet(primary, separator);

            allSheets.add(primarySheet);

            if (catChannels.size() > 1)
            {
                List<UIKeyframeSheet> childSheets = new ArrayList<>();

                for (int i = 1; i < catChannels.size(); i++)
                {
                    KeyframeChannel<?> childChannel = catChannels.get(i);
                    UIKeyframeSheet childSheet = this.createKeyframeSheet(childChannel, false);

                    childSheets.add(childSheet);
                    poseTabMetas.put(childSheet, new TreeGuides.Meta(1, 0, i == catChannels.size() - 1));
                }

                poseTabs.put(primarySheet, childSheets);
                allSheets.addAll(childSheets);
            }
        }

        for (UIKeyframeSheet sheet : allSheets)
        {
            this.keyframes.view.addSheet(sheet);
        }

        this.keyframes.view.organizeTracks();
        this.keyframes.view.getDopeSheet().configurePoseTabs(poseTabs, poseTabMetas, this.expandedGroupIds);
    }

    @Override
    public void applyUndoData(MapType data)
    {
        if (data.getString("embed").equals("effects"))
        {
            this.editor.embedView(this.keyframes);
            this.keyframes.view.resetView();
        }

        super.applyUndoData(data);
    }

    @Override
    public void collectUndoData(MapType data)
    {
        if (this.keyframes.hasParent())
        {
            data.putString("embed", "effects");
        }

        super.collectUndoData(data);
    }

    @Override
    public UIKeyframeEditor getKeyframeEmbedEditor()
    {
        return this.keyframes;
    }
}
