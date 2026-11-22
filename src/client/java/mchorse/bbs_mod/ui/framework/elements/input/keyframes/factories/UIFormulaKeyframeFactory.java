package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.modifiers.ui.panel.UIFormulaBox;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

/**
 * The key of the formula track of a Math or Replace modifier: the text of the formula with the red mark of the panel. Whoever mounts
 * it (the modifiers timeline) tells the field how to judge a text, because that needs the modifier and the variables of its host.
 */
public class UIFormulaKeyframeFactory extends UIKeyframeFactory<String>
{
    public final UIFormulaBox formula;

    public UIFormulaKeyframeFactory(Keyframe<String> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        this.formula = new UIFormulaBox(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("formula"), this::commit);
        this.formula.showFormula(keyframe.getValue());

        this.scroll.add(this.formula);
    }

    /**
     * The text is committed when the field loses focus, which also happens when the editor is torn down because the selection went
     * away: with no key selected the graph has nothing to write to, so the key this editor was made for takes the text itself.
     */
    private void commit(String text)
    {
        if (this.editor.getGraph() != null && this.editor.getGraph().getSelected() != null)
        {
            this.setValue(text);

            return;
        }

        if (!text.equals(this.keyframe.getValue()))
        {
            this.keyframe.preNotify();
            this.keyframe.setValue(text);
            this.keyframe.postNotify();
        }
    }
}
