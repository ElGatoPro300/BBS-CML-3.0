package mchorse.bbs_mod.film.converter.domain.mineimator;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Something of a project that this import does not take. Each one says how to tell that an object uses it.
 *
 * <p>A sign is a name and what it is when nothing uses it: {@code NAME=neutral} for a value of the keyframes ({@code NAME*} for
 * all that start like that, whatever they are), {@code @name} for an option of the object, {@code $name} for one of its template
 * {@code !name} for the background of the project
 * and {@code %name} for its render settings; a dot goes inside of another object. {@code &NAME} is a value that has to
 * be on too, and a kind of object before ({@code bodypart:}) is the only one it is for.</p>
 */
public enum MineimatorFeature
{
    LENS_DIRT(Group.EFFECT, "CAM_LENS_DIRT=0"),
    TONE_MAPPING(Group.EFFECT, "CAM_TONEMAPPER=0&CAM_LIGHT_MANAGEMENT", "%tonemapper=0"),
    CAMERA_PLUGINS(Group.EFFECT, "CAM_PLUGIN_PARAM_*"),
    PANORAMA(Group.EFFECT, "CAM_360=0"),

    /* The rest is only lost where a form has no surface */
    SURFACE(Group.LOOK, "$block.tex_material=default", "$block.tex_normal=default"),
    MIRROR(Group.LOOK, "$shape.planar_mirror=0"),
    GLASS(Group.LOOK, "MODIFIER_GLASS_ENABLE=0"),
    COLOR_SUBTRACT(Group.LOOK, "RGB_SUB=#000000"),
    BLEND_MODE(Group.LOOK, "@blend_mode=normal"),
    /* Only when it bends during the film */
    PATH_SHAPE(Group.LOOK),
    SHAPE_KEYS(Group.LOOK, "SHAPE_KEYS="),
    BEVEL(Group.LOOK, "BEVEL=0"),
    BLOCK_TEXTURES(Group.LOOK, "$block.tex=default"),
    BLOCK_EDITS(Group.LOOK, "BLOCK_EDITS="),
    /* Only when some of its settings is not taken */
    PARTICLES(Group.LOOK),
    /* Of the lights of this mod, which are a level and a radius: an addon with its own ones takes the rest */
    LIGHTS(Group.LOOK),
    /* Only when it moves in a way that does not fit in the picture */
    LIGHT_PATTERN(Group.LOOK),

    VIDEO(Group.MOTION, "VIDEO_END=0"),

    DAYLIGHT_COLORS(Group.BACKGROUND,
        "!sunlight_color=#FFF7E4", "!ambient_color=#66708C", "!night_color=#0E0E18", "!biome=plains", "BG_BIOME*", "BG_SUNLIGHT_COLOR*",
        "BG_AMBIENT_COLOR*", "BG_NIGHT_COLOR*", "BG_GRASS_COLOR*", "BG_FOLIAGE_COLOR*", "BG_DRY_FOLIAGE_COLOR*", "BG_WATER_COLOR*", "BG_LEAVES_*"
    ),
    SUN_AND_MOON(Group.BACKGROUND,
        "!sunlight_strength=1", "!sky_sun_angle=0", "!sky_sun_scale=1", "!sky_sun_tex=default", "!sky_moon_angle=0", "!sky_moon_scale=1", "!sky_moon_tex=default",
        "BG_SUNLIGHT_STRENGTH*", "BG_SUNLIGHT_VOLUME_STRENGTH*", "BG_SUNLIGHT_ANGLE*", "BG_SKY_SUN_*", "BG_SKY_MOON_*"
    ),
    VOLUME_FOG(Group.BACKGROUND, "!fog_object_color_custom=0", "!scene_density=0", "BG_FOG_CUSTOM_OBJECT_COLOR*", "BG_FOG_OBJECT_COLOR*", "BG_VOLUME_*"),
    CLOUDS_SHAPE(Group.BACKGROUND, "!sky_clouds_mode=normal", "!sky_clouds_size=1536", "!sky_clouds_thickness=64", "!sky_clouds_tex=default"),
    GROUND(Group.BACKGROUND, "!ground_tex=default", "BG_GROUND_*");

    public enum Group
    {
        /** An effect of a camera. */
        EFFECT,
        /** How an object looks. */
        LOOK,
        /** How an object moves. */
        MOTION,
        /** The sky and what is around. */
        BACKGROUND
    }

    /**
     * What an object that uses a feature has.
     *
     * @param source where it is: {@code @}, {@code $}, {@code !}, {@code %}, or a space for the keyframes
     * @param neutral what it is when nothing uses it, or {@code null} when it is used as long as it is there
     * @param needs a value that has to be on too, or {@code null}
     * @param type the only kind of object it is for, or {@code null}
     */
    record Sign(char source, String name, String neutral, String needs, String type)
    {
        static Sign parse(String text)
        {
            int colon = text.indexOf(':');
            String type = colon < 0 ? null : text.substring(0, colon);
            String sign = text.substring(colon + 1);
            char source = "@$!%".indexOf(sign.charAt(0)) >= 0 ? sign.charAt(0) : ' ';
            int and = sign.indexOf('&');
            String needs = and < 0 ? null : sign.substring(and + 1);

            sign = sign.substring(source == ' ' ? 0 : 1, and < 0 ? sign.length() : and);

            if (sign.endsWith("*"))
            {
                return new Sign(source, sign.substring(0, sign.length() - 1), null, needs, type);
            }

            int equal = sign.indexOf('=');

            return new Sign(source, sign.substring(0, equal), sign.substring(equal + 1), needs, type);
        }

        /** Whether it is about a value of the keyframes. */
        boolean matches(String value)
        {
            return this.source == ' ' && (this.neutral == null ? value.startsWith(this.name) : value.equals(this.name));
        }
    }

    public final Group group;
    final List<Sign> signs;

    MineimatorFeature(Group group, String... signs)
    {
        this.group = group;
        this.signs = Arrays.stream(signs).map(Sign::parse).toList();
    }

    public String getId()
    {
        return this.name().toLowerCase(Locale.ROOT);
    }
}
