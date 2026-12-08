package mchorse.bbs_mod.modifiers.types.color;

import mchorse.bbs_mod.modifiers.color.ColorAlphaModifier;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierChoiceStrip;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/** Inspector of {@link ColorAlphaModifier}: the opacity and whether it multiplies the one the form has or sets it. */
public class UIColorAlphaModifierPanel extends UIColorModifierPanel<ColorAlphaModifier>
{
    public final UITrackpad alpha;
    public final UIModifierChoiceStrip mode;

    public UIColorAlphaModifierPanel()
    {
        super(ColorAlphaModifier.class);

        this.alpha = this.floatTrackpad("alpha", (m, v) -> m.alpha.set(v));
        this.alpha.limit(0D, 1D);
        this.mode = new UIModifierChoiceStrip((b) ->
        {
            if (this.color != null)
            {
                this.color.mode.set(b.getValue() == 1 ? "set" : "multiply");
            }
        });
        this.mode.option(Icons.REMOVE, UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_MODE_MULTIPLY);
        this.mode.option(Icons.EXCHANGE, UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_MODE_REPLACE);

        /* A tip on every option */
        this.alpha.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("color.alpha"));
        this.mode.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("color.mode"));

        this.mountLayout();
    }

    @Override
    protected void addTypeControls()
    {
        this.addTypeControl(UIModifierSections.section(
            "color.alpha", UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_SECTION_ALPHA, true,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_VAR_ALPHA, this.alpha),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_COLOR_MODE, this.mode)
        ));
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.color == null)
        {
            return;
        }

        this.alpha.setValue(this.read("alpha", this.color.alpha.get()));
        this.mode.setValue("set".equals(this.color.mode.get()) ? 1 : 0);
    }
}
