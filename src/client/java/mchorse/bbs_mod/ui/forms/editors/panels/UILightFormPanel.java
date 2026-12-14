package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.forms.LightForm;
import mchorse.bbs_mod.lighting.DynamicLightSource;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

public class UILightFormPanel extends UIFormPanel<LightForm>
{
    public UIToggle enabled;
    public UITrackpad level;
    public UITrackpad radius;

    public UILightFormPanel(UIForm editor)
    {
        super(editor);

        this.enabled = new UIToggle(UIKeys.CAMERA_PANELS_ENABLED, (t) -> this.form.enabled.set(t.getValue()));
        this.level = new UITrackpad((v) -> this.form.level.set(v.intValue()));
        this.level.integer().limit(0, 15);
        this.level.textbox.setColor(Colors.YELLOW);
        this.level.w(1F);
        this.level.tooltip(UIKeys.MODEL_BLOCKS_LIGHT_LEVEL, Direction.BOTTOM);

        this.radius = new UITrackpad((v) -> this.form.radius.set(v.floatValue()));
        this.radius.limit(0D, DynamicLightSource.MAX_RADIUS).increment(0.5D);
        this.radius.w(1F);
        this.radius.tooltip(UIKeys.FORMS_LIGHT_RADIUS_TOOLTIP, Direction.BOTTOM);

        UIElement icon = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                super.render(context);

                context.batcher.icon(Icons.LIGHT, Colors.WHITE, this.area.mx(), this.area.my(), 0.5F, 0.5F);
            }
        }.w(20).h(20);

        this.options.add(this.enabled);
        this.options.add(UI.row(5, 0, 20, icon, this.level));
        this.options.add(UI.label(UIKeys.FORMS_LIGHT_RADIUS).marginTop(6), this.radius);
    }

    @Override
    public void startEdit(LightForm form)
    {
        super.startEdit(form);

        this.enabled.setValue(form.enabled.get());
        this.level.setValue(form.level.get());
        this.radius.setValue(form.radius.get());
    }
}
