package mchorse.bbs_mod.camera.clips.effects;

import mchorse.bbs_mod.camera.CameraLens;
import mchorse.bbs_mod.camera.values.ValueChannels;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.Map;
import java.util.TreeSet;
import java.util.function.DoubleUnaryOperator;

/**
 * Turns the depth of field that clips had before into the one of the camera. The old one had no lens: it was sharp over a range, and then faded
 * to its whole blur, with distances that went from 0 to 1.
 */
public final class FocusMigration
{
    public static final String OLD_CATEGORY = "dof";
    /** The widest blur of the focus of the camera, as a part of the height of the picture. The same number is in {@code camera_focus.fsh}. */
    public static final double WIDEST = 0.04D;

    private static final String OLD_STRENGTH = "dof.strength";
    private static final String OLD_DISTANCE = "dof.focus_distance";
    private static final String OLD_RANGE = "dof.focus_range";
    private static final String OLD_AUTOFOCUS = "dof.autofocus";
    /** What the modifiers over a track of the old one are moved to. The others were in other units. */
    private static final Map<String, String> TRACKS = Map.of(OLD_STRENGTH, EffectsClip.FOCUS_STRENGTH, OLD_AUTOFOCUS, EffectsClip.FOCUS_AUTOFOCUS);

    private static final double DISTANCE = 0.15D;
    private static final double RANGE = 0.08D;
    /** The widest old blur: 22 pixels of a picture 1080 high. */
    private static final double BLUR = 22D / 1080D;
    /** The far plane the old distances were read with, and the one of the game with a render distance of 12 chunks, in blocks. */
    private static final double FAR = 160D;
    private static final double GAME_FAR = 768D;
    private static final double FARTHEST = 0.98D;
    /** The lens is not known here: the one of the game by default, for a picture of 16 by 9. */
    private static final float FOV = 70F;
    private static final float ASPECT = 16F / 9F;
    private static final double BLOCK = 1000D;

    private FocusMigration()
    {}

    /** @return whether the old one is now the focus of the camera: it is not when nothing used it, or when that focus was in use too */
    public static boolean migrate(ValueChannels channels)
    {
        KeyframeChannel<Double> strength = getChannel(channels, OLD_STRENGTH);
        boolean used = isUsed(strength) && !isUsed(getChannel(channels, EffectsClip.FOCUS_STRENGTH));

        if (used)
        {
            KeyframeChannel<Double> distance = getChannel(channels, OLD_DISTANCE);
            KeyframeChannel<Double> range = getChannel(channels, OLD_RANGE);
            KeyframeChannel<Double> autofocus = getChannel(channels, OLD_AUTOFOCUS);

            copy(channels, EffectsClip.FOCUS_STRENGTH, strength, (value) -> value * BLUR / WIDEST);
            copy(channels, EffectsClip.FOCUS_DISTANCE, orConstant(distance, DISTANCE), FocusMigration::getBlocks);

            if (autofocus != null && !autofocus.isEmpty())
            {
                copy(channels, EffectsClip.FOCUS_AUTOFOCUS, autofocus, DoubleUnaryOperator.identity());
            }

            KeyframeChannel<Double> sharp = replace(channels, EffectsClip.FOCUS_SHARP);
            KeyframeChannel<Double> fstop = replace(channels, EffectsClip.FOCUS_FSTOP);
            TreeSet<Float> ticks = new TreeSet<>();

            collectTicks(distance, ticks);
            collectTicks(range, ticks);

            if (ticks.isEmpty())
            {
                ticks.add(0F);
            }

            for (float tick : ticks)
            {
                double[] lens = getLens(sample(distance, tick, DISTANCE), sample(range, tick, RANGE));

                sharp.insert(tick, lens[0]);
                fstop.insert(tick, lens[1]);
            }
        }

        for (String id : new String[] {OLD_STRENGTH, OLD_DISTANCE, OLD_RANGE, OLD_AUTOFOCUS})
        {
            if (channels.get(id) instanceof KeyframeChannel<?> channel)
            {
                channels.removeChannel(channel);
            }
        }

        return used;
    }

    /** Moves the modifiers of the clips from the tracks of the old one. */
    public static void migrate(ModifierStack modifiers)
    {
        for (Modifier modifier : modifiers.getAllTyped())
        {
            for (BaseValue value : modifier.replayBindings.getAll())
            {
                if (value instanceof ModifierReplayBinding binding && binding.isClipNumericTrack())
                {
                    String track = TRACKS.get(binding.targetPath.get());

                    if (track != null)
                    {
                        binding.targetPath.set(track);
                    }
                }
            }
        }
    }

    /** The blocks to what an old distance was. */
    public static double getBlocks(double distance)
    {
        double part = Math.max(EffectsParameters.min(EffectsClip.FOCUS_DISTANCE) / FAR, Math.min(distance, FARTHEST));

        return FAR / (1D / part - 1D + FAR / GAME_FAR);
    }

    /** @return the blocks that stay sharp and the aperture, for an old distance and range */
    private static double[] getLens(double distance, double range)
    {
        double half = Math.max(0.002D, range * 0.5D);
        double outer = half + Math.max(0.015D, range * 1.6D + 0.04D);
        double blocks = getBlocks(distance);
        double sharp = getBlocks(distance + half) - blocks;

        return new double[] {sharp, getAperture(blocks, sharp, getBlocks(distance + outer), FOV, CameraLens.DEFAULT_SENSOR, ASPECT)};
    }

    /**
     * The aperture that gives the widest blur at a distance.
     *
     * @param sharp blocks around the focus that stay sharp
     * @param end where the blur has to be the widest, in blocks from the camera
     */
    public static double getAperture(double distance, double sharp, double end, float fov, float sensor, float aspect)
    {
        double focalLength = CameraLens.toFocalLength(fov, sensor, aspect);
        double focus = Math.max(distance - focalLength / BLOCK, focalLength / BLOCK);
        double opening = WIDEST * focus * end / Math.max(end - distance - sharp, 0.01D);
        double fstop = focalLength * focalLength / (2D * CameraLens.getSensorHeight(sensor, aspect) * opening * BLOCK);

        return Math.max(EffectsParameters.min(EffectsClip.FOCUS_FSTOP), Math.min(EffectsParameters.max(EffectsClip.FOCUS_FSTOP), fstop));
    }

    private static boolean isUsed(KeyframeChannel<Double> strength)
    {
        return strength != null && strength.getKeyframes().stream().anyMatch((keyframe) -> keyframe.getValue() > 0D);
    }

    @SuppressWarnings("unchecked")
    private static KeyframeChannel<Double> getChannel(ValueChannels channels, String id)
    {
        return channels.get(id) instanceof KeyframeChannel<?> channel ? (KeyframeChannel<Double>) channel : null;
    }

    private static KeyframeChannel<Double> replace(ValueChannels channels, String id)
    {
        KeyframeChannel<Double> old = getChannel(channels, id);

        if (old != null)
        {
            channels.removeChannel(old);
        }

        return channels.addChannel(id);
    }

    private static KeyframeChannel<Double> orConstant(KeyframeChannel<Double> channel, double value)
    {
        if (channel != null && !channel.isEmpty())
        {
            return channel;
        }

        ValueChannels temporary = new ValueChannels("");
        KeyframeChannel<Double> constant = temporary.addChannel("constant");

        constant.insert(0F, value);

        return constant;
    }

    private static void copy(ValueChannels channels, String id, KeyframeChannel<Double> from, DoubleUnaryOperator convert)
    {
        KeyframeChannel<Double> channel = replace(channels, id);

        channel.fromData(from.toData());

        for (Keyframe<Double> keyframe : channel.getKeyframes())
        {
            double value = keyframe.getValue();
            double converted = convert.applyAsDouble(value);

            /* The handles are as far from the keyframe as the values they are at */
            keyframe.ly = (float) (convert.applyAsDouble(value + keyframe.ly) - converted);
            keyframe.ry = (float) (convert.applyAsDouble(value + keyframe.ry) - converted);
            keyframe.setValue(converted);
        }
    }

    private static void collectTicks(KeyframeChannel<Double> channel, TreeSet<Float> ticks)
    {
        if (channel != null)
        {
            channel.getKeyframes().forEach((keyframe) -> ticks.add(keyframe.getTick()));
        }
    }

    private static double sample(KeyframeChannel<Double> channel, float tick, double fallback)
    {
        return channel == null || channel.isEmpty() ? fallback : channel.interpolate(tick);
    }
}
