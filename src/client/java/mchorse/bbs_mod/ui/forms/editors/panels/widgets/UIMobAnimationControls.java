package mchorse.bbs_mod.ui.forms.editors.panels.widgets;

import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.MobFormRenderer;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;

import java.util.ArrayList;
import java.util.List;

/** Builds only the visual state controls supported by the current native renderer. */
public class UIMobAnimationControls extends UIElement
{
    public void setForm(MobForm form)
    {
        this.removeAll();
        this.column(5).vertical().stretch().height(20);
        MobFormRenderer renderer = (MobFormRenderer) FormUtilsClient.getRenderer(form);

        /* Nothing but the switch is read while the manual animation is off (see MobAnimationRenderScope): the controls that depend on it are off too */
        List<UIElement> dependents = new ArrayList<>();

        for (BaseValue value : form.getAll())
        {
            if (!renderer.supportsAnimation(value.getId()))
            {
                continue;
            }

            boolean master = value.getId().equals("mob_animation_enabled");

            if (value instanceof ValueBoolean toggle)
            {
                UIToggle element = new UIToggle(UIKeys.MOB_ANIMATION.get(value.getId()), toggle.get(), button ->
                {
                    toggle.set(button.getValue());

                    if (master)
                    {
                        this.enable(dependents, button.getValue());
                    }
                });

                this.add(element);

                if (!master && !value.getId().equals("mob_in_water"))
                {
                    dependents.add(element);
                }
            }
            else if (value instanceof ValueFloat number)
            {
                UITrackpad trackpad = new UITrackpad(input -> number.set(input.floatValue()));
                trackpad.setValue(number.get());

                if (!value.getId().equals("mob_walk_position"))
                {
                    trackpad.limit(0D, 1D);
                }

                trackpad.tooltip(UIKeys.MOB_ANIMATION.get(value.getId()));
                this.add(UI.label(UIKeys.MOB_ANIMATION.get(value.getId())), trackpad);
                dependents.add(trackpad);
            }
        }

        this.enable(dependents, form.mobAnimationEnabled.get());
    }

    private void enable(List<UIElement> elements, boolean enabled)
    {
        for (UIElement element : elements)
        {
            element.setEnabled(enabled);
        }
    }
}
