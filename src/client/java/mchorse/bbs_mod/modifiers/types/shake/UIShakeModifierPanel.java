package mchorse.bbs_mod.modifiers.types.shake;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.values.UIValues;

/**
 * Inspector for {@link ShakeModifier}: shared filter chrome + amount / speed.
 * When {@link #animatableSink} is set (film/state timeline), amount/speed write
 * keyframes at the selected keyframe tick (else playhead).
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
            if (this.shake == null)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeFloat("amount", v.floatValue());
            }
            else
            {
                this.shake.amount.set(v.floatValue());
            }
        });
        UIValues.resettable(this.amount, () ->
            this.animatableSink != null || this.shake == null ? null : this.shake.amount, () ->
        {
            if (this.shake != null)
            {
                this.amount.setValue(this.readAmount());
            }
        });
        this.wireAnimatableTrackpad(this.amount);

        this.speed = new UITrackpad((v) ->
        {
            if (this.shake == null)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeFloat("speed", v.floatValue());
            }
            else
            {
                this.shake.speed.set(v.floatValue());
            }
        });
        UIValues.resettable(this.speed, () ->
            this.animatableSink != null || this.shake == null ? null : this.shake.speed, () ->
        {
            if (this.shake != null)
            {
                this.speed.setValue(this.readSpeed());
            }
        });
        this.wireAnimatableTrackpad(this.speed);

        this.mountLayout();
    }

    @Override
    protected void addTypeControls()
    {
        this.addTypeControl(UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_AMOUNT, this.amount));
        this.addTypeControl(UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_SPEED, this.speed));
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

        this.amount.setValue(this.readAmount());
        this.speed.setValue(this.readSpeed());
    }

    private float readAmount()
    {
        if (this.animatableSink != null)
        {
            return this.animatableSink.readFloat("amount", this.shake.amount.get());
        }

        return this.shake.amount.get();
    }

    private float readSpeed()
    {
        if (this.animatableSink != null)
        {
            return this.animatableSink.readFloat("speed", this.shake.speed.get());
        }

        return this.shake.speed.get();
    }
}
