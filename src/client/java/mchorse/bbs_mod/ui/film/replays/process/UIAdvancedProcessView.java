package mchorse.bbs_mod.ui.film.replays.process;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;

class UIAdvancedProcessView extends UIElement
{
    final UITextbox expression = new UITextbox((t) -> ProcessReplaysState.INSTANCE.expression = t);
    private final UIText description = new UIText(UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS_DESCRIPTION).padding(0, 0);

    UIAdvancedProcessView()
    {
        super();

        this.expression.setText(ProcessReplaysState.INSTANCE.expression);
        this.expression.tooltip(UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS_EXPRESSION_TOOLTIP);
        this.expression.relative(this).xy(0, 0).w(1F).h(20);
        this.description.relative(this.expression).y(1F, 6).w(1F);

        this.add(this.expression, this.description);
    }
}
