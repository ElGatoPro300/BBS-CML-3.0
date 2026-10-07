package mchorse.bbs_mod.modifiers.types.shake;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.values.UIValues;

/**
 * Inspector for {@link ShakeModifier}: shared filter chrome + amount / speed.
 */
public class UIShakeModifierPanel extends UIModifierPanel
{
    public final UITrackpad amount;
    public final UITrackpad speed;

    private ShakeModifier shake;

    public UIShakeModifierPanel()
    {
        this.amount = new UITrackpad((v) ->
        {
            if (this.shake != null)
            {
                this.shake.amount.set(v.floatValue());
            }
        });
        UIValues.resettable(this.amount, () -> this.shake == null ? null : this.shake.amount, () ->
        {
            if (this.shake != null)
            {
                this.amount.setValue(this.shake.amount.get());
            }
        });

        this.speed = new UITrackpad((v) ->
        {
            if (this.shake != null)
            {
                this.shake.speed.set(v.floatValue());
            }
        });
        UIValues.resettable(this.speed, () -> this.shake == null ? null : this.shake.speed, () ->
        {
            if (this.shake != null)
            {
                this.speed.setValue(this.shake.speed.get());
            }
        });

        this.mountLayout();
    }

    @Override
    protected void addTypeControls()
    {
        this.add(
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_AMOUNT, this.amount),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_SPEED, this.speed)
        );
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.shake = modifier instanceof ShakeModifier ? (ShakeModifier) modifier : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.shake == null)
        {
            return;
        }

        this.amount.setValue(this.shake.amount.get());
        this.speed.setValue(this.shake.speed.get());
    }
}
