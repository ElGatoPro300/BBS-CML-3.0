package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.Set;
import java.util.TreeSet;
import java.util.function.BooleanSupplier;

/** A number that is 1 only during the tick at which its object gets to a keyframe that asks for something. */
final class MineimatorPulse implements MineimatorTrack<Float>
{
    private final MineimatorNode node;
    private final MineimatorProject project;
    private final BaseValueBasic<Float> property;
    private final BooleanSupplier asks;
    private final MineimatorRecording recording;
    private final Set<Integer> ticks = new TreeSet<>();

    MineimatorPulse(MineimatorNode node, MineimatorProject project, BaseValueBasic<Float> property, BooleanSupplier asks)
    {
        this.node = node;
        this.project = project;
        this.property = property;
        this.asks = asks;
        this.recording = MineimatorRecording.ofChoice(node);
    }

    boolean isEmpty()
    {
        return this.ticks.isEmpty();
    }

    /** What the property has as a track: the form by itself asks for nothing. */
    void write(KeyframeChannel<Float> channel)
    {
        if (!this.ticks.contains(0))
        {
            this.insert(channel, 0, 0F);
        }

        for (int tick : this.ticks)
        {
            this.insert(channel, tick, 1F);

            if (!this.ticks.contains(tick + 1))
            {
                this.insert(channel, tick + 1, 0F);
            }
        }
    }

    private void insert(KeyframeChannel<Float> channel, int tick, float value)
    {
        channel.get(channel.insert(tick, value)).getInterpolation().setInterp(Interpolations.CONST);
    }

    @Override
    public BaseValueBasic<Float> getProperty()
    {
        return this.property;
    }

    @Override
    public MineimatorRecording getRecording()
    {
        return this.recording;
    }

    @Override
    public void record()
    {
        if (this.node.isAtKeyframe() && this.asks.getAsBoolean())
        {
            this.ticks.add(Math.round(this.project.toTick(this.node.getKeyframeFrame())));
        }
    }

    @Override
    public Float create(double[] value)
    {
        return 0F;
    }
}
