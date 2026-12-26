package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.utils.MathUtils;

import java.util.function.ToDoubleFunction;

/**
 * The filters over the picture, which become one effects clip. A filter of BBS 2 mixes the picture before and after it by its
 * strength; the effects of 3.0 have no such mix, so the strength takes each parameter towards the value that does nothing.
 */
public final class Bbs2FilterMigrator
{
    private static final int COLORIZE = 0xffe0a060;
    private static final int BLACK = 0xff000000;

    /** The split of the colors at the corner of the picture, in the units of 3.0. */
    private static final double ABERRATION = 0.01D * Math.sqrt(2D);
    /** The corner of the picture, where the edges are at 1. */
    private static final double CORNER = Math.sqrt(2D);
    /** The camera the lens is matched for: half of the 70 degrees of the default one, on a 16:9 picture. */
    private static final double LENS_CORNER = Math.hypot(16D / 9D, 1D) * Math.tan(Math.toRadians(35D));

    private final MapType clip;
    private final MapType channels = new MapType();
    private final MigrationContext context;

    private MapType filter;

    public static MapType migrate(MapType clip, MigrationContext context)
    {
        return new Bbs2FilterMigrator(clip, context).migrate();
    }

    /**
     * How much the lens of 3.0 has to bend to enlarge the center of the picture as much as the one of BBS 2, which goes from a normal
     * lens at 0, through a stereographic (0.5) and an equidistant one (1), to an orthographic one (2).
     */
    private static double lens(double distortion)
    {
        double k = 1D - MathUtils.clamp(distortion, 0D, 2D);
        double angle = Math.atan(LENS_CORNER);
        double radius = Math.abs(k) < 1.0E-4D ? angle : k > 0D ? Math.tan(k * angle) / k : Math.sin(k * angle) / k;

        return 2D * (LENS_CORNER / radius - 1D);
    }

    private Bbs2FilterMigrator(MapType clip, MigrationContext context)
    {
        this.clip = clip;
        this.context = context;
    }

    private MapType migrate()
    {
        MapType result = Bbs2Clips.create(this.clip, "bbs:effects");

        for (BaseType entry : this.clip.getList("filters"))
        {
            if (!(entry instanceof MapType filter))
            {
                this.context.issue("invalid_entry", "filter");
            }
            else if (Bbs2Values.number(Bbs2Values.first(filter.get("enabled")), 1D) == 0D)
            {
                this.context.issue("archived_field", "filter." + filter.getString("type"));
            }
            else
            {
                this.filter = filter;
                this.effect(filter.getString("type"));
            }
        }

        result.put("channels", this.channels);
        result.putBool("animated", true);

        return result;
    }

    private void effect(String type)
    {
        switch (type)
        {
            case "exposure" -> this.scaled(EffectsClip.GRADE_EXPOSURE, "exposure");
            case "brightness_contrast" ->
            {
                this.put(EffectsClip.GRADE_CONTRAST, "contrast", 1D, (values) -> (values[0] - 1D) * values[1]);
                /* The brightness goes before the contrast in 3.0, and after it in BBS 2 */
                this.put(EffectsClip.GRADE_BRIGHTNESS, new String[] {"brightness", "contrast"}, new double[] {0D, 1D},
                    (values) -> values[0] * values[2] / Math.max(1.0E-3D, 1D + (values[1] - 1D) * values[2]));
            }
            case "hue_saturation" ->
            {
                this.scaled(EffectsClip.GRADE_HUE, "hue");
                this.put(EffectsClip.GRADE_SATURATION, "saturation", 1D, (values) -> (values[0] - 1D) * values[1]);
            }
            case "temperature_tint" ->
            {
                this.scaled(EffectsClip.GRADE_TEMPERATURE, "temperature");
                this.scaled(EffectsClip.GRADE_TINT, "tint");
            }
            case "levels" ->
            {
                this.scaled(EffectsClip.GRADE_LEVELS_BLACK, "black_point");
                this.put(EffectsClip.GRADE_LEVELS_WHITE, "white_point", 1D, (values) -> 1D + (values[0] - 1D) * values[1]);
                this.put(EffectsClip.GRADE_LEVELS_GAMMA, "gamma", 1D, (values) -> 1D + (values[0] - 1D) * values[1]);
            }
            case "vibrance" -> this.scaled(EffectsClip.GRADE_VIBRANCE, "vibrance");
            case "colorize" ->
            {
                this.put(EffectsClip.GRADIENT_STRENGTH, new String[0], new double[0], (values) -> values[0]);
                this.put(EffectsClip.GRADIENT_ANGLE, "rotation", 0D, (values) -> values[0]);
                this.color(EffectsClip.GRADIENT_COLOR_A, "color", COLORIZE);
                this.color(EffectsClip.GRADIENT_COLOR_B, "second_color", COLORIZE);
            }
            case "bloom" ->
            {
                this.scaled(EffectsClip.BLOOM_STRENGTH, "intensity");
                this.put(EffectsClip.BLOOM_THRESHOLD, "threshold", 0.8D, (values) -> values[0]);
                this.put(EffectsClip.BLOOM_RADIUS, "radius", 0.7D, (values) -> values[0]);
                this.context.issue("approximation", "filter.bloom");
            }
            case "vignette" -> this.vignette();
            case "pixelize" ->
            {
                this.put(EffectsClip.PIXELATE_STRENGTH, new String[0], new double[0], (values) -> values[0]);
                this.put(EffectsClip.PIXELATE_SIZE, "resolution", 1D, (values) -> values[0]);
            }
            case "chromatic_aberration" ->
            {
                this.put(EffectsClip.ABERRATION_STRENGTH, "amount", 0D, (values) -> values[0] * values[1] * ABERRATION);
                this.context.issue("approximation", "filter.chromatic_aberration");
            }
            case "fish_eye" ->
            {
                this.put(EffectsClip.LENS_DISTORTION, "distortion", 0D, (values) -> lens(values[0] * values[1]));
                this.context.issue("approximation", "filter.fish_eye");
            }
            default -> this.context.issue("unsupported_type", "filter." + type);
        }
    }

    /** BBS 2 says where the fade starts and how long it is; in 3.0 it always ends at the corners, so it only gets as dark as there. */
    private void vignette()
    {
        String[] fields = {"size", "falloff"};
        double[] fallbacks = {0.75D, 1D};

        this.put(EffectsClip.VIGNETTE_SMOOTHNESS, fields, fallbacks, (values) -> MathUtils.clamp(1D - values[0] / CORNER, 0D, 1D));
        this.put(EffectsClip.VIGNETTE_STRENGTH, fields, fallbacks, (values) ->
        {
            double corner = MathUtils.clamp((CORNER - values[0]) / Math.max(values[1], 1.0E-4D), 0D, 1D);

            return corner * corner * (3D - 2D * corner) * values[2];
        });
        this.color(EffectsClip.VIGNETTE_COLOR, "color", BLACK);
        this.context.issue("approximation", "filter.vignette");
    }

    /** A parameter that does nothing at 0. */
    private void scaled(String target, String field)
    {
        this.put(target, field, 0D, (values) -> values[0] * values[1]);
    }

    private void put(String target, String field, double fallback, ToDoubleFunction<double[]> formula)
    {
        this.put(target, new String[] {field}, new double[] {fallback}, formula);
    }

    /** @param formula gets the parameters and, after them, how strong the filter is */
    private void put(String target, String[] fields, double[] fallbacks, ToDoubleFunction<double[]> formula)
    {
        if (this.channels.has(target))
        {
            this.context.issue("channel_collision", target);

            return;
        }

        int size = fields.length;
        MapType settings = this.filter.getMap("settings");
        BaseType[] inputs = new BaseType[size + 2];
        double[] neutral = new double[size + 2];

        for (int i = 0; i < size; i++)
        {
            inputs[i] = settings.get(fields[i]);
            neutral[i] = fallbacks[i];
        }

        inputs[size] = this.filter.get("strength");
        inputs[size + 1] = this.clip.get("strength");
        neutral[size] = 1D;
        neutral[size + 1] = 1D;

        this.channels.put(target, Bbs2Numbers.combine(inputs, neutral, Bbs2Clips.duration(this.clip), (values) ->
        {
            double[] arguments = values.clone();

            arguments[size] = values[size] * values[size + 1];

            return formula.applyAsDouble(arguments);
        }, this.context));
    }

    private void color(String target, String field, int fallback)
    {
        if (this.channels.has(target))
        {
            return;
        }

        BaseType data = this.filter.getMap("settings").get(field);

        this.channels.put(target, Bbs2Values.toChannel(data == null ? new IntType(fallback) : data, "color", this.context));
    }
}
