package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.ui.framework.elements.input.keyframes.TrackpadRecorder;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

/** The editor of a track of a whole number that does not fit an int (the seed of an effect, a mob data entry). */
public class UILongKeyframeFactory extends UINumericKeyframeFactory<Long>
{
    public UILongKeyframeFactory(Keyframe<Long> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);
        this.value.integer();
    }

    @Override
    protected double getNumericValue(Long value)
    {
        return value;
    }

    @Override
    protected void setKeyframeValue(double value)
    {
        this.keyframe.setValue((long) value);
    }

    @Override
    protected TrackpadRecorder.ValueConverter createValueConverter()
    {
        return (value) -> (long) value;
    }
}
