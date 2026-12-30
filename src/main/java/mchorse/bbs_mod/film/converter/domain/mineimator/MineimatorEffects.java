package mchorse.bbs_mod.film.converter.domain.mineimator;

import mchorse.bbs_mod.camera.CameraLens;
import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.camera.clips.effects.EffectsParameters;
import mchorse.bbs_mod.camera.clips.effects.FocusMigration;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * The effects of a camera of a project as the amounts of the effects of this mod. Every one is drawn in another way here, so an
 * amount is the one that looks the most like it: the comments say where the two are the same.
 */
public final class MineimatorEffects
{
    /** The height of the picture, in pixels, that the sizes are for: here some do not follow the picture. */
    private static final double HEIGHT = 1080D;
    /** The shape of the picture that the aperture is for. */
    private static final float ASPECT = 16F / 9F;
    /** How far the light goes with a radius of 1, in pixels of a picture of that height: three blurs, one after the other. */
    static final double SPREAD = 5.7D;
    private static final double CORNER = Math.sqrt(0.5D);
    private static final int LEVELS = 5;

    /**
     * @param toggle what turns it on
     * @param ids the amounts of the effect; the ones that are nothing at 0 go first
     * @param strengths how many of them are 0 while the effect is off
     */
    private record Effect(MineimatorValue toggle, List<String> ids, int strengths, Function<MineimatorNode, double[]> values)
    {}

    /**
     * A color of an effect.
     *
     * @param toggle what turns the effect on
     */
    private record Tint(MineimatorValue toggle, String id, ToIntFunction<MineimatorNode> value)
    {}

    /** An amount, or a color, over the project. */
    public record Track(String id, MineimatorRecording recording)
    {}

    private static final List<Effect> EFFECTS = List.of(
        new Effect(MineimatorValue.CAM_DOF, List.of(EffectsClip.FOCUS_STRENGTH, EffectsClip.FOCUS_DISTANCE, EffectsClip.FOCUS_SHARP, EffectsClip.FOCUS_FSTOP), 1, MineimatorEffects::getFocus),
        new Effect(MineimatorValue.CAM_BLOOM, List.of(EffectsClip.BLOOM_STRENGTH, EffectsClip.BLOOM_THRESHOLD, EffectsClip.BLOOM_RADIUS), 1, MineimatorEffects::getBloom),
        new Effect(MineimatorValue.CAM_CA, List.of(EffectsClip.ABERRATION_STRENGTH), 1, MineimatorEffects::getAberration),
        new Effect(MineimatorValue.CAM_DISTORT, List.of(EffectsClip.LENS_DISTORTION), 1, (node) -> new double[] {getDistortion(node)}),
        new Effect(MineimatorValue.CAM_COLOR_CORRECTION, List.of(
            EffectsClip.GRADE_BRIGHTNESS, EffectsClip.GRADE_CONTRAST, EffectsClip.GRADE_SATURATION, EffectsClip.GRADE_VIBRANCE, EffectsClip.GRADE_LEVELS_BLACK,
            EffectsClip.GRADE_HUE, EffectsClip.GRADE_INVERT
        ), 7, MineimatorEffects::getGrade),
        new Effect(MineimatorValue.CAM_GRAIN, List.of(EffectsClip.GRAIN_STRENGTH, EffectsClip.GRAIN_SIZE), 1, MineimatorEffects::getGrain),
        new Effect(MineimatorValue.CAM_VIGNETTE, List.of(EffectsClip.VIGNETTE_STRENGTH, EffectsClip.VIGNETTE_SMOOTHNESS), 1, MineimatorEffects::getVignette),
        new Effect(MineimatorValue.CAM_VHS, List.of(EffectsClip.VHS_STRENGTH), 1, MineimatorEffects::getTape),
        new Effect(MineimatorValue.CAM_LIGHT_MANAGEMENT, List.of(EffectsClip.GRADE_EXPOSURE), 0, MineimatorEffects::getLight),
        new Effect(MineimatorValue.CAM_BLACK_LINES, List.of(
            EffectsClip.LETTERBOX_SIZE, EffectsClip.LETTERBOX_ROTATION, EffectsClip.LETTERBOX_OFFSET_Y
        ), 1, MineimatorEffects::getBars),
        new Effect(MineimatorValue.CAM_HEAT_DISTORTION, List.of(EffectsClip.HEAT_STRENGTH, EffectsClip.HEAT_SPEED, EffectsClip.HEAT_SCALE), 1, MineimatorEffects::getHeat),
        new Effect(MineimatorValue.CAM_VERTEX_SNAP, List.of(EffectsClip.PIXELATE_STRENGTH, EffectsClip.PIXELATE_SIZE), 1, MineimatorEffects::getPixels),
        new Effect(MineimatorValue.CAM_CARTOONIZE, List.of(
            EffectsClip.CARTOON_STRENGTH, EffectsClip.CARTOON_RADIUS, EffectsClip.CARTOON_LEVELS, EffectsClip.CARTOON_BRIGHTNESS, EffectsClip.CARTOON_CONTRAST,
            EffectsClip.CARTOON_EDGES, EffectsClip.CARTOON_DOTS, EffectsClip.CARTOON_DOT_SIZE, EffectsClip.CARTOON_DOT_SOFTNESS
        ), 1, MineimatorEffects::getCartoon),
        new Effect(MineimatorValue.CAM_OUTLINE, List.of(
            EffectsClip.OUTLINE_STRENGTH, EffectsClip.OUTLINE_RADIUS, EffectsClip.OUTLINE_DEPTH, EffectsClip.OUTLINE_DEPTH_FADE, EffectsClip.OUTLINE_NORMAL,
            EffectsClip.OUTLINE_NORMAL_THRESHOLD, EffectsClip.OUTLINE_NORMAL_FADE, EffectsClip.OUTLINE_BLEND
        ), 1, MineimatorEffects::getOutline),
        new Effect(MineimatorValue.CAM_PIXEL_SORT, List.of(
            EffectsClip.SORT_STRENGTH, EffectsClip.SORT_LENGTH, EffectsClip.SORT_DIRECTION, EffectsClip.SORT_MODE, EffectsClip.SORT_LOW, EffectsClip.SORT_HIGH,
            EffectsClip.SORT_INVERT
        ), 1, MineimatorEffects::getSorting)
    );
    /** How the lines are put over the picture, in the order of the choices of this mod. */
    private static final List<String> BLENDS = List.of("normal", "add", "screen", "multiply", "overlay");
    private static final List<Tint> TINTS = List.of(
        new Tint(MineimatorValue.CAM_OUTLINE, EffectsClip.OUTLINE_COLOR, (node) -> getNumbered(node, MineimatorValue.CAM_OUTLINE_COLOR)),
        new Tint(MineimatorValue.CAM_VIGNETTE, EffectsClip.VIGNETTE_COLOR, (node) -> node.color(MineimatorValue.CAM_VIGNETTE_COLOR)),
        new Tint(MineimatorValue.CAM_BLACK_LINES, EffectsClip.LETTERBOX_COLOR, (node) -> getNumbered(node, MineimatorValue.CAM_BLACK_LINES_COLOR))
    );

    private final MineimatorNode node;
    /** Frames for each second. */
    private final double tempo;
    /** The exposure of the project, in stops: the one of a camera that does not have its own. */
    private final double exposure;
    /** The amounts of each effect. */
    private final List<List<Track>> tracks = new ArrayList<>();
    /** The frames where each effect is on. */
    private final List<BitSet> shown = new ArrayList<>();
    private final List<Track> tints;
    private int frames;

    MineimatorEffects(MineimatorNode node, MineimatorProject project)
    {
        this.node = node;
        this.tempo = project.tempo();
        this.exposure = getStops(
            MineimatorProjectReader.number(project.render(), "exposure", MineimatorValue.CAM_EXPOSURE.fallback),
            MineimatorProjectReader.number(project.render(), "gamma", MineimatorValue.CAM_GAMMA.fallback)
        );
        this.tints = TINTS.stream().map((tint) -> new Track(tint.id, MineimatorRecording.ofTint(node))).toList();

        for (Effect effect : EFFECTS)
        {
            this.tracks.add(effect.ids.stream().map((id) -> new Track(id, isStep(id) ? MineimatorRecording.ofChoice(node) : MineimatorRecording.ofNumber(node, getTolerance(id)))).toList());
            this.shown.add(new BitSet());
        }
    }

    private static boolean isStep(String id)
    {
        return EffectsParameters.isChoice(id) || id.equals(EffectsClip.SORT_INVERT) || id.equals(EffectsClip.OUTLINE_NORMAL);
    }

    private static double getTolerance(String id)
    {
        if (id.equals(EffectsClip.GRADE_HUE) || id.equals(EffectsClip.LETTERBOX_ROTATION))
        {
            return 0.25D;
        }

        /* These are small numbers: a bit of them is a lot */
        boolean fine = id.equals(EffectsClip.HEAT_STRENGTH) || id.equals(EffectsClip.LETTERBOX_SIZE) || id.equals(EffectsClip.ABERRATION_STRENGTH) || id.equals(EffectsClip.FOCUS_FSTOP);

        return fine ? 0.0005D : 0.005D;
    }

    /** Saves the effects at the frame the scene is at. */
    void record()
    {
        for (int i = 0; i < EFFECTS.size(); i++)
        {
            Effect effect = EFFECTS.get(i);
            boolean on = this.node.is(effect.toggle);
            double[] values = effect.values.apply(this.node);

            if (effect.toggle == MineimatorValue.CAM_LIGHT_MANAGEMENT)
            {
                values = on ? values : new double[] {this.exposure};
                on = values[0] != 0D;
            }

            this.shown.get(i).set(this.frames, on);

            for (int j = 0; j < values.length; j++)
            {
                String id = effect.ids.get(j);
                double value = !on && j < effect.strengths ? 0D : values[j];

                if (id.equals(EffectsClip.HEAT_SPEED))
                {
                    /* There it counts ten frames, and here a second */
                    value *= this.tempo / 10D;
                }

                this.tracks.get(i).get(j).recording.add(Math.max(EffectsParameters.min(id), Math.min(EffectsParameters.max(id), value)));
            }
        }

        for (int i = 0; i < TINTS.size(); i++)
        {
            int color = TINTS.get(i).value.applyAsInt(this.node);

            this.tints.get(i).recording.add(MineimatorMath.channel(color, 16) / 255D, MineimatorMath.channel(color, 8) / 255D, MineimatorMath.channel(color, 0) / 255D, 1D);
        }

        this.frames += 1;
    }

    /** The amounts of the effects that are on at some frame of a part of the project. */
    public List<Track> getTracks(int from, int to)
    {
        List<Track> used = new ArrayList<>();

        for (int i = 0; i < EFFECTS.size(); i++)
        {
            if (this.isShown(i, from, to))
            {
                used.addAll(this.tracks.get(i));
            }
        }

        return used;
    }

    /** The colors of the effects that are on at some frame of a part of the project. */
    public List<Track> getColors(int from, int to)
    {
        List<Track> used = new ArrayList<>();

        for (int i = 0; i < EFFECTS.size(); i++)
        {
            for (int j = 0; j < TINTS.size(); j++)
            {
                if (TINTS.get(j).toggle == EFFECTS.get(i).toggle && this.isShown(i, from, to))
                {
                    used.add(this.tints.get(j));
                }
            }
        }

        return used;
    }

    private boolean isShown(int effect, int from, int to)
    {
        int next = this.shown.get(effect).nextSetBit(from);

        return next >= 0 && next <= to;
    }

    /** How many times wider the camera has to see for the lens to show the same. */
    double getZoom()
    {
        if (!this.node.is(MineimatorValue.CAM_DISTORT))
        {
            return 1D;
        }

        /* A fisheye of this mod makes the middle smaller so the picture has no empty corners */
        return (1D + Math.max(0D, getDistortion(this.node)) * 0.5D) / Math.max(0.01D, this.node.get(MineimatorValue.CAM_DISTORT_ZOOM_AMOUNT));
    }

    /** There the blur is the widest where the fade ends, and here the aperture is the one that does the same. */
    private static double[] getFocus(MineimatorNode node)
    {
        double distance = Math.max(node.get(MineimatorValue.CAM_DOF_DEPTH) / MineimatorPlacement.BLOCK, EffectsParameters.min(EffectsClip.FOCUS_DISTANCE));
        double sharp = node.get(MineimatorValue.CAM_DOF_RANGE) / MineimatorPlacement.BLOCK;
        double end = distance + sharp + node.get(MineimatorValue.CAM_DOF_FADE_SIZE) / MineimatorPlacement.BLOCK;
        float fov = (float) Math.max(1D, node.get(MineimatorValue.CAM_FOV));

        return new double[] {
            node.get(MineimatorValue.CAM_DOF_BLUR_SIZE) / FocusMigration.WIDEST,
            distance,
            sharp,
            FocusMigration.getAperture(distance, sharp, end, fov, CameraLens.DEFAULT_SENSOR, ASPECT)
        };
    }

    /** There a color over the threshold shines whole, and here only what is over it: a white one is the same. */
    private static double[] getBloom(MineimatorNode node)
    {
        double threshold = Math.max(0D, node.get(MineimatorValue.CAM_BLOOM_THRESHOLD));
        double linear = threshold <= 0.04045D ? threshold / 12.92D : Math.pow((threshold + 0.055D) / 1.055D, 2.4D);

        return new double[] {
            node.get(MineimatorValue.CAM_BLOOM_INTENSITY) / Math.max(0.05D, 1D - linear),
            threshold,
            getBloomRadius(node.get(MineimatorValue.CAM_BLOOM_RADIUS) * SPREAD)
        };
    }

    /** The radius whose levels, each one twice as wide as the one before, are as wide on average as a blur of some pixels. */
    static double getBloomRadius(double pixels)
    {
        double low = 0D;
        double high = 1D;

        for (int i = 0; i < 20; i++)
        {
            double radius = (low + high) / 2D;
            double sum = 0D;

            for (int level = 0; level < LEVELS; level++)
            {
                double weight = Math.pow(radius, level) * (level == LEVELS - 1 ? 1D : 1D - radius);
                double width = 1.3D * (1 << level);

                sum += weight * width * width;
            }

            if (sum < pixels * pixels)
            {
                low = radius;
            }
            else
            {
                high = radius;
            }
        }

        return (low + high) / 2D;
    }

    /** Halfway to the edge of the picture the red and the blue are as far from each other as there. */
    private static double[] getAberration(MineimatorNode node)
    {
        return new double[] {Math.abs(node.get(MineimatorValue.CAM_CA_RED_OFFSET) - node.get(MineimatorValue.CAM_CA_BLUE_OFFSET)) * 0.25D};
    }

    /** The edges of the picture go to the same place. */
    private static double getDistortion(MineimatorNode node)
    {
        double amount = node.get(MineimatorValue.CAM_DISTORT_AMOUNT);
        double distortion = amount < 0D ? -2D * amount : -4D * (1D / Math.max(0.1D, 1D - 0.5D * amount) - 1D);

        return Math.max(-1D, Math.min(1D, distortion));
    }

    /** The same, but the burn, which there has a color, is gray. */
    private static double[] getGrade(MineimatorNode node)
    {
        double contrast = node.get(MineimatorValue.CAM_CONTRAST);
        int burn = node.color(MineimatorValue.CAM_COLOR_BURN);
        double gray = (MineimatorMath.channel(burn, 16) + MineimatorMath.channel(burn, 8) + MineimatorMath.channel(burn, 0)) / 765D;

        return new double[] {
            /* The brightness goes before the contrast here and after it there */
            node.get(MineimatorValue.CAM_BRIGHTNESS) / Math.max(0.01D, 1D + contrast),
            contrast,
            node.get(MineimatorValue.CAM_SATURATION) - 1D,
            node.get(MineimatorValue.CAM_VIBRANCE),
            Math.min(0.99D, 1D - gray),
            /* Its circle of colors turns the other way */
            Math.IEEEremainder(-node.get(MineimatorValue.CAM_COLOR_HUE) * 100D, 360D),
            node.is(MineimatorValue.CAM_COLOR_INVERT) ? node.get(MineimatorValue.CAM_COLOR_INVERT_INTENSITY) : 0D
        };
    }

    /** There the noise only adds light, and here it takes it too. */
    private static double[] getGrain(MineimatorNode node)
    {
        return new double[] {Math.abs(node.get(MineimatorValue.CAM_GRAIN_STRENGTH)) / 2D, node.get(MineimatorValue.CAM_GRAIN_SIZE)};
    }

    /** Here it always ends at the corners. */
    private static double[] getVignette(MineimatorNode node)
    {
        double end = node.get(MineimatorValue.CAM_VIGNETTE_RADIUS);
        double softness = Math.max(0.005D, Math.min(1D, node.get(MineimatorValue.CAM_VIGNETTE_SOFTNESS)));
        double strength = node.get(MineimatorValue.CAM_VIGNETTE_STRENGTH);

        if (end < CORNER)
        {
            /* It covers the corners: the middle of the fade is the same */
            return new double[] {strength, 2D - 2D * (end - softness / 2D) / CORNER};
        }

        double corner = Math.max(0D, Math.min(1D, (CORNER - end + softness) / softness));

        return new double[] {strength * corner * corner * (3D - 2D * corner), 1D - (end - softness) / CORNER};
    }

    private static double[] getLight(MineimatorNode node)
    {
        return new double[] {getStops(node.get(MineimatorValue.CAM_EXPOSURE), node.get(MineimatorValue.CAM_GAMMA))};
    }

    /** The gamma there goes in and out, so it does not make the picture any lighter: it only says how much the exposure does. */
    private static double getStops(double exposure, double gamma)
    {
        return Math.log(Math.max(0.001D, exposure)) / Math.log(2D) * MineimatorValue.CAM_GAMMA.fallback / Math.max(0.1D, gamma);
    }

    /** There they are as thick as half the picture before they are seen. */
    private static double[] getBars(MineimatorNode node)
    {
        return new double[] {
            node.get(MineimatorValue.CAM_BLACK_LINES_SIZE) - 0.5D,
            Math.IEEEremainder(node.get(MineimatorValue.CAM_BLACK_LINES_ROTATION), 360D),
            node.get(MineimatorValue.CAM_BLACK_LINES_OFFSET_Y) / 100D
        };
    }

    /** Both have the same waves. */
    private static double[] getHeat(MineimatorNode node)
    {
        return new double[] {
            node.get(MineimatorValue.CAM_HEAT_DISTORTION_STRENGTH) / 100D,
            node.get(MineimatorValue.CAM_HEAT_DISTORTION_SPEED),
            node.get(MineimatorValue.CAM_HEAT_DISTORTION_SCALE)
        };
    }

    private static double[] getPixels(MineimatorNode node)
    {
        return new double[] {1D, node.get(MineimatorValue.CAM_VERTEX_SNAP_AMOUNT)};
    }

    /** The same picture, as the two that follow. */
    /** A color that is kept as a number, with the blue first. */
    private static int getNumbered(MineimatorNode node, MineimatorValue value)
    {
        return Integer.reverseBytes(node.color(value)) >>> 8;
    }

    private static double[] getCartoon(MineimatorNode node)
    {
        return new double[] {
            1D,
            node.get(MineimatorValue.CAM_CARTOONIZE_RADIUS),
            node.get(MineimatorValue.CAM_CARTOONIZE_COLOR_LEVELS),
            node.get(MineimatorValue.CAM_CARTOONIZE_BRIGHTNESS),
            node.get(MineimatorValue.CAM_CARTOONIZE_CONTRAST),
            node.get(MineimatorValue.CAM_CARTOONIZE_EDGE_STRENGTH),
            node.get(MineimatorValue.CAM_CARTOONIZE_DOT_INTENSITY),
            node.get(MineimatorValue.CAM_CARTOONIZE_DOT_SIZE),
            node.get(MineimatorValue.CAM_CARTOONIZE_DOT_SOFTNESS)
        };
    }

    private static double[] getOutline(MineimatorNode node)
    {
        return new double[] {
            node.get(MineimatorValue.CAM_OUTLINE_STRENGTH),
            node.get(MineimatorValue.CAM_OUTLINE_RADIUS),
            node.get(MineimatorValue.CAM_OUTLINE_DEPTH_THRESHOLD) * 100D,
            node.get(MineimatorValue.CAM_OUTLINE_DEPTH_THRESHOLD_FADE) * 100D,
            node.is(MineimatorValue.CAM_OUTLINE_NORMAL) ? 1D : 0D,
            node.get(MineimatorValue.CAM_OUTLINE_NORMAL_THRESHOLD),
            node.get(MineimatorValue.CAM_OUTLINE_NORMAL_THRESHOLD_FADE),
            Math.max(0, BLENDS.indexOf(node.text(MineimatorValue.CAM_OUTLINE_BLEND_MODE)))
        };
    }

    private static double[] getSorting(MineimatorNode node)
    {
        double low = node.get(MineimatorValue.CAM_PIXEL_SORT_THRESHOLD_LOW);
        double high = node.get(MineimatorValue.CAM_PIXEL_SORT_THRESHOLD_HIGH);
        double length = node.get(MineimatorValue.CAM_PIXEL_SORT_LENGTH);

        return new double[] {
            length >= 1D && high >= low ? 1D : 0D,
            length,
            node.get(MineimatorValue.CAM_PIXEL_SORT_DIRECTION),
            node.get(MineimatorValue.CAM_PIXEL_SORT_MODE),
            low,
            high,
            node.is(MineimatorValue.CAM_PIXEL_SORT_INVERT) ? 1D : 0D
        };
    }

    private static double[] getTape(MineimatorNode node)
    {
        double strength = Math.max(node.get(MineimatorValue.CAM_VHS_DISTORTION), node.get(MineimatorValue.CAM_VHS_SCANLINES));

        return new double[] {Math.max(strength, Math.max(node.get(MineimatorValue.CAM_VHS_NOISE), node.get(MineimatorValue.CAM_VHS_CHROMA_SHIFT)))};
    }
}
