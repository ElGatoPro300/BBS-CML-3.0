package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPlacement;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorTimeline;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorValue;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.types.sound.SoundModifier;
import mchorse.bbs_mod.resources.Link;

import org.joml.Matrix4d;
import org.joml.Vector3d;

import java.util.List;
import java.util.function.Function;

/** An object that moves with a sound, which goes on doing it here: only how it moves without the sound is recorded. */
final class MineimatorBeat
{
    private static final List<String> MOVE = List.of("translate_x", "translate_y", "translate_z");
    private static final List<String> TURN = List.of("rotate_x", "rotate_y", "rotate_z");
    private static final List<String> SIZE = List.of("scale_x", "scale_y", "scale_z");

    private final MineimatorHost host;
    private final Link sound;
    private final double smoothing;
    /** What the loudest sound does, as the numbers of a transform have it: blocks, radians and how much bigger. */
    private final Vector3d move;
    private final Vector3d turn;
    private final Vector3d size;
    private final MineimatorRecording still;

    /** @param sounds the only file that an object with sounds plays, or {@code null}. Without modifiers there is nothing to do it here */
    static MineimatorBeat create(MineimatorHost host, Function<MineimatorTimeline, Link> sounds)
    {
        MineimatorNode node = host.node;
        MineimatorNode audio = node.getConstantTarget(MineimatorValue.MODIFIER_VISUALIZER_AUDIO_OBJ);
        Link sound = audio == null || host.holder != null ? null : sounds.apply(audio.timeline);
        Vector3d move = node.getConstantVector(MineimatorValue.MODIFIER_VISUALIZER_POSITION_STRENGTH_X);
        Vector3d turn = node.getConstantVector(MineimatorValue.MODIFIER_VISUALIZER_ROTATION_STRENGTH_X);
        Vector3d size = node.getConstantVector(MineimatorValue.MODIFIER_VISUALIZER_SCALE_STRENGTH_X);

        if (sound == null || !ModifiersFeatures.isEnabled() || move == null || turn == null || size == null || !(node.getConstant(MineimatorValue.MODIFIER_VISUALIZER_SMOOTHING) instanceof Number smoothing))
        {
            return null;
        }

        return new MineimatorBeat(host, sound, smoothing.doubleValue(), swap(move.div(MineimatorPlacement.BLOCK)), swap(turn.mul(Math.PI)), swap(size));
    }

    /** The height is Y here. */
    private static Vector3d swap(Vector3d vector)
    {
        return new Vector3d(vector.x, vector.z, vector.y);
    }

    private MineimatorBeat(MineimatorHost host, Link sound, double smoothing, Vector3d move, Vector3d turn, Vector3d size)
    {
        this.host = host;
        this.sound = sound;
        this.smoothing = smoothing;
        this.move = move;
        this.turn = turn;
        this.size = size;
        this.still = MineimatorRecording.ofPlace(host.node);
    }

    /** @param place where the form is from its actor, in blocks */
    void record(Matrix4d place)
    {
        double level = this.host.node.getLoudness();
        /* The modifiers move it along its own axes, then turn it and then change its size */
        Matrix4d beat = new Matrix4d().translate(new Vector3d(this.move).mul(level))
            .rotateZYX(this.turn.z * level, this.turn.y * level, this.turn.x * level)
            .scale(new Vector3d(this.size).mul(level).add(1D, 1D, 1D).max(new Vector3d(0.001D)));

        Vector3d scale = place.getScale(new Vector3d()).max(new Vector3d(0.000001D));
        Matrix4d turned = new Matrix4d(place).scale(1D / scale.x, 1D / scale.y, 1D / scale.z);
        Vector3d grown = beat.getScale(new Vector3d());

        beat.scale(1D / grown.x, 1D / grown.y, 1D / grown.z);
        this.still.addPlace(turned.mul(beat.invert()).scale(scale.div(grown)));
    }

    /** Whether it saves at least half of the keyframes: a turn and a size of one axis at once skew it, which no modifier does. */
    boolean isBetter()
    {
        return this.still.getKeys().size() * 2 <= this.host.place.getKeys().size();
    }

    MineimatorRecording getPlace()
    {
        return this.still;
    }

    void write(Form form)
    {
        this.write(form, MOVE, this.move);
        this.write(form, TURN, this.turn);
        this.write(form, SIZE, this.size);
    }

    private void write(Form form, List<String> components, Vector3d strength)
    {
        if (strength.lengthSquared() == 0D)
        {
            return;
        }

        SoundModifier modifier = new SoundModifier();

        modifier.componentMask.setSelected(components);
        modifier.source.set(this.sound);
        modifier.smoothing.set((float) this.smoothing);
        modifier.strengthX.set((float) strength.x);
        modifier.strengthY.set((float) strength.y);
        modifier.strengthZ.set((float) strength.z);
        form.modifiers.addModifier(modifier);
    }
}
