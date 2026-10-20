package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

/**
 * The colour keyframe of a form track: the colour plus the "No shading" flag
 * that the form takes from the keyframe it is currently on.
 */
public class UIFormColorKeyframeFactory extends UIColorKeyframeFactory
{
    private final UIToggle noShading;

    public UIFormColorKeyframeFactory(Keyframe<Color> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        this.noShading = new UIToggle(UIKeys.FORMS_EDITORS_NOSHADING_SHADERS, (b) -> this.setNoshadingOpacity(b.getValue()));
        this.noShading.tooltip(UIKeys.FORMS_EDITORS_COLOR_NOSHADING_OPACITY_TOOLTIP);
        this.noShading.setValue(keyframe.isNoshadingOpacity());

        this.scroll.add(this.noShading.marginTop(4));
    }

    private void setNoshadingOpacity(boolean value)
    {
        this.keyframe.setNoshadingOpacity(value);

        for (UIKeyframeSheet sheet : this.editor.getGraph().getSheets())
        {
            for (Keyframe kf : sheet.selection.getSelected())
            {
                kf.setNoshadingOpacity(value);
            }
        }
    }
}
