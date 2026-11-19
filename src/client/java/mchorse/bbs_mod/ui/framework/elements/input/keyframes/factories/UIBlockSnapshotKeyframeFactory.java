package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.film.pov.PovClientBlocks;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIBlockStateEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

/** Typed native state selection; the engine-independent channel keeps only its encoded snapshot. */
public final class UIBlockSnapshotKeyframeFactory extends UIKeyframeFactory<String>
{
    public UIBlockSnapshotKeyframeFactory(Keyframe<String> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);
        UIBlockStateEditor state = new UIBlockStateEditor(value -> this.setValue(PovClientBlocks.capture(value)));
        state.setBlockState(PovClientBlocks.resolve(keyframe.getValue()));
        this.scroll.add(state);
    }
}
