package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.forms.FluidForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIFluidForm;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Color;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

public class UIFluidFormPanel extends UIFormPanel<FluidForm>
{
    private final Map<UITrackpad, Function<FluidForm, ValueFloat>> numbers = new LinkedHashMap<>();
    private final UICirculate mode;
    private final UICirculate quality;
    private final UIToggle interactions;
    private final UIColor color;
    private final UITrackpad seed;

    public UIFluidFormPanel(UIFluidForm editor)
    {
        super(editor);

        this.mode = new UICirculate((button) ->
        {
            this.form.mode.set(button.getValue());
            this.visibility();
        });
        this.mode.addLabel(UIKeys.FORMS_EDITORS_FLUID_MODE_OCEAN);
        this.mode.addLabel(UIKeys.FORMS_EDITORS_FLUID_MODE_PROCEDURAL);
        this.mode.addLabel(UIKeys.FORMS_EDITORS_FLUID_MODE_DROP);
        this.mode.tooltip(UIKeys.FORMS_EDITORS_FLUID_HELP);

        this.quality = new UICirculate((button) -> this.form.quality.set(button.getValue()));
        this.quality.addLabel(UIKeys.FORMS_EDITORS_FLUID_QUALITY_LOW);
        this.quality.addLabel(UIKeys.FORMS_EDITORS_FLUID_QUALITY_MEDIUM);
        this.quality.addLabel(UIKeys.FORMS_EDITORS_FLUID_QUALITY_HIGH);

        this.interactions = new UIToggle(
            UIKeys.FORMS_EDITORS_FLUID_INTERACTIONS,
            true,
            (button) -> this.form.interactions.set(button.getValue())
        );
        this.color = new UIColor((value) -> this.form.color.set(Color.rgba(value))).direction(Direction.LEFT).withAlpha();
        UIButton texture = new UIButton(
            UIKeys.FORMS_EDITORS_BILLBOARD_PICK_TEXTURE,
            (button) -> UITexturePicker.open(this.getContext(), this.form.texture.get(), (link) -> this.form.texture.set(link))
        );

        this.options.add(this.mode, this.quality, texture, this.color);
        this.number(UIKeys.FORMS_EDITORS_FLUID_WIDTH, (form) -> form.width, 0.05F, 1024F);
        this.number(UIKeys.FORMS_EDITORS_FLUID_DEPTH, (form) -> form.depth, 0.05F, 1024F);
        this.number(UIKeys.FORMS_EDITORS_FLUID_RADIUS, (form) -> form.radius, 0.025F, 64F);
        this.number(UIKeys.FORMS_EDITORS_FLUID_AMPLITUDE, (form) -> form.amplitude, 0F, 8F);
        this.number(UIKeys.FORMS_EDITORS_FLUID_FREQUENCY, (form) -> form.frequency, 0.01F, 16F);
        this.number(UIKeys.FORMS_EDITORS_FLUID_FLOW_SPEED, (form) -> form.flowSpeed, 0F, 8F);
        this.number(UIKeys.FORMS_EDITORS_FLUID_TURBULENCE, (form) -> form.turbulence, 0F, 1F);
        this.number(UIKeys.FORMS_EDITORS_FLUID_DAMPING, (form) -> form.damping, 0F, 1F);
        this.number(UIKeys.FORMS_EDITORS_FLUID_TENSION, (form) -> form.tension, 0F, 1F);
        this.number(UIKeys.FORMS_EDITORS_FLUID_SENSITIVITY, (form) -> form.sensitivity, 0F, 2F);

        this.seed = new UITrackpad((value) -> this.form.seed.set(value.intValue()));
        this.seed.integer().limit(-1000000D, 1000000D);
        this.options.add(UI.label(UIKeys.FORMS_EDITORS_FLUID_SEED), this.seed, this.interactions);
    }

    private void number(IKey label, Function<FluidForm, ValueFloat> value, float min, float max)
    {
        UITrackpad input = new UITrackpad((number) -> value.apply(this.form).set(number.floatValue()));

        input.limit(min, max).tooltip(label);
        this.numbers.put(input, value);
        this.options.add(UI.label(label), input);
    }

    private void visibility()
    {
        boolean drop = this.form.parameters().mode() == 2;

        for (Map.Entry<UITrackpad, Function<FluidForm, ValueFloat>> entry : this.numbers.entrySet())
        {
            ValueFloat value = entry.getValue().apply(this.form);
            boolean sphere = value == this.form.radius || value == this.form.tension;
            boolean common = value == this.form.flowSpeed || value == this.form.damping;

            entry.getKey().setEnabled(common || (drop == sphere));
        }

        this.interactions.setEnabled(!drop);
    }

    @Override
    public void startEdit(FluidForm form)
    {
        super.startEdit(form);

        this.mode.setValue(form.parameters().mode());
        this.quality.setValue(form.parameters().quality());
        this.color.setColor(form.color.get().getARGBColor());
        this.interactions.setValue(form.interactions.get());
        this.seed.setValue(form.seed.get());
        this.numbers.forEach((input, value) -> input.setValue(value.apply(form).get()));
        this.visibility();
    }
}
