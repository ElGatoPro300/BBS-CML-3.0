package mchorse.bbs_mod.ui.utils.values;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueNumber;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.function.Supplier;

/**
 * Utility for right-click value reset actions and value-bound controls.
 */
public class UIValues
{
    public static <T extends UIElement> T resettable(T element, BaseValue value, Runnable refresh)
    {
        return resettable(element, () -> value, refresh);
    }

    public static <T extends UIElement> T resettable(T element, Supplier<? extends BaseValue> value, Runnable refresh)
    {
        element.context((menu) ->
        {
            BaseValue current = value.get();

            if (current == null || current.isDefault())
            {
                return;
            }

            menu.action(Icons.UNDO, UIKeys.VALUE_RESET, () ->
            {
                current.reset();

                if (refresh != null)
                {
                    refresh.run();
                }
            });
        });

        return element;
    }

    public static UITrackpad trackpad(Supplier<? extends BaseValueNumber<?>> value)
    {
        UITrackpad trackpad = new UITrackpad(null);
        trackpad.callback = (v) -> value.get().setNumber(v);

        resettable(trackpad, value, () ->
        {
            BaseValueNumber<?> number = value.get();

            if (number != null)
            {
                trackpad.setValue(number.get().doubleValue());
            }
        });

        return trackpad;
    }

    public static UIToggle toggle(IKey label, Supplier<ValueBoolean> value)
    {
        UIToggle toggle = new UIToggle(label, false, (b) -> value.get().set(b.getValue()));

        resettable(toggle, value, () ->
        {
            ValueBoolean current = value.get();

            if (current != null)
            {
                toggle.setValue(current.get());
            }
        });

        return toggle;
    }
}
