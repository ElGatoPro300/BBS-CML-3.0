package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.utils.EventPropagation;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;

public abstract class UIFormPanel <T extends Form> extends UIElement
{
    protected UIForm editor;
    protected T form;

    public UIScrollView options;

    public UIFormPanel(UIForm editor)
    {
        this.editor = editor;

        /* The empty part of a panel must not let a click through to the viewport behind it, which would pick the form drawn there and reset the editor to its first panel */
        this.mouseEventPropagataion(EventPropagation.BLOCK_INSIDE);

        this.options = UI.scrollView(UIConstants.MARGIN, UIConstants.SCROLL_PADDING);
        this.options.scroll.cancelScrolling();
        this.options.full(this);

        this.add(this.options);
    }

    public void startEdit(T form)
    {
        this.form = form;
    }

    public void finishEdit()
    {}

    public void pickBone(String bone)
    {}
}
