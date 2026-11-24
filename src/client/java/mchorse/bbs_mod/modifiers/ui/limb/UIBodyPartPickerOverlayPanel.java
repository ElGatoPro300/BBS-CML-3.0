package mchorse.bbs_mod.modifiers.ui.limb;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;

import java.util.function.Consumer;

/**
 * Small overlay with the read-only form tree: one click on a nested body-part
 * form picks it. The owner (root) form is not selectable.
 */
public class UIBodyPartPickerOverlayPanel extends UIOverlayPanel
{
    private final UIFormTreeSelector tree;

    public UIBodyPartPickerOverlayPanel(Form owner, Consumer<UIFormTreeSelector.Node> callback)
    {
        super(UIKeys.FORMS_EDITORS_MODIFIERS_PICK_BODY_PART);

        this.tree = new UIFormTreeSelector((node) ->
        {
            this.close();
            callback.accept(node);
        });
        this.tree.ownerSelectable(false);
        this.tree.setForm(owner, "");
        this.tree.relative(this.content).xy(6, 6).w(1F, -12).h(1F, -12);

        this.content.add(this.tree);
    }
}
