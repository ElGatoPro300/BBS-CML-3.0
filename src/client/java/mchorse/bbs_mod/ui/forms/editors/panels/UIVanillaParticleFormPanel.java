package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.forms.VanillaParticleForm;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.utils.UIParticleSettings;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Color;

public class UIVanillaParticleFormPanel extends UIFormPanel<VanillaParticleForm>
{
    public UIParticleSettings settings;
    public UIToggle paused;
    public UIToggle colored;
    public UIColor color;
    public UIToggle local;
    public UITrackpad velocity;
    public UITrackpad count;
    public UITrackpad frequency;
    public UITrackpad scatteringYaw;
    public UITrackpad scatteringPitch;
    public UITrackpad offsetX;
    public UITrackpad offsetY;
    public UITrackpad offsetZ;

    public UISection settingsSection;
    public UISection emissionSection;
    public UISection scatterSection;
    public UISection offsetSection;

    public UIVanillaParticleFormPanel(UIForm editor)
    {
        super(editor);

        this.settings = new UIParticleSettings();
        this.colored = new UIToggle(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_COLORED, (b) -> this.form.colored.set(b.getValue()));
        this.color = new UIColor((c) -> this.form.color.set(Color.rgb(c)));
        this.paused = new UIToggle(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_PAUSED, (b) -> this.form.paused.set(b.getValue()));
        this.local = new UIToggle(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_LOCAL, (b) -> this.form.local.set(b.getValue()));
        this.velocity = new UITrackpad((v) -> this.form.velocity.set(v.floatValue()));
        this.count = new UITrackpad((v) -> this.form.count.set(v.intValue())).integer().limit(0);
        this.count.tooltip(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_COUNT);
        this.frequency = new UITrackpad((v) -> this.form.frequency.set(v.intValue())).integer().limit(1);
        this.frequency.tooltip(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_FREQUENCY);
        this.scatteringYaw = new UITrackpad((v) -> this.form.scatteringYaw.set(v.floatValue()));
        this.scatteringYaw.tooltip(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_HORIZONTAL);
        this.scatteringPitch = new UITrackpad((v) -> this.form.scatteringPitch.set(v.floatValue()));
        this.scatteringPitch.tooltip(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_VERTICAL);
        this.offsetX = new UITrackpad((v) -> this.form.offsetX.set(v.floatValue()));
        this.offsetX.tooltip(UIKeys.GENERAL_X);
        this.offsetY = new UITrackpad((v) -> this.form.offsetY.set(v.floatValue()));
        this.offsetY.tooltip(UIKeys.GENERAL_Y);
        this.offsetZ = new UITrackpad((v) -> this.form.offsetZ.set(v.floatValue()));
        this.offsetZ.tooltip(UIKeys.GENERAL_Z);

        UIElement settingsContent = UI.column(5, 0, this.settings, this.paused, this.local, UI.label(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_VELOCITY), this.velocity);
        this.settingsSection = new UISection(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_TITLE, settingsContent);

        UIElement emissionContent = UI.column(5, 0, this.count, this.frequency);
        this.emissionSection = new UISection(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_EMISSION, emissionContent);

        UIElement scatterContent = UI.column(5, 0, this.scatteringYaw, this.scatteringPitch);
        this.scatterSection = new UISection(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_SCATTER, scatterContent);

        UIElement offsetContent = UI.column(5, 0, this.offsetX, this.offsetY, this.offsetZ);
        this.offsetSection = new UISection(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_OFFSET, offsetContent);

        this.options.add(
            this.settingsSection,
            new UISection(UIKeys.FORMS_EDITORS_MODEL_COLORS, UI.column(5, 0, this.colored, this.color)).marginTop(4),
            this.emissionSection.marginTop(4),
            this.scatterSection.marginTop(4),
            this.offsetSection.marginTop(4)
        );
    }

    @Override
    public void startEdit(VanillaParticleForm form)
    {
        super.startEdit(form);

        this.settings.setSettings(form.settings.get());
        this.colored.setValue(form.colored.get());
        this.color.setColor(form.color.get().getARGBColor());
        this.paused.setValue(form.paused.get());
        this.local.setValue(form.local.get());
        this.velocity.setValue(form.velocity.get());
        this.count.setValue(form.count.get());
        this.frequency.setValue(form.frequency.get());
        this.scatteringYaw.setValue(form.scatteringYaw.get());
        this.scatteringPitch.setValue(form.scatteringPitch.get());
        this.offsetX.setValue(form.offsetX.get());
        this.offsetY.setValue(form.offsetY.get());
        this.offsetZ.setValue(form.offsetZ.get());
    }
}
