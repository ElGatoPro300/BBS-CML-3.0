package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextarea;
import mchorse.bbs_mod.ui.framework.elements.input.text.utils.TextLine;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.function.Consumer;

/** Edits a keyframe of the single NBT track of a mob, whose whole NBT is one text. */
public class UINbtTextKeyframeFactory extends UIKeyframeFactory<String>
{
    private static final int HEIGHT = 160;

    public UINbtTextKeyframeFactory(Keyframe<String> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        this.scroll.add(textarea(keyframe.getValue(), this::setValue));
    }

    /** A field for NBT text, which is written in several lines. */
    static UITextarea<TextLine> textarea(String text, Consumer<String> callback)
    {
        UITextarea<TextLine> area = new UITextarea<>(callback);

        area.background().h(HEIGHT);
        area.wrap();
        area.setText(text);

        return area;
    }
}
