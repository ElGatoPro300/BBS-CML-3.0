package mchorse.bbs_mod.modifiers.types.smear;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.smear.SmearModifier;
import mchorse.bbs_mod.modifiers.types.motion.UIMotionModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.Direction;

import java.util.function.Function;

/** The inspector of {@link SmearModifier}: how it is stretched, and then the motion it follows. */
public class UISmearModifierPanel extends UIMotionModifierPanel
{
    private final UITrackpad amount;
    private final UITrackpad maxLength;
    private final UITrackpad lead;
    private final UITrackpad squash;

    private SmearModifier smear;

    public UISmearModifierPanel()
    {
        this.amount = this.number("amount", (smear) -> smear.amount).limit(0D);
        this.maxLength = this.number("max_length", (smear) -> smear.maxLength).limit(0D);
        this.lead = this.number("lead", (smear) -> smear.lead).limit(0D, 1D);
        this.squash = this.number("squash", (smear) -> smear.squash).limit(0D, 1D);

        this.mountLayout();
    }

    private UITrackpad number(String param, Function<SmearModifier, ValueFloat> value)
    {
        UITrackpad trackpad = this.keyedFloat(SmearModifier.class, param, (smear, v) -> value.apply(smear).set(v));

        trackpad.tooltip(SmearLabels.tip(param), Direction.BOTTOM);

        return trackpad;
    }

    @Override
    protected String sectionPrefix()
    {
        return "smear";
    }

    @Override
    protected void addTypeControls()
    {
        this.addTypeControl(UIModifierSections.section(
            "smear.shape", L10n.lang("bbs.ui.camera.panels.effects.subgroup.shape"), true,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_AMOUNT, this.amount),
            UI.labelRow(SmearLabels.own("max_length"), this.maxLength),
            UI.labelRow(SmearLabels.own("lead"), this.lead),
            UI.labelRow(SmearLabels.own("squash"), this.squash)
        ));

        super.addTypeControls();
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.smear = modifier instanceof SmearModifier ? (SmearModifier) modifier : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.smear == null)
        {
            return;
        }

        this.amount.setValue(this.read("amount", this.smear.amount));
        this.maxLength.setValue(this.read("max_length", this.smear.maxLength));
        this.lead.setValue(this.read("lead", this.smear.lead));
        this.squash.setValue(this.read("squash", this.smear.squash));

        super.fillTypeFields();
    }
}
