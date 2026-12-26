package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/** A property of a form that jumps from one value to another: a texture, a text... */
final class MineimatorChoice<T> implements MineimatorTrack<T>
{
    private final BaseValueBasic<T> property;
    /** The place in the list of texts of the one of each frame. */
    private final MineimatorRecording recording;
    private final Supplier<String> source;
    private final Function<String, T> values;
    private final List<String> texts = new ArrayList<>();

    /**
     * @param source what the project says at the frame it is at
     * @param values what the property is for it
     */
    MineimatorChoice(MineimatorNode node, BaseValueBasic<T> property, Supplier<String> source, Function<String, T> values)
    {
        this.property = property;
        this.recording = MineimatorRecording.ofChoice(node);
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
        String text = this.source.get();

        if (!this.texts.contains(text))
        {
            this.texts.add(text);
        }

        this.recording.add(this.texts.indexOf(text));
    }

    @Override
    public T create(double[] value)
    {
        return this.values.apply(this.texts.get((int) value[0]));
    }
}
