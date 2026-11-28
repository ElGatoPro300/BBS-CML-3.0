package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.forms.VanillaParticleForm;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.utils.UIParticleSettings;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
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
    public UICirculate velocityMode;
    public UITrackpad velX;
    public UITrackpad velY;
    public UITrackpad velZ;
    public UITrackpad count;
    public UITrackpad frequency;
    public UIToggle burst;
    public UICirculate shape;
    public UITrackpad shapeRadius;
    public UIToggle shapeShell;
    public UITrackpad scatteringYaw;
    public UITrackpad scatteringPitch;
    public UITrackpad offsetX;
    public UITrackpad offsetY;
    public UITrackpad offsetZ;

    public UISection settingsSection;
    public UISection shapeSection;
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

        this.velocityMode = new UICirculate((b) -> this.form.velocityMode.set(b.getValue()));
        this.velocityMode.addLabel(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_VELOCITY_DEFAULT);
        this.velocityMode.addLabel(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_VELOCITY_RADIAL);
        this.velocityMode.addLabel(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_VELOCITY_VECTOR);

        this.velX = new UITrackpad((v) -> this.form.velX.set(v.floatValue())).increment(0.05D);
        this.velX.tooltip(UIKeys.GENERAL_X);
        this.velY = new UITrackpad((v) -> this.form.velY.set(v.floatValue())).increment(0.05D);
        this.velY.tooltip(UIKeys.GENERAL_Y);
        this.velZ = new UITrackpad((v) -> this.form.velZ.set(v.floatValue())).increment(0.05D);
        this.velZ.tooltip(UIKeys.GENERAL_Z);

        this.count = new UITrackpad((v) -> this.form.count.set(v.intValue())).integer().limit(0);
        this.count.tooltip(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_COUNT);
        this.frequency = new UITrackpad((v) -> this.form.frequency.set(v.intValue())).integer().limit(1);
        this.frequency.tooltip(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_FREQUENCY);
        this.burst = new UIToggle(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_BURST, (b) -> this.form.burst.set(b.getValue()));

        this.shape = new UICirculate((b) -> this.form.shape.set(b.getValue()));
        this.shape.addLabel(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_SHAPE_POINT);
        this.shape.addLabel(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_SHAPE_BOX);
        this.shape.addLabel(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_SHAPE_SPHERE);
        this.shape.addLabel(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_SHAPE_RING);
        this.shape.addLabel(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_SHAPE_CONE);
        this.shapeRadius = new UITrackpad((v) -> this.form.shapeRadius.set(v.floatValue())).limit(0, 64).increment(0.1D);
        this.shapeShell = new UIToggle(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_SHAPE_SHELL, (b) -> this.form.shapeShell.set(b.getValue()));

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

        UIElement settingsContent = UI.column(5, 0,
            this.settings,
            this.paused,
            this.local,
            UI.label(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_VELOCITY),
            this.velocity,
            UI.label(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_VELOCITY_MODE),
            this.velocityMode,
            UI.label(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_VELOCITY_VECTOR_LABEL),
            UI.row(this.velX, this.velY, this.velZ)
        );
        this.settingsSection = new UISection(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_TITLE, settingsContent);

        UIElement shapeContent = UI.column(5, 0,
            this.shape,
            UI.label(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_SHAPE_RADIUS),
            this.shapeRadius,
            this.shapeShell
        );
        this.shapeSection = new UISection(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_SHAPE_SECTION, shapeContent);

        UIElement emissionContent = UI.column(5, 0, this.count, this.frequency, this.burst);
        this.emissionSection = new UISection(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_EMISSION, emissionContent);

        UIElement scatterContent = UI.column(5, 0, this.scatteringYaw, this.scatteringPitch);
        this.scatterSection = new UISection(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_SCATTER, scatterContent);

        UIElement offsetContent = UI.column(5, 0, this.offsetX, this.offsetY, this.offsetZ);
        this.offsetSection = new UISection(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_OFFSET, offsetContent);

        this.options.add(
            this.settingsSection,
            new UISection(UIKeys.FORMS_EDITORS_MODEL_COLORS, UI.column(5, 0, this.colored, this.color)).marginTop(4),
            this.shapeSection.marginTop(4),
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
        this.velocityMode.setValue(form.velocityMode.get());
        this.velX.setValue(form.velX.get());
        this.velY.setValue(form.velY.get());
        this.velZ.setValue(form.velZ.get());
        this.count.setValue(form.count.get());
        this.frequency.setValue(form.frequency.get());
        this.burst.setValue(form.burst.get());
        this.shape.setValue(form.shape.get());
        this.shapeRadius.setValue(form.shapeRadius.get());
        this.shapeShell.setValue(form.shapeShell.get());
        this.scatteringYaw.setValue(form.scatteringYaw.get());
        this.scatteringPitch.setValue(form.scatteringPitch.get());
        this.offsetX.setValue(form.offsetX.get());
        this.offsetY.setValue(form.offsetY.get());
        this.offsetZ.setValue(form.offsetZ.get());
    }
}
