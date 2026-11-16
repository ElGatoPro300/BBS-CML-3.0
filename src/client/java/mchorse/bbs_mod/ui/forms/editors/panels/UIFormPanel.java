package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.effects.color.ui.UIColorEffectsEditor;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;

public abstract class UIFormPanel <T extends Form> extends UIElement
{
    protected UIForm editor;
    protected T form;

    public UIScrollView options;
    private UIColorEffectsEditor colorEffects;
    private UISection colorEffectsSection;

    public UIFormPanel(UIForm editor)
    {
        this.editor = editor;

        this.options = UI.scrollView(UIConstants.MARGIN, UIConstants.SCROLL_PADDING);
        this.options.scroll.cancelScrolling();
        this.options.full(this);

        this.add(this.options);
    }

    public void startEdit(T form)
    {
        this.form = form;

        if (this == this.editor.defaultPanel && !(form instanceof ModelForm)
            && FormUtilsClient.getRenderer(form).supportsColorEffects())
        {
            if (this.colorEffects == null)
            {
                this.colorEffects = new UIColorEffectsEditor(value -> this.form.colorEffects.set(value));
                this.colorEffectsSection = new UISection(UIKeys.FORMS_EDITORS_MODEL_COLORS, this.colorEffects);
            }

            this.colorEffects.setValue(form.colorEffects.get());
            this.colorEffectsSection.removeFromParent();
            this.options.add(this.colorEffectsSection.marginTop(4));
        }
    }

    public void finishEdit()
    {}

    public void pickBone(String bone)
    {}
}
