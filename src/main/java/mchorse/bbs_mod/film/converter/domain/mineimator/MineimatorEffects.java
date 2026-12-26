package mchorse.bbs_mod.film.converter.domain.mineimator;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.camera.clips.effects.EffectsParameters;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.function.Function;

/**
 * The effects of a camera of a project as the amounts of the effects of this mod. Every one is drawn in another way here, so an
 * amount is the one that looks the most like it: the comments say where the two are the same.
 */
public final class MineimatorEffects
{
    /** The height of the picture, in pixels, that the sizes are for: here some do not follow the picture. */
    private static final double HEIGHT = 1080D;
    /** The distance, in units, that the depth of field of this mod counts as 1. */
    private static final double FAR = 160D * MineimatorPlacement.BLOCK;
    /** The widest blur of the depth of field, in pixels. */
    private static final double BLUR = 22D;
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

    /** An amount over the project. */
    public record Track(String id, MineimatorRecording recording)
    {}

    private static final List<Effect> EFFECTS = List.of(
        new Effect(MineimatorValue.CAM_DOF, List.of(EffectsClip.DOF_STRENGTH, EffectsClip.DOF_FOCUS_DISTANCE, EffectsClip.DOF_FOCUS_RANGE), 1, MineimatorEffects::getFocus),
        new Effect(MineimatorValue.CAM_BLOOM, List.of(EffectsClip.BLOOM_STRENGTH, EffectsClip.BLOOM_THRESHOLD, EffectsClip.BLOOM_RADIUS), 1, MineimatorEffects::getBloom),
        new Effect(MineimatorValue.CAM_CA, List.of(EffectsClip.ABERRATION_STRENGTH), 1, MineimatorEffects::getAberration),
        new Effect(MineimatorValue.CAM_DISTORT, List.of(EffectsClip.LENS_DISTORTION), 1, (node) -> new double[] {getDistortion(node)}),
        new Effect(MineimatorValue.CAM_COLOR_CORRECTION, List.of(
            EffectsClip.GRADE_BRIGHTNESS, EffectsClip.GRADE_CONTRAST, EffectsClip.GRADE_SATURATION, EffectsClip.GRADE_VIBRANCE, EffectsClip.GRADE_LEVELS_BLACK
        ), 5, MineimatorEffects::getGrade),
        new Effect(MineimatorValue.CAM_GRAIN, List.of(EffectsClip.GRAIN_STRENGTH, EffectsClip.GRAIN_SIZE), 1, MineimatorEffects::getGrain),
        new Effect(MineimatorValue.CAM_VIGNETTE, List.of(EffectsClip.VIGNETTE_STRENGTH, EffectsClip.VIGNETTE_SMOOTHNESS), 1, MineimatorEffects::getVignette),
        new Effect(MineimatorValue.CAM_VHS, List.of(EffectsClip.VHS_STRENGTH), 1, MineimatorEffects::getTape)
    );

    private final MineimatorNode node;
    /** The amounts of each effect. */
    private final List<List<Track>> tracks = new ArrayList<>();
    /** The frames where each effect is on. */
    private final List<BitSet> shown = new ArrayList<>();
    private final MineimatorRecording vignette;
    private int frames;

    MineimatorEffects(MineimatorNode node)
    {
        this.node = node;
        this.vignette = MineimatorRecording.ofTint(node);

        for (Effect effect : EFFECTS)
        {
            this.tracks.add(effect.ids.stream().map((id) -> new Track(id, MineimatorRecording.ofNumber(node, getTolerance(id)))).toList());
            this.shown.add(new BitSet());
        }
    }

    private static double getTolerance(String id)
    {
        /* These are small numbers: a bit of them is a lot */
        boolean fine = id.equals(EffectsClip.ABERRATION_STRENGTH) || id.equals(EffectsClip.DOF_FOCUS_DISTANCE) || id.equals(EffectsClip.DOF_FOCUS_RANGE);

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

            this.shown.get(i).set(this.frames, on);

            for (int j = 0; j < values.length; j++)
            {
                String id = effect.ids.get(j);
                double value = !on && j < effect.strengths ? 0D : values[j];

                this.tracks.get(i).get(j).recording.add(Math.max(EffectsParameters.min(id), Math.min(EffectsParameters.max(id), value)));
            }
        }

        int color = this.node.color(MineimatorValue.CAM_VIGNETTE_COLOR);

        this.vignette.add(MineimatorMath.channel(color, 16) / 255D, MineimatorMath.channel(color, 8) / 255D, MineimatorMath.channel(color, 0) / 255D, 1D);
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

    /** The color of the vignette, or {@code null} when it is off in that part. */
    public MineimatorRecording getVignetteColor(int from, int to)
    {
        for (int i = 0; i < EFFECTS.size(); i++)
        {
            if (EFFECTS.get(i).toggle == MineimatorValue.CAM_VIGNETTE && this.isShown(i, from, to))
            {
                return this.vignette;
            }
        }

        return null;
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

    /** There what is within the range is sharp, and then it fades; here the fade is wider the wider the range is. The middle of the fade is the same. */
    private static double[] getFocus(MineimatorNode node)
    {
        double middle = (node.get(MineimatorValue.CAM_DOF_RANGE) + node.get(MineimatorValue.CAM_DOF_FADE_SIZE) / 2D) / FAR;

        return new double[] {
            node.get(MineimatorValue.CAM_DOF_BLUR_SIZE) * HEIGHT / BLUR,
            node.get(MineimatorValue.CAM_DOF_DEPTH) / FAR,
            (middle - 0.02D) / 1.3D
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
            Math.min(0.99D, 1D - gray)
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

    private static double[] getTape(MineimatorNode node)
    {
        double strength = Math.max(node.get(MineimatorValue.CAM_VHS_DISTORTION), node.get(MineimatorValue.CAM_VHS_SCANLINES));

        return new double[] {Math.max(strength, Math.max(node.get(MineimatorValue.CAM_VHS_NOISE), node.get(MineimatorValue.CAM_VHS_CHROMA_SHIFT)))};
    }
}
