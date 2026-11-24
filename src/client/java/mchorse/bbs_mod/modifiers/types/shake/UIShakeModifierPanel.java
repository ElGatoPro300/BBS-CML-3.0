package mchorse.bbs_mod.modifiers.types.shake;

import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.values.UIValues;
import mchorse.bbs_mod.utils.Direction;

/**
 * Inspector for {@link ShakeModifier}: amount / speed / phase, plus per-limb
 * Phase when the shared limb tree is mounted (not companion-gated).
 */
public class UIShakeModifierPanel extends UIModifierPanel
{
    public final UITrackpad amount;
    public final UITrackpad speed;
    public final UITrackpad phase;
    public final UITrackpad limbPhase;

    private ShakeModifier shake;
    private UIElement limbPhaseRow;
    private boolean suppressLimbPhaseSync;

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
        this.wireAnimatableTrackpad(this.amount, "amount");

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
        this.wireAnimatableTrackpad(this.speed, "speed");

        this.phase = new UITrackpad((v) ->
        {
            if (this.shake == null)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeFloat("phase", v.floatValue());
            }
            else
            {
                this.shake.phase.set(v.floatValue());
            }
        });
        this.phase.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_PHASE_TOOLTIP, Direction.BOTTOM);
        UIValues.resettable(this.phase, () ->
            this.animatableSink != null || this.shake == null ? null : this.shake.phase, () ->
        {
            if (this.shake != null)
            {
                this.phase.setValue(this.readPhase());
            }
        });
        this.wireAnimatableTrackpad(this.phase, "phase");

        this.limbPhase = new UITrackpad((v) -> this.writeFocusedLimbPhase(v.floatValue()));
        this.limbPhase.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_PHASE_TOOLTIP, Direction.BOTTOM);
        this.wireAnimatableTrackpad(this.limbPhase, () ->
        {
            String focus = this.bones.getFocusedId();

            return focus.isEmpty() || !this.isLimbChecked(focus) ? "" : ModifierKeyframePaths.phaseLimbParam(focus);
        });
        this.limbPhaseRow = UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_PHASE, this.limbPhase);

        /* A tip on every option */
        this.amount.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("shake.amount"));
        this.speed.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("shake.speed"));

        this.mountLayout();
    }

    @Override
    protected void addTypeControls()
    {
        this.addTypeControl(UIModifierSections.section(
            "shake.motion", UIKeys.FORMS_EDITORS_MODIFIERS_SHAKE_SECTION_MOTION, true,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_AMOUNT, this.amount),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_SPEED, this.speed),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_PHASE, this.phase)
        ));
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
        this.phase.setValue(this.readPhase());
        this.refreshLimbPhaseChrome();
    }

    @Override
    protected void onLimbTreeMounted()
    {
        this.mountLimbPhaseRow();
    }

    @Override
    protected void onLimbTreeRemoved()
    {
        if (this.limbPhaseRow != null)
        {
            this.limbPhaseRow.removeFromParent();
        }
    }

    @Override
    protected void onLimbSelectionChanged()
    {
        this.refreshLimbPhaseChrome();
    }

    private void mountLimbPhaseRow()
    {
        if (this.limbPhaseRow == null)
        {
            return;
        }

        this.limbPhaseRow.removeFromParent();

        if (this.animatableSink == null || this.limbSection.getParent() != this)
        {
            this.limbPhaseRow.setVisible(false);

            return;
        }

        this.addAfter(this.limbSection, this.limbPhaseRow);
        this.refreshLimbPhaseChrome();
    }

    private void refreshLimbPhaseChrome()
    {
        if (this.limbPhaseRow == null)
        {
            return;
        }

        boolean offer = this.animatableSink != null
            && this.shake != null
            && this.limbSection.getParent() == this;
        String focus = this.bones.getFocusedId();
        boolean show = offer && !focus.isEmpty() && this.isLimbChecked(focus);

        if (offer && this.limbPhaseRow.getParent() != this && this.limbSection.getParent() == this)
        {
            this.addAfter(this.limbSection, this.limbPhaseRow);
        }

        if (!offer && this.limbPhaseRow.getParent() == this)
        {
            this.limbPhaseRow.removeFromParent();
            this.relayoutInspector();
        }

        boolean wasVisible = this.limbPhaseRow.isVisible();

        this.limbPhaseRow.setVisible(show);

        if (wasVisible != show)
        {
            this.relayoutInspector();
        }

        if (!show)
        {
            return;
        }

        this.suppressLimbPhaseSync = true;

        try
        {
            this.limbPhase.setValue(this.readLimbPhase(focus));
        }
        finally
        {
            this.suppressLimbPhaseSync = false;
        }
    }

    private void writeFocusedLimbPhase(float value)
    {
        if (this.suppressLimbPhaseSync || this.animatableSink == null || this.shake == null)
        {
            return;
        }

        String focus = this.bones.getFocusedId();

        if (focus.isEmpty() || !this.isLimbChecked(focus))
        {
            return;
        }

        String param = ModifierKeyframePaths.phaseLimbParam(focus);

        if (!param.isEmpty())
        {
            this.animatableSink.writeFloat(param, value);
        }
    }

    private float readLimbPhase(String limbPath)
    {
        if (this.animatableSink == null || limbPath == null || limbPath.isEmpty())
        {
            return 0F;
        }

        String param = ModifierKeyframePaths.phaseLimbParam(limbPath);

        if (param.isEmpty())
        {
            return 0F;
        }

        return this.animatableSink.readFloat(param, 0F);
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

    private float readPhase()
    {
        if (this.animatableSink != null)
        {
            return this.animatableSink.readFloat("phase", this.shake.phase.get());
        }

        return this.shake.phase.get();
    }
}
