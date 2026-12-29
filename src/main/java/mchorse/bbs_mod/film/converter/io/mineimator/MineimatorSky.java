package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.camera.clips.misc.CurveClip;
import mchorse.bbs_mod.camera.clips.misc.SkyCurves;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorAir;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorDaylight;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorScene;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorValue;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.shaders.ShaderCurveCatalog;

import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/** The sky of a project, as a clip of curves over the whole film: without it, the world has its own again. */
final class MineimatorSky
{
    private static final Link CURVE = Link.bbs("curve");
    /** The curve of the sun counts thousands of ticks. */
    private static final double UNIT = 1000D;
    /** A third of a degree. */
    private static final double TIME = 0.02D;
    private static final double TURN = 0.3D;
    private static final double LENGTH = 0.05D;
    private static final double SIZE = 0.01D;
    /** How big the sun and the moon of a project are next to the ones of the game. */
    private static final double SUN = 0.587D;
    private static final double MOON = 0.881D;
    private static final double DRIFT = 0.2D;
    private static final double BLOCK = 16D;
    /** The distance of a fog that nobody sees. */
    private static final double FAR = 100000D;
    /** What the fog of a new project has, in blocks, which is further than what the game shows. */
    private static final double FOG_DISTANCE = 625D;
    private static final double FOG_SIZE = 125D;
    /** The sun of the game goes from the east to the west, and the one of a project from the south to the north. */
    private static final double SUN_TURN = -90D;

    private final MineimatorScene scene;
    private final MineimatorProject project;
    private final Vector3d origin;
    private final Link picture;
    private final double shape;
    private final List<Curve> curves = new ArrayList<>();
    private MineimatorAir air;
    private double delay;
    private int frames;

    /** @param origin where the project is in the world */
    MineimatorSky(MineimatorScene scene, MineimatorCameras cameras, MineimatorAssets assets, Vector3d origin)
    {
        this.scene = scene;
        this.project = scene.getProject();
        this.origin = origin;
        this.picture = assets.getTexture(MineimatorProjectReader.string(this.project.background(), "image", ""));
        this.shape = getShape(MineimatorProjectReader.string(this.project.background(), "image_type", ""), MineimatorProjectReader.flag(this.project.background(), "image_box_mapped", false)).ordinal();

        this.addNumber(ShaderCurveCatalog.SUN_ROTATION, TIME, null, () -> (this.getTicks() + this.delay) / UNIT);
        this.addNumber(CurveClip.SUN_PATH_ROTATION, TURN, null, () -> this.get(MineimatorValue.BG_SKY_ROTATION) + SUN_TURN);
        this.addColor(SkyCurves.SKY_COLOR, this.getNode(), false, () -> this.air.getSky());
        this.addColor(SkyCurves.STARS_COLOR, this.getNode(), true, () -> this.air.getStars());
        this.addColor(SkyCurves.FOG_COLOR, this.getNode() == null ? cameras.getNode() : this.getNode(), false, () -> this.air.getFog(cameras.getYaw()));
        this.addNumber(SkyCurves.FOG_DISTANCE, LENGTH, FOG_DISTANCE, () -> this.isOn(MineimatorValue.BG_FOG_SHOW) ? this.get(MineimatorValue.BG_FOG_DISTANCE) / BLOCK : FAR);
        this.addNumber(SkyCurves.FOG_SIZE, LENGTH, FOG_SIZE, () -> this.get(MineimatorValue.BG_FOG_SIZE) / BLOCK);
        this.addClouds();
        this.addSunAndMoon();
        this.addPicture();
    }

    private static SkyCurves.Shape getShape(String type, boolean mapped)
    {
        return switch (type)
        {
            case "box" -> mapped ? SkyCurves.Shape.UNFOLDED_BOX : SkyCurves.Shape.BOX;
            case "sphere" -> SkyCurves.Shape.SPHERE;
            default -> SkyCurves.Shape.FLAT;
        };
    }

    private void addSunAndMoon()
    {
        double phase = this.get(MineimatorValue.BG_SKY_MOON_PHASE);

        this.addNumber(SkyCurves.SUN_SIZE, SIZE, 1D, () -> SUN * this.get(MineimatorValue.BG_SKY_SUN_SCALE));
        this.addNumber(SkyCurves.SUN_ANGLE, TURN, 0D, () -> this.get(MineimatorValue.BG_SKY_SUN_ANGLE));
        this.addOpacity(SkyCurves.SUN_COLOR, 0D);
        this.addNumber(SkyCurves.MOON_SIZE, SIZE, 1D, () -> MOON * this.get(MineimatorValue.BG_SKY_MOON_SCALE));
        this.addNumber(SkyCurves.MOON_ANGLE, TURN, 0D, () -> this.get(MineimatorValue.BG_SKY_MOON_ANGLE));
        this.addOpacity(SkyCurves.MOON_COLOR, 180D);
        /* The clock already has the phase of the start */
        this.curves.add(new Curve(SkyCurves.MOON_PHASE, this.getNode() == null ? null : MineimatorRecording.ofChoice(this.getNode()),
            new double[] {phase}, () -> new double[] {this.get(MineimatorValue.BG_SKY_MOON_PHASE)}, (value) -> value[0]));
    }

    /** @param side how far from the sun it is, in degrees */
    private void addOpacity(String id, double side)
    {
        this.curves.add(new Curve(id, this.getNode() == null ? null : MineimatorRecording.ofTint(this.getNode()), new double[] {1D, 1D, 1D, 1D},
            () -> new double[] {1D, 1D, 1D, MineimatorDaylight.getOpacity(this.get(MineimatorValue.BG_SKY_TIME) + side)}, (numbers) -> MineimatorTracks.createColor(numbers, 0)));
    }

    private void addClouds()
    {
        this.curves.add(new Curve(SkyCurves.CLOUDS, this.getNode() == null ? null : MineimatorRecording.ofChoice(this.getNode()),
            new double[] {1D}, () -> new double[] {this.isOn(MineimatorValue.BG_SKY_CLOUDS_SHOW) ? 1D : 0D}, (value) -> value[0] > 0D));
        this.addColor(SkyCurves.CLOUDS_COLOR, this.getNode(), false, () -> this.air.getClouds());
        this.addNumber(SkyCurves.CLOUDS_HEIGHT, LENGTH, null, () -> this.origin.y + this.get(MineimatorValue.BG_SKY_CLOUDS_HEIGHT) / BLOCK);

        /* They move by themselves, so there is always something to record */
        this.addNumber(SkyCurves.CLOUDS_OFFSET, DRIFT, null, this::getCloudsOffset);
    }

    private void addPicture()
    {
        if (this.picture == null)
        {
            return;
        }

        double[] none = {SkyCurves.Shape.NONE.ordinal()};

        this.curves.add(new Curve(SkyCurves.PICTURE_SHAPE, this.getNode() == null ? null : MineimatorRecording.ofChoice(this.getNode()),
            none, () -> this.isOn(MineimatorValue.BG_IMAGE_SHOW) ? new double[] {this.shape} : none, (value) -> value[0]));
        this.addNumber(SkyCurves.PICTURE_ROTATION, TURN, 0D, () -> this.get(MineimatorValue.BG_IMAGE_ROTATION));
    }

    private void addNumber(String id, double tolerance, Double neutral, Supplier<Double> value)
    {
        MineimatorRecording recording = this.getNode() == null ? null : MineimatorRecording.ofNumber(this.getNode(), tolerance);

        this.curves.add(new Curve(id, recording, neutral == null ? null : new double[] {neutral}, () -> new double[] {value.get()}, (numbers) -> numbers[0]));
    }

    /**
     * @param node the object that changes it, or {@code null}
     * @param optional whether the game already has the one of a new project
     */
    private void addColor(String id, MineimatorNode node, boolean optional, Supplier<Integer> value)
    {
        MineimatorRecording recording = node == null ? null : MineimatorRecording.ofTint(node);
        double[] neutral = optional ? toNumbers(MineimatorValue.BG_NIGHT_SKY_STARS_COLOR.fallback.intValue()) : null;

        this.curves.add(new Curve(id, recording, neutral, () -> toNumbers(value.get()), (numbers) -> MineimatorTracks.createColor(numbers, 0)));
    }

    private static double[] toNumbers(int rgb)
    {
        Color color = Color.rgb(rgb);

        return new double[] {color.r, color.g, color.b, 1D};
    }

    private MineimatorNode getNode()
    {
        return this.scene.getSkyNode();
    }

    private double get(MineimatorValue value)
    {
        return this.scene.getSky(value);
    }

    private boolean isOn(MineimatorValue value)
    {
        return this.get(value) > 0D;
    }

    private double getTicks()
    {
        return MineimatorDaylight.toTicks(this.get(MineimatorValue.BG_SKY_TIME));
    }

    private double getCloudsOffset()
    {
        double time = this.frames / this.project.tempo() * 60D;

        return (this.get(MineimatorValue.BG_SKY_CLOUDS_SPEED) * (time * 0.25D + this.get(MineimatorValue.BG_SKY_TIME) * 100D) + this.get(MineimatorValue.BG_SKY_CLOUDS_OFFSET)) / BLOCK;
    }

    /** Saves the sky at the frame the scene is at. */
    void record()
    {
        this.air = new MineimatorAir(this.scene);

        if (this.frames == 0)
        {
            this.delay = MineimatorDaylight.getMoonDelay(this.getTicks(), (int) this.get(MineimatorValue.BG_SKY_MOON_PHASE));
        }

        this.curves.forEach(Curve::record);
        this.frames += 1;
    }

    void write(Film film)
    {
        CurveClip clip = (CurveClip) BBSMod.getFactoryCameraClips().create(CURVE);

        clip.tick.set(0);
        clip.duration.set(Math.max(1, Math.round(this.project.toTick(this.frames))));

        for (Curve curve : this.curves)
        {
            curve.write(clip);
        }

        /* A picture that is never shown has no shape */
        if (clip.channels.get(SkyCurves.PICTURE_SHAPE) != null)
        {
            this.getChannel(clip, SkyCurves.PICTURE).insert(0F, this.picture);
        }

        clip.layer.set(film.camera.findFreeLayer(clip));
        film.camera.addClip(clip);
    }

    @SuppressWarnings("unchecked")
    private <T> KeyframeChannel<T> getChannel(CurveClip clip, String id)
    {
        return (KeyframeChannel<T>) (clip.channels.get(id) == null ? clip.channels.addChannel(id, CurveClip.getFactory(id)) : clip.channels.get(id));
    }

    private final class Curve
    {
        private final String id;
        /** {@code null} when no object changes the sky. */
        private final MineimatorRecording recording;
        private final double[] neutral;
        private final Supplier<double[]> value;
        private final Function<double[], Object> create;
        private double[] first;
        private double[] last;
        private boolean changed;

        /** @param neutral what does not have to be written, or {@code null} to always do it */
        private Curve(String id, MineimatorRecording recording, double[] neutral, Supplier<double[]> value, Function<double[], Object> create)
        {
            this.id = id;
            this.recording = recording;
            this.neutral = neutral;
            this.value = value;
            this.create = create;
        }

        private void record()
        {
            this.last = this.value.get();
            this.first = this.first == null ? this.last : this.first;
            this.changed |= this.neutral == null || !Arrays.equals(this.neutral, this.last);

            if (this.recording != null)
            {
                this.recording.add(this.last);
            }
        }

        private void write(CurveClip clip)
        {
            if (!this.changed)
            {
                return;
            }

            KeyframeChannel<Object> channel = MineimatorSky.this.getChannel(clip, this.id);

            if (this.recording != null)
            {
                MineimatorTracks.write(channel, MineimatorSky.this.project, this.recording.getKeys(), this.create);

                return;
            }

            channel.insert(0F, this.create.apply(this.first));

            if (!Arrays.equals(this.first, this.last))
            {
                channel.insert(MineimatorSky.this.project.toTick(MineimatorSky.this.frames - 1), this.create.apply(this.last));
            }
        }
    }
}
