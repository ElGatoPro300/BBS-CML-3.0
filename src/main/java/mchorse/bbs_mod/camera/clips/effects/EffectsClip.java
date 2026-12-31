package mchorse.bbs_mod.camera.clips.effects;

import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.values.ValueChannels;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.modifiers.runtime.ModifierClipOverlay;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.joml.Matrices;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class EffectsClip extends CameraClip
{
    /* Chromatic Aberration */
    public static final String ABERRATION_STRENGTH = "aberration.strength";
    public static final String ABERRATION_ANGLE = "aberration.angle";
    public static final String ABERRATION_DIRECTIONAL = "aberration.directional";
    public static final String ABERRATION_RADIUS = "aberration.radius";
    public static final String ABERRATION_HARDNESS = "aberration.hardness";
    public static final String ABERRATION_BALANCE = "aberration.balance";
    public static final String ABERRATION_SPECTRUM = "aberration.spectrum";
    public static final String ABERRATION_GREEN = "aberration.green";

    /* Lens Distortion / Fisheye */
    public static final String LENS_DISTORTION = "lens.distortion";
    public static final String LENS_RADIUS_X = "lens.radius_x";
    public static final String LENS_RADIUS_Y = "lens.radius_y";
    public static final String LENS_HARDNESS = "lens.hardness";
    public static final String LENS_SHARPEN = "lens.sharpen";
    public static final String LENS_DISTANCE_FACTOR = "lens.distance_factor";

    /* Color Grading */
    public static final String GRADE_EXPOSURE = "grade.exposure";
    public static final String GRADE_BRIGHTNESS = "grade.brightness";
    public static final String GRADE_CONTRAST = "grade.contrast";
    public static final String GRADE_SATURATION = "grade.saturation";
    public static final String GRADE_VIBRANCE = "grade.vibrance";
    public static final String GRADE_HUE = "grade.hue";
    public static final String GRADE_INVERT = "grade.invert";
    public static final String GRADE_FILM = "grade.film";
    public static final String GRADE_FILM_CURVE = "grade.film_curve";
    public static final String GRADE_TEMPERATURE = "grade.temperature";
    public static final String GRADE_TINT = "grade.tint";
    public static final String GRADE_LEVELS_BLACK = "grade.levels_black";
    public static final String GRADE_LEVELS_WHITE = "grade.levels_white";
    public static final String GRADE_LEVELS_GAMMA = "grade.levels_gamma";
    public static final String GRADE_LIFT = "grade.lift";
    public static final String GRADE_GAMMA = "grade.gamma";
    public static final String GRADE_GAIN = "grade.gain";

    /* Vignette */
    public static final String VIGNETTE_STRENGTH = "vignette.strength";
    public static final String VIGNETTE_SMOOTHNESS = "vignette.smoothness";
    public static final String VIGNETTE_COLOR = "vignette.color";

    /* Film Grain */
    public static final String GRAIN_STRENGTH = "grain.strength";
    public static final String GRAIN_SIZE = "grain.size";

    /* VHS & Vintage */
    public static final String VHS_STRENGTH = "vhs.strength";
    public static final String VINTAGE_STRENGTH = "vintage.strength";
    public static final String VINTAGE_DUST = "vintage.dust";

    /* Blur, Rain, Heat & Light Leak */
    public static final String BLUR_STRENGTH = "blur.strength";
    public static final String BLUR_RADIAL = "blur.radial";
    public static final String RAIN_STRENGTH = "rain.strength";
    public static final String HEAT_STRENGTH = "heat.strength";
    public static final String HEAT_SPEED = "heat.speed";
    public static final String HEAT_SCALE = "heat.scale";
    public static final String LIGHT_LEAK_STRENGTH = "light_leak.strength";

    /* Depth of field, as a real lens, with real distances */
    public static final String FOCUS_STRENGTH = "focus.strength";
    public static final String FOCUS_DISTANCE = "focus.distance";
    public static final String FOCUS_FSTOP = "focus.fstop";
    public static final String FOCUS_SHARP = "focus.sharp";
    public static final String FOCUS_SENSOR = "focus.sensor";
    public static final String FOCUS_AUTOFOCUS = "focus.autofocus";

    /* Where the actor in focus is, only while a clip is applied */
    public static final String FOCUS_TARGET_X = "focus.target_x";
    public static final String FOCUS_TARGET_Y = "focus.target_y";
    public static final String FOCUS_TARGET_Z = "focus.target_z";

    /* Underwater */
    public static final String UNDERWATER_STRENGTH = "underwater.strength";
    public static final String UNDERWATER_DISTORTION = "underwater.distortion";
    public static final String UNDERWATER_CAUSTICS = "underwater.caustics";
    public static final String UNDERWATER_FOG = "underwater.fog";
    public static final String UNDERWATER_COLOR = "underwater.color";

    /* Bloom */
    public static final String BLOOM_STRENGTH = "bloom.strength";
    public static final String BLOOM_THRESHOLD = "bloom.threshold";
    public static final String BLOOM_RADIUS = "bloom.radius";
    /* A picture over the lens that shines with the same light */
    public static final String BLOOM_DIRT = "bloom.dirt";
    public static final String BLOOM_DIRT_SIZE = "bloom.dirt_size";
    public static final String BLOOM_DIRT_COLOR = "bloom.dirt_color";

    /* Gradient / Colorize */
    public static final String GRADIENT_STRENGTH = "gradient.strength";
    public static final String GRADIENT_COLOR_A = "gradient.color_a";
    public static final String GRADIENT_COLOR_B = "gradient.color_b";
    public static final String GRADIENT_ANGLE = "gradient.angle";

    /* Pixelate / Retro */
    public static final String PIXELATE_STRENGTH = "pixelate.strength";
    public static final String PIXELATE_SIZE = "pixelate.size";
    public static final String PIXELATE_COLORS = "pixelate.colors";
    public static final String PIXELATE_DITHER = "pixelate.dither";

    /* Digital Glitch */
    public static final String GLITCH_STRENGTH = "glitch.strength";
    public static final String GLITCH_BLOCKS = "glitch.blocks";
    public static final String GLITCH_SPEED = "glitch.speed";

    /* Anime Speedlines */
    public static final String SPEEDLINES_STRENGTH = "speedlines.strength";
    public static final String SPEEDLINES_DENSITY = "speedlines.density";
    public static final String SPEEDLINES_RADIUS = "speedlines.radius";
    public static final String SPEEDLINES_SPEED = "speedlines.speed";
    public static final String SPEEDLINES_COLOR = "speedlines.color";

    /* CRT Monitor */
    public static final String CRT_STRENGTH = "crt.strength";
    public static final String CRT_CURVATURE = "crt.curvature";
    public static final String CRT_SCANLINES = "crt.scanlines";

    /* Comic Halftone (with Spider-Verse Depth Mode) */
    public static final String HALFTONE_STRENGTH = "halftone.strength";
    public static final String HALFTONE_SCALE = "halftone.scale";
    public static final String HALFTONE_ANGLE = "halftone.angle";
    public static final String HALFTONE_HATCHING = "halftone.hatching";
    public static final String HALFTONE_DEPTH = "halftone.depth";
    public static final String HALFTONE_FOCUS_DISTANCE = "halftone.focus_distance";
    public static final String HALFTONE_FOCUS_RANGE = "halftone.focus_range";
    public static final String HALFTONE_AUTOFOCUS = "halftone.autofocus";
    public static final String HALFTONE_CMYK_SHIFT = "halftone.cmyk_shift";

    /* Color Tint Overlay */
    public static final String COLOR_TINT = "color.tint";
    public static final String COLOR_OPACITY = "color.opacity";

    /* Letterbox */
    public static final String LETTERBOX_SIZE = "letterbox.size";
    public static final String LETTERBOX_COLOR = "letterbox.color";
    public static final String LETTERBOX_ROTATION = "letterbox.rotation";
    public static final String LETTERBOX_ZOOM = "letterbox.zoom";
    public static final String LETTERBOX_OFFSET_X = "letterbox.offset_x";
    public static final String LETTERBOX_OFFSET_Y = "letterbox.offset_y";

    /* Eye Mask */
    public static final String EYE_SIZE = "eye.size";
    public static final String EYE_WIDTH = "eye.width";
    public static final String EYE_SMOOTHNESS = "eye.smoothness";
    public static final String EYE_COLOR = "eye.color";
    public static final String EYE_ROTATION = "eye.rotation";
    public static final String EYE_ZOOM = "eye.zoom";
    public static final String EYE_OFFSET_X = "eye.offset_x";
    public static final String EYE_OFFSET_Y = "eye.offset_y";

    /* Impact Frame */
    public static final String IMPACT_STRENGTH = "impact.strength";
    public static final String IMPACT_THRESHOLD = "impact.threshold";
    public static final String IMPACT_CONTRAST = "impact.contrast";
    public static final String IMPACT_EDGE_STRENGTH = "impact.edge_strength";
    public static final String IMPACT_EDGE_THICKNESS = "impact.edge_thickness";
    public static final String IMPACT_CENTER_X = "impact.center_x";
    public static final String IMPACT_CENTER_Y = "impact.center_y";
    public static final String IMPACT_BLAST_RADIUS = "impact.blast_radius";
    public static final String IMPACT_RAYS_STRENGTH = "impact.rays_strength";
    public static final String IMPACT_RAYS_DENSITY = "impact.rays_density";
    public static final String IMPACT_SMEAR_STRENGTH = "impact.smear_strength";
    public static final String IMPACT_LIGHTNING_STRENGTH = "impact.lightning_strength";
    public static final String IMPACT_SLASH_STRENGTH = "impact.slash_strength";
    public static final String IMPACT_SLASH_ANGLE = "impact.slash_angle";
    public static final String IMPACT_SLASH_WIDTH = "impact.slash_width";
    public static final String IMPACT_DEPTH_SPLIT = "impact.depth_split";
    public static final String IMPACT_DEPTH_CUTOFF = "impact.depth_cutoff";
    public static final String IMPACT_CORE_GLOW = "impact.core_glow";
    public static final String IMPACT_INVERT = "impact.invert";
    public static final String IMPACT_DARK_COLOR = "impact.dark_color";
    public static final String IMPACT_LIGHT_COLOR = "impact.light_color";
    public static final String IMPACT_CORE_COLOR = "impact.core_color";

    /* Swirl */
    public static final String SWIRL_STRENGTH = "swirl.strength";
    public static final String SWIRL_ANGLE = "swirl.angle";
    public static final String SWIRL_RADIUS = "swirl.radius";

    /* Cartoon */
    public static final String CARTOON_STRENGTH = "cartoon.strength";
    public static final String CARTOON_RADIUS = "cartoon.radius";
    public static final String CARTOON_LEVELS = "cartoon.levels";
    public static final String CARTOON_BRIGHTNESS = "cartoon.brightness";
    public static final String CARTOON_CONTRAST = "cartoon.contrast";
    public static final String CARTOON_EDGES = "cartoon.edges";
    public static final String CARTOON_DOTS = "cartoon.dots";
    public static final String CARTOON_DOT_SIZE = "cartoon.dot_size";
    public static final String CARTOON_DOT_SOFTNESS = "cartoon.dot_softness";

    /* Outline of the shapes */
    public static final String OUTLINE_STRENGTH = "outline.strength";
    public static final String OUTLINE_COLOR = "outline.color";
    public static final String OUTLINE_RADIUS = "outline.radius";
    public static final String OUTLINE_DEPTH = "outline.depth";
    public static final String OUTLINE_DEPTH_FADE = "outline.depth_fade";
    public static final String OUTLINE_NORMAL = "outline.normal";
    public static final String OUTLINE_NORMAL_THRESHOLD = "outline.normal_threshold";
    public static final String OUTLINE_NORMAL_FADE = "outline.normal_fade";
    public static final String OUTLINE_BLEND = "outline.blend";

    /* Pixel Sorting */
    public static final String SORT_STRENGTH = "sort.strength";
    public static final String SORT_LENGTH = "sort.length";
    public static final String SORT_DIRECTION = "sort.direction";
    public static final String SORT_MODE = "sort.mode";
    public static final String SORT_LOW = "sort.low";
    public static final String SORT_HIGH = "sort.high";
    public static final String SORT_INVERT = "sort.invert";

    /* Effect Channel Groups */
    public static final List<String> GROUP_ABERRATION = List.of(
        ABERRATION_STRENGTH, ABERRATION_ANGLE, ABERRATION_DIRECTIONAL, ABERRATION_RADIUS,
        ABERRATION_HARDNESS, ABERRATION_BALANCE, ABERRATION_SPECTRUM, ABERRATION_GREEN
    );
    public static final List<String> GROUP_LENS = List.of(
        LENS_DISTORTION, LENS_RADIUS_X, LENS_RADIUS_Y, LENS_HARDNESS, LENS_SHARPEN, LENS_DISTANCE_FACTOR
    );
    public static final List<String> GROUP_GRADE = List.of(
        GRADE_EXPOSURE, GRADE_BRIGHTNESS, GRADE_CONTRAST, GRADE_SATURATION, GRADE_VIBRANCE, GRADE_HUE, GRADE_INVERT, GRADE_FILM, GRADE_FILM_CURVE,
        GRADE_TEMPERATURE, GRADE_TINT,
        GRADE_LEVELS_BLACK, GRADE_LEVELS_WHITE, GRADE_LEVELS_GAMMA,
        GRADE_LIFT, GRADE_GAMMA, GRADE_GAIN
    );
    public static final List<String> GROUP_VIGNETTE = List.of(
        VIGNETTE_STRENGTH, VIGNETTE_SMOOTHNESS, VIGNETTE_COLOR
    );
    public static final List<String> GROUP_GRAIN = List.of(
        GRAIN_STRENGTH, GRAIN_SIZE
    );
    public static final List<String> GROUP_VHS = List.of(
        VHS_STRENGTH
    );
    public static final List<String> GROUP_VINTAGE = List.of(
        VINTAGE_STRENGTH, VINTAGE_DUST
    );
    public static final List<String> GROUP_BLUR = List.of(
        BLUR_STRENGTH, BLUR_RADIAL
    );
    public static final List<String> GROUP_FOCUS = List.of(
        FOCUS_STRENGTH, FOCUS_DISTANCE, FOCUS_SHARP, FOCUS_FSTOP, FOCUS_SENSOR, FOCUS_AUTOFOCUS
    );
    public static final List<String> GROUP_UNDERWATER = List.of(
        UNDERWATER_STRENGTH, UNDERWATER_DISTORTION, UNDERWATER_CAUSTICS, UNDERWATER_FOG, UNDERWATER_COLOR
    );
    public static final List<String> GROUP_RAIN = List.of(
        RAIN_STRENGTH
    );
    public static final List<String> GROUP_HEAT = List.of(
        HEAT_STRENGTH, HEAT_SPEED, HEAT_SCALE
    );
    public static final List<String> GROUP_LIGHT_LEAK = List.of(
        LIGHT_LEAK_STRENGTH
    );
    public static final List<String> GROUP_BLOOM = List.of(
        BLOOM_STRENGTH, BLOOM_THRESHOLD, BLOOM_RADIUS, BLOOM_DIRT, BLOOM_DIRT_SIZE, BLOOM_DIRT_COLOR
    );
    public static final List<String> GROUP_GRADIENT = List.of(
        GRADIENT_STRENGTH, GRADIENT_COLOR_A, GRADIENT_COLOR_B, GRADIENT_ANGLE
    );
    public static final List<String> GROUP_PIXELATE = List.of(
        PIXELATE_STRENGTH, PIXELATE_SIZE, PIXELATE_COLORS, PIXELATE_DITHER
    );
    public static final List<String> GROUP_GLITCH = List.of(
        GLITCH_STRENGTH, GLITCH_BLOCKS, GLITCH_SPEED
    );
    public static final List<String> GROUP_SPEEDLINES = List.of(
        SPEEDLINES_STRENGTH, SPEEDLINES_DENSITY, SPEEDLINES_RADIUS, SPEEDLINES_SPEED, SPEEDLINES_COLOR
    );
    public static final List<String> GROUP_CRT = List.of(
        CRT_STRENGTH, CRT_CURVATURE, CRT_SCANLINES
    );
    public static final List<String> GROUP_HALFTONE = List.of(
        HALFTONE_STRENGTH, HALFTONE_SCALE, HALFTONE_ANGLE, HALFTONE_HATCHING,
        HALFTONE_DEPTH, HALFTONE_FOCUS_DISTANCE, HALFTONE_FOCUS_RANGE, HALFTONE_AUTOFOCUS, HALFTONE_CMYK_SHIFT
    );
    public static final List<String> GROUP_SWIRL = List.of(
        SWIRL_STRENGTH, SWIRL_ANGLE, SWIRL_RADIUS
    );
    public static final List<String> GROUP_CARTOON = List.of(
        CARTOON_STRENGTH, CARTOON_RADIUS, CARTOON_LEVELS, CARTOON_BRIGHTNESS, CARTOON_CONTRAST,
        CARTOON_EDGES, CARTOON_DOTS, CARTOON_DOT_SIZE, CARTOON_DOT_SOFTNESS
    );
    public static final List<String> GROUP_OUTLINE = List.of(
        OUTLINE_STRENGTH, OUTLINE_COLOR, OUTLINE_RADIUS, OUTLINE_DEPTH, OUTLINE_DEPTH_FADE,
        OUTLINE_NORMAL, OUTLINE_NORMAL_THRESHOLD, OUTLINE_NORMAL_FADE, OUTLINE_BLEND
    );
    public static final List<String> GROUP_SORT = List.of(
        SORT_STRENGTH, SORT_LENGTH, SORT_DIRECTION, SORT_MODE, SORT_LOW,
        SORT_HIGH, SORT_INVERT
    );
    public static final List<String> GROUP_COLOR = List.of(
        COLOR_TINT, COLOR_OPACITY
    );
    public static final List<String> GROUP_LETTERBOX = List.of(
        LETTERBOX_SIZE, LETTERBOX_COLOR, LETTERBOX_ROTATION, LETTERBOX_ZOOM, LETTERBOX_OFFSET_X, LETTERBOX_OFFSET_Y
    );
    public static final List<String> GROUP_EYE = List.of(
        EYE_SIZE, EYE_WIDTH, EYE_SMOOTHNESS, EYE_COLOR, EYE_ROTATION, EYE_ZOOM, EYE_OFFSET_X, EYE_OFFSET_Y
    );
    public static final List<String> GROUP_IMPACT = List.of(
        IMPACT_STRENGTH, IMPACT_THRESHOLD, IMPACT_CONTRAST, IMPACT_EDGE_STRENGTH, IMPACT_EDGE_THICKNESS,
        IMPACT_CENTER_X, IMPACT_CENTER_Y, IMPACT_BLAST_RADIUS, IMPACT_RAYS_STRENGTH, IMPACT_RAYS_DENSITY,
        IMPACT_SMEAR_STRENGTH, IMPACT_LIGHTNING_STRENGTH, IMPACT_SLASH_STRENGTH, IMPACT_SLASH_ANGLE,
        IMPACT_SLASH_WIDTH, IMPACT_DEPTH_SPLIT, IMPACT_DEPTH_CUTOFF, IMPACT_CORE_GLOW, IMPACT_INVERT,
        IMPACT_DARK_COLOR, IMPACT_LIGHT_COLOR, IMPACT_CORE_COLOR
    );

    /** Before the category of an effect, among the values: whether its sizes follow the height of the picture. */
    public static final String RELATIVE_SIZE = "effects.relative.";
    private static final Set<String> PIXEL_CATEGORIES = Set.of("pixelate", "cartoon", "sort", "halftone", "impact", "underwater", "crt");

    public static final List<String> CATEGORY_ORDER = List.of(
        "aberration", "lens", "grade", "bloom", "gradient", "vignette", "grain", "vhs", "vintage",
        "blur", "focus", "underwater", "rain", "heat", "light_leak", "pixelate", "glitch", "crt",
        "halftone", "cartoon", "outline", "sort", "swirl", "speedlines", "color", "letterbox", "eye", "impact"
    );

    public enum EffectFamily
    {
        CAMERA("camera", 0x38B6C8),
        COLOR("color", 0xF5B942),
        ATMOSPHERE("atmosphere", 0x4FC4E0),
        STYLIZED("stylized", 0xB873F5),
        ACTION("action", 0xF0546E);

        public final String id;
        public final int color;

        EffectFamily(String id, int color)
        {
            this.id = id;
            this.color = color;
        }
    }

    public static EffectFamily getCategoryFamily(String category)
    {
        if (category == null)
        {
            return EffectFamily.STYLIZED;
        }

        return switch (category)
        {
            case "aberration", "lens", "blur", "focus", "vignette" -> EffectFamily.CAMERA;
            case "grade", "bloom", "gradient", "color", "light_leak" -> EffectFamily.COLOR;
            case "underwater", "rain", "heat" -> EffectFamily.ATMOSPHERE;
            case "speedlines", "letterbox", "eye", "impact" -> EffectFamily.ACTION;
            default -> EffectFamily.STYLIZED;
        };
    }

    public final ValueChannels channels = new ValueChannels("channels");
    public final ValueChannels staticValues = new ValueChannels("static_values");
    public final ValueGroup groups = new ValueGroup("groups");
    public final ValueBoolean animated = new ValueBoolean("animated", false);
    public final ValueDouble intensity = new ValueDouble("intensity", 1D, 0D, 1D);
    public final ValueInt seed = new ValueInt("seed", 0);
    /** The replay that is kept in focus, or a negative number to use the distance. */
    public final ValueInt focusActor = new ValueInt("focus_actor", -1);
    public final ValueString focusBone = new ValueString("focus_bone", "");
    public final ValueLink dirtTexture = new ValueLink("dirt_texture", Link.assets("textures/lens_dirt.png"));
    /** Whether the sizes in pixels are the ones of a picture 1080 high. Clips made before it keep the pixels of theirs. */
    public final ValueBoolean relativeSizes = new ValueBoolean("relative_sizes", true);

    public static String getChannelCategory(String id)
    {
        if (id == null) return "other";
        int dot = id.indexOf('.');
        return dot > 0 ? id.substring(0, dot) : "other";
    }

    public static String getChannelSubcategory(String id)
    {
        if (id == null)
        {
            return null;
        }

        return switch (id)
        {
            /* Impact Frame */
            case IMPACT_STRENGTH, IMPACT_THRESHOLD, IMPACT_CONTRAST, IMPACT_INVERT -> "base";
            case IMPACT_EDGE_STRENGTH, IMPACT_EDGE_THICKNESS, IMPACT_DEPTH_SPLIT, IMPACT_DEPTH_CUTOFF -> "edges";
            case IMPACT_CENTER_X, IMPACT_CENTER_Y, IMPACT_BLAST_RADIUS, IMPACT_RAYS_STRENGTH,
                IMPACT_RAYS_DENSITY, IMPACT_SMEAR_STRENGTH -> "blast";
            case IMPACT_LIGHTNING_STRENGTH, IMPACT_SLASH_STRENGTH, IMPACT_SLASH_ANGLE,
                IMPACT_SLASH_WIDTH, IMPACT_CORE_GLOW -> "fx";
            case IMPACT_DARK_COLOR, IMPACT_LIGHT_COLOR, IMPACT_CORE_COLOR -> "colors";

            /* Chromatic Aberration */
            case ABERRATION_STRENGTH, ABERRATION_ANGLE, ABERRATION_DIRECTIONAL -> "base";
            case ABERRATION_RADIUS, ABERRATION_HARDNESS -> "mask";
            case ABERRATION_BALANCE, ABERRATION_SPECTRUM, ABERRATION_GREEN -> "spectrum";

            /* Eye Mask */
            case EYE_SIZE, EYE_WIDTH, EYE_SMOOTHNESS, EYE_COLOR -> "shape";
            case EYE_ROTATION, EYE_ZOOM, EYE_OFFSET_X, EYE_OFFSET_Y -> "transform";

            /* Color Grading */
            case GRADE_EXPOSURE, GRADE_BRIGHTNESS, GRADE_CONTRAST, GRADE_SATURATION, GRADE_VIBRANCE, GRADE_HUE, GRADE_INVERT -> "basic";
            case GRADE_FILM, GRADE_FILM_CURVE -> "film";
            case GRADE_TEMPERATURE, GRADE_TINT -> "balance";
            case GRADE_LEVELS_BLACK, GRADE_LEVELS_WHITE, GRADE_LEVELS_GAMMA -> "levels";
            case GRADE_LIFT, GRADE_GAMMA, GRADE_GAIN -> "wheels";

            /* Letterbox */
            case LETTERBOX_SIZE, LETTERBOX_COLOR -> "base";
            case LETTERBOX_ROTATION, LETTERBOX_ZOOM, LETTERBOX_OFFSET_X, LETTERBOX_OFFSET_Y -> "transform";

            /* Comic Halftone */
            case HALFTONE_STRENGTH, HALFTONE_SCALE, HALFTONE_ANGLE, HALFTONE_HATCHING -> "base";
            case HALFTONE_DEPTH, HALFTONE_FOCUS_DISTANCE, HALFTONE_FOCUS_RANGE,
                HALFTONE_AUTOFOCUS, HALFTONE_CMYK_SHIFT -> "depth";

            default -> null;
        };
    }

    public static boolean isPrimarySubcategory(String subcategory)
    {
        return "base".equals(subcategory) || "shape".equals(subcategory) || "basic".equals(subcategory);
    }

    public static int getSubcategoryOrderIndex(String subcategory)
    {
        if (subcategory == null)
        {
            return 0;
        }

        return switch (subcategory)
        {
            case "base", "shape", "basic" -> 0;
            case "edges", "mask", "balance", "transform", "depth", "film" -> 1;
            case "blast", "spectrum", "levels" -> 2;
            case "fx", "wheels" -> 3;
            case "colors" -> 4;
            default -> 5;
        };
    }

    public static List<String> getGroupForCategory(String category)
    {
        if (category == null)
        {
            return List.of();
        }

        return switch (category)
        {
            case "aberration" -> GROUP_ABERRATION;
            case "lens" -> GROUP_LENS;
            case "grade" -> GROUP_GRADE;
            case "bloom" -> GROUP_BLOOM;
            case "gradient" -> GROUP_GRADIENT;
            case "vignette" -> GROUP_VIGNETTE;
            case "grain" -> GROUP_GRAIN;
            case "vhs" -> GROUP_VHS;
            case "vintage" -> GROUP_VINTAGE;
            case "blur" -> GROUP_BLUR;
            case "focus" -> GROUP_FOCUS;
            case "underwater" -> GROUP_UNDERWATER;
            case "rain" -> GROUP_RAIN;
            case "heat" -> GROUP_HEAT;
            case "light_leak" -> GROUP_LIGHT_LEAK;
            case "pixelate" -> GROUP_PIXELATE;
            case "glitch" -> GROUP_GLITCH;
            case "crt" -> GROUP_CRT;
            case "halftone" -> GROUP_HALFTONE;
            case "swirl" -> GROUP_SWIRL;
            case "cartoon" -> GROUP_CARTOON;
            case "outline" -> GROUP_OUTLINE;
            case "sort" -> GROUP_SORT;
            case "speedlines" -> GROUP_SPEEDLINES;
            case "color" -> GROUP_COLOR;
            case "letterbox" -> GROUP_LETTERBOX;
            case "eye" -> GROUP_EYE;
            case "impact" -> GROUP_IMPACT;
            default -> List.of();
        };
    }

    public static int getChannelOrderIndex(String id)
    {
        String category = getChannelCategory(id);
        List<String> group = getGroupForCategory(category);
        int index = group.indexOf(id);

        return index >= 0 ? index : 999;
    }

    public static int getCategoryOrderIndex(String category)
    {
        int index = CATEGORY_ORDER.indexOf(category);

        return index >= 0 ? index : 999;
    }

    public static boolean isColorChannelId(String id)
    {
        return GRADE_LIFT.equals(id)
            || GRADE_GAMMA.equals(id)
            || GRADE_GAIN.equals(id)
            || VIGNETTE_COLOR.equals(id)
            || COLOR_TINT.equals(id)
            || LETTERBOX_COLOR.equals(id)
            || EYE_COLOR.equals(id)
            || IMPACT_DARK_COLOR.equals(id)
            || IMPACT_LIGHT_COLOR.equals(id)
            || IMPACT_CORE_COLOR.equals(id)
            || UNDERWATER_COLOR.equals(id)
            || GRADIENT_COLOR_A.equals(id)
            || GRADIENT_COLOR_B.equals(id)
            || SPEEDLINES_COLOR.equals(id)
            || OUTLINE_COLOR.equals(id)
            || BLOOM_DIRT_COLOR.equals(id);
    }

    public static Map<String, Double> getValues(ClipContext context)
    {
        if (context == null || context.clipData == null)
        {
            return null;
        }

        return context.clipData.get("effects_data", HashMap::new);
    }

    /** The pictures of the effects, by the id of their strength. */
    public static Map<String, Link> getTextures(ClipContext context)
    {
        if (context == null || context.clipData == null)
        {
            return null;
        }

        return context.clipData.get("effects_textures", HashMap::new);
    }

    public static Map<String, Integer> getColorValues(ClipContext context)
    {
        if (context == null || context.clipData == null)
        {
            return null;
        }

        return context.clipData.get("effects_color_data", HashMap::new);
    }

    public EffectsClip()
    {
        this.add(this.channels);
        this.add(this.staticValues);
        this.add(this.groups);
        this.add(this.animated);
        this.add(this.intensity);
        this.add(this.seed);
        this.add(this.focusActor);
        this.add(this.focusBone);
        this.add(this.dirtTexture);
        this.add(this.relativeSizes);
        for (String category : CATEGORY_ORDER)
        {
            this.groups.add(new ValueBoolean(category, true));
        }
    }

    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        double factor = this.envelope.factorEnabled(this.duration.get(), context.relativeTick + context.transition) * this.intensity.get();
        if (!Double.isFinite(factor) || factor <= 0D)
        {
            return;
        }
        factor = Math.min(1D, factor);
        float tick = context.relativeTick + context.transition;
        Map<String, Double> values = getValues(context);
        Map<String, Integer> colors = getColorValues(context);
        if (values == null || colors == null)
        {
            return;
        }
        ValueChannels source = this.animated.get() ? this.channels : this.staticValues;
        Map<String, Double> shares = this.getShares(context, source, values, factor);
        double distanceFactor = 0D;
        for (KeyframeChannel<Double> channel : source.getChannels())
        {
            if (!channel.isEmpty() && this.isGroupEnabled(getChannelCategory(channel.getId())))
            {
                String id = channel.getId();
                double target = this.sample(context, channel);
                double previous = values.getOrDefault(id, EffectsParameters.neutral(id));
                /* There is nothing between two choices */
                values.put(id, EffectsParameters.isChoice(id) ? target : previous + (target - previous) * shareOf(shares, id, factor));

                this.applyExtras(context, values, id, target);

                if (LENS_DISTANCE_FACTOR.equals(id))
                {
                    distanceFactor = target;
                }
            }
        }
        this.applyLensFraming(position, values, distanceFactor);
        for (KeyframeChannel<Color> channel : source.getColorChannels())
        {
            if (!channel.isEmpty() && this.isGroupEnabled(getChannelCategory(channel.getId())))
            {
                String id = channel.getId();
                Color target = channel.interpolate(this.animated.get() ? tick : 0F, null);
                if (target != null)
                {
                    double share = shareOf(shares, id, factor);
                    Color previous = Color.rgba(colors.getOrDefault(id, EffectsParameters.neutralColor(id)));
                    if (COLOR_TINT.equals(id) && !colors.containsKey(id))
                    {
                        previous = target.copy();
                        KeyframeChannel<?> opacity = (KeyframeChannel<?>) source.get(COLOR_OPACITY);
                        if (opacity == null || opacity.isEmpty())
                        {
                            previous.a = 0F;
                        }
                    }
                    colors.put(id, new Color(
                        (float) (previous.r + (target.r - previous.r) * share),
                        (float) (previous.g + (target.g - previous.g) * share),
                        (float) (previous.b + (target.b - previous.b) * share),
                        (float) (previous.a + (target.a - previous.a) * share)).getARGBColor());
                }
            }
        }
        values.put("effects.time", (context.ticks + context.transition) / 20D);
        values.put("effects.seed", (double) this.seed.get());
    }

    private double sample(ClipContext context, KeyframeChannel<Double> channel)
    {
        String id = channel.getId();
        double base = this.animated.get()
            ? channel.interpolate(ModifierClipOverlay.trackTick(context, this, id, context.relativeTick + context.transition))
            : channel.interpolate(0F);

        /* Static mode still gets CLIP overlays; in-range gate lives in resolveValue. */
        return EffectsParameters.finite(id, ModifierClipOverlay.overlayDouble(context, this, id, base));
    }

    /** How much of the parameters of each effect are the ones of this clip, by the id of its strength (see {@link EffectsBlend}). */
    private Map<String, Double> getShares(ClipContext context, ValueChannels source, Map<String, Double> values, double factor)
    {
        Map<String, Double> shares = new HashMap<>();

        for (KeyframeChannel<Double> channel : source.getChannels())
        {
            String strength = EffectsBlend.strengthOf(channel.getId());

            if (strength != null && !channel.isEmpty() && !shares.containsKey(strength))
            {
                this.addShare(context, source, values, factor, strength, shares);
            }
        }

        for (KeyframeChannel<Color> channel : source.getColorChannels())
        {
            String strength = EffectsBlend.strengthOf(channel.getId());

            if (strength != null && !channel.isEmpty() && !shares.containsKey(strength))
            {
                this.addShare(context, source, values, factor, strength, shares);
            }
        }

        return shares;
    }

    @SuppressWarnings("unchecked")
    private void addShare(ClipContext context, ValueChannels source, Map<String, Double> values, double factor, String strength, Map<String, Double> shares)
    {
        double share = factor;

        /* A clip that says nothing of the strength changes the parameters of the effect that another one draws */
        if (source.get(strength) instanceof KeyframeChannel<?> channel && !channel.isEmpty())
        {
            share = EffectsBlend.share(values.getOrDefault(strength, EffectsParameters.neutral(strength)), this.sample(context, (KeyframeChannel<Double>) channel), factor);
        }

        shares.put(strength, share);
    }

    private static double shareOf(Map<String, Double> shares, String id, double factor)
    {
        String strength = EffectsBlend.strengthOf(id);

        return strength == null ? factor : shares.getOrDefault(strength, factor);
    }

    /** What an effect needs besides its numbers. */
    private void applyExtras(ClipContext context, Map<String, Double> values, String id, double value)
    {
        String category = getChannelCategory(id);

        if (PIXEL_CATEGORIES.contains(category))
        {
            values.put(RELATIVE_SIZE + category, this.relativeSizes.get() ? 1D : 0D);
        }

        if (BLOOM_DIRT.equals(id) && value > 0D && this.dirtTexture.get() != null)
        {
            getTextures(context).put(id, this.dirtTexture.get());
        }
    }

    /** Dollies the camera along its look to counter the zoom of a positive fisheye, as far as the distance factor asks. */
    private void applyLensFraming(Position position, Map<String, Double> values, double distanceFactor)
    {
        float distortion = values.getOrDefault(LENS_DISTORTION, 0D).floatValue();

        if (distortion <= 1.0e-6F || Math.abs(distanceFactor) <= 1.0e-6D)
        {
            return;
        }

        float distance = LensFraming.distanceOffset(
            distortion,
            values.getOrDefault(LENS_RADIUS_X, 1D).floatValue(),
            values.getOrDefault(LENS_RADIUS_Y, 1D).floatValue(),
            values.getOrDefault(LENS_HARDNESS, 1D).floatValue()) * (float) distanceFactor;

        if (Math.abs(distance) <= 1.0e-6F)
        {
            return;
        }

        Vector3f direction = Matrices.rotation(MathUtils.toRad(position.angle.pitch), MathUtils.toRad(-position.angle.yaw - 180));

        position.point.x += direction.x * distance;
        position.point.y += direction.y * distance;
        position.point.z += direction.z * distance;
    }

    public boolean isGroupEnabled(String category)
    {
        return !(this.groups.get(category) instanceof ValueBoolean enabled) || enabled.get();
    }

    public ValueChannels activeValues()
    {
        return this.animated.get() ? this.channels : this.staticValues;
    }

    private void migrateFocus(BaseType data)
    {
        boolean animated = FocusMigration.migrate(this.channels);
        boolean still = FocusMigration.migrate(this.staticValues);

        if ((this.animated.get() ? animated : still) && data.isMap() && this.groups.get("focus") instanceof ValueBoolean enabled)
        {
            enabled.set(data.asMap().getMap("groups").getBool(FocusMigration.OLD_CATEGORY, true));
        }
    }

    @Override
    protected Clip create()
    {
        return new EffectsClip();
    }

    @Override
    public void fromData(BaseType data)
    {
        if (data.isMap())
        {
            MapType map = data.asMap();

            if (map.has("key") && map.has("channel"))
            {
                ValueString key = new ValueString("key", LETTERBOX_SIZE);

                key.fromData(map.get("key"));

                KeyframeChannel<Double> channel = this.channels.addChannel(key.get());

                channel.fromData(map.get("channel"));
            }
        }

        super.fromData(data);
        if (data.isMap() && !data.asMap().has("animated"))
        {
            this.animated.set(true);
        }

        if (data.isMap() && !data.asMap().has("relative_sizes"))
        {
            this.relativeSizes.set(false);
        }

        this.migrateFocus(data);
    }
}
