package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.forms.TrailForm;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Color;

public class UITrailFormPanel extends UIFormPanel<TrailForm>
{
    public UIButton pick;
    public UITrackpad length;
    public UITrackpad smoothness;
    public UIToggle loop;
    public UIToggle paused;
    public UIToggle billboard;
    public UIToggle additive;

    public UIColor startColor;
    public UIColor endColor;
    public UITrackpad startWidth;
    public UITrackpad endWidth;

    public UISection trailSection;
    public UISection styleSection;

    public UITrailFormPanel(UIForm editor)
    {
        super(editor);

        this.pick = new UIButton(UIKeys.FORMS_EDITORS_BILLBOARD_PICK_TEXTURE, (b) ->
        {
            UITexturePicker.open(this.getContext(), this.form.texture.get(), (l) -> this.form.texture.set(l));
        });
        this.length = new UITrackpad((v) -> this.form.length.set(v.floatValue())).limit(0D);
        this.smoothness = new UITrackpad((v) -> this.form.smoothness.set(v.intValue())).limit(0, 8, true);
        this.loop = new UIToggle(UIKeys.FORMS_EDITORS_TRAIL_LOOP, (b) -> this.form.loop.set(b.getValue()));
        this.paused = new UIToggle(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_PAUSED, (b) -> this.form.paused.set(b.getValue()));
        this.billboard = new UIToggle(UIKeys.FORMS_EDITORS_BILLBOARD_TITLE, (b) -> this.form.billboard.set(b.getValue()));
        this.additive = new UIToggle(UIKeys.FORMS_EDITORS_TRAIL_ADDITIVE, (b) -> this.form.additive.set(b.getValue()));

        this.startColor = new UIColor((c) -> this.form.startColor.set(Color.rgba(c))).withAlpha();
        this.endColor = new UIColor((c) -> this.form.endColor.set(Color.rgba(c))).withAlpha();
        this.startWidth = new UITrackpad((v) -> this.form.startWidth.set(v.floatValue())).limit(0, 10).increment(0.1D);
        this.endWidth = new UITrackpad((v) -> this.form.endWidth.set(v.floatValue())).limit(0, 10).increment(0.1D);

        UIElement trailContent = UI.column(5, 0,
            this.pick,
            UI.label(UIKeys.FORMS_EDITORS_TRAIL_LENGTH),
            this.length,
            UI.label(UIKeys.FORMS_EDITORS_TRAIL_SMOOTHNESS),
            this.smoothness,
            this.loop,
            this.paused,
            this.billboard,
            this.additive
        );
        this.trailSection = new UISection(UIKeys.FORMS_EDITORS_TRAIL_TITLE, trailContent);

        UIElement styleContent = UI.column(5, 0,
            UI.label(UIKeys.FORMS_EDITORS_TRAIL_START_COLOR),
            this.startColor,
            UI.label(UIKeys.FORMS_EDITORS_TRAIL_END_COLOR),
            this.endColor,
            UI.label(UIKeys.FORMS_EDITORS_TRAIL_WIDTH),
            UI.row(this.startWidth, this.endWidth)
        );
        this.styleSection = new UISection(UIKeys.FORMS_EDITORS_MODEL_COLORS, styleContent);

        this.options.add(
            this.trailSection,
            this.styleSection.marginTop(4)
        );
    }

    @Override
    public void startEdit(TrailForm form)
    {
        super.startEdit(form);

        this.length.setValue(form.length.get());
        this.smoothness.setValue(form.smoothness.get());
        this.loop.setValue(form.loop.get());
        this.paused.setValue(form.paused.get());
        this.billboard.setValue(form.billboard.get());
        this.additive.setValue(form.additive.get());
        this.startColor.setColor(form.startColor.get().getARGBColor());
        this.endColor.setColor(form.endColor.get().getARGBColor());
        this.startWidth.setValue(form.startWidth.get());
        this.endWidth.setValue(form.endWidth.get());
    }
}
