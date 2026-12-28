package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;

import java.util.function.DoubleSupplier;
import java.util.function.Function;
import java.util.function.Supplier;

/** A property of a form that is made of the numbers of a recording. */
final class MineimatorRecorded<T> implements MineimatorTrack<T>
{
    private final BaseValueBasic<T> property;
    private final MineimatorRecording recording;
    private final Supplier<double[]> source;
    private final Function<double[], T> values;

    /** A number that goes from one keyframe to the next. */
    static MineimatorRecorded<Float> ofNumber(MineimatorNode node, BaseValueBasic<Float> property, double tolerance, DoubleSupplier source)
    {
        return new MineimatorRecorded<>(property, MineimatorRecording.ofNumber(node, tolerance), () -> new double[] {source.getAsDouble()}, (value) -> (float) value[0]);
    }

    /** A number that jumps at a keyframe. */
    static MineimatorRecorded<Float> ofStep(MineimatorNode node, BaseValueBasic<Float> property, DoubleSupplier source)
    {
        return new MineimatorRecorded<>(property, MineimatorRecording.ofChoice(node), () -> new double[] {source.getAsDouble()}, (value) -> (float) value[0]);
    }

    MineimatorRecorded(BaseValueBasic<T> property, MineimatorRecording recording, Supplier<double[]> source, Function<double[], T> values)
    {
        this.property = property;
        this.recording = recording;
        this.source = source;
        this.values = values;
    }

    @Override
    public BaseValueBasic<T> getProperty()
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
        this.recording.add(this.source.get());
    }

    @Override
    public T create(double[] value)
    {
        return this.values.apply(value);
    }
}
