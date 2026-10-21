package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.cubic.physics.WindControl;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.pose.UIWindControlEditor;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.function.Consumer;

/** Edits selected wind keyframes without replacing their other wind parameters. */
public class UIWindKeyframeFactory extends UIKeyframeFactory<WindControl>
{
    private final UIWindControlEditor windEditor;

    public UIWindKeyframeFactory(Keyframe<WindControl> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        this.windEditor = new UIWindControlEditor(this::editWind);
        this.windEditor.setWind(keyframe.getValue());
        this.scroll.add(this.windEditor);
    }

    @Override
    public void update()
    {
        super.update();
        this.windEditor.setWind(this.keyframe.getValue());
    }

    private void editWind(Consumer<WindControl> mutation)
    {
        for (UIKeyframeSheet sheet : this.editor.getGraph().getSheets())
        {
            if (sheet.channel.getFactory() != KeyframeFactories.WIND)
            {
                continue;
            }

            for (Keyframe frame : sheet.selection.getSelected())
            {
                if (frame.getValue() instanceof WindControl wind)
                {
                    frame.preNotify();
                    mutation.accept(wind);
                    frame.postNotify();
                }
            }
        }
    }
}
