package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.ui.UIValueFactory;
import mchorse.bbs_mod.settings.value.ValueGamepadBinding;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UILabelListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.input.GamepadAction;
import mchorse.bbs_mod.ui.input.GamepadBinding;
import mchorse.bbs_mod.ui.utils.Label;
import mchorse.bbs_mod.ui.utils.keys.KeyCombo;
import mchorse.bbs_mod.ui.utils.keys.KeybindSettings;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Names of the bindings of the gamepad and the settings control that picks one.
 */
public final class GamepadBindings
{
    private static final int BUTTON_WIDTH = 120;

    private GamepadBindings()
    {}

    public static IKey getLabel(GamepadBinding binding)
    {
        if (binding.shortcut() == null)
        {
            return getActionLabel(binding.action());
        }

        KeyCombo combo = KeybindSettings.getCombo(binding.shortcut());

        /* The shortcut may come from an addon that is no longer there */
        return combo == null ? UIKeys.GENERAL_NONE : combo.label;
    }

    /** One row of the settings: the binding of the button and the one it has along with the modifier. */
    public static UIElement createRow(ValueGamepadBinding value)
    {
        UIElement row = new UIElement();
        UIElement plain = createButton(value);

        row.row(4).preferred(0).height(20);
        row.add(UIValueFactory.label(value), plain);

        if (value.getCombined() != null)
        {
            UIElement combined = createButton(value.getCombined());

            combined.tooltip(UIKeys.GAMEPAD_COMBINED);
            row.add(combined);
        }

        return row;
    }

    private static UIElement createButton(ValueGamepadBinding value)
    {
        UIButton button = new UIButton(getLabel(value.get()), (b) ->
        {
            UILabelListOverlayPanel panel = new UILabelListOverlayPanel(UIKeys.GAMEPAD_PICK, getChoices(), (id) ->
            {
                value.set(GamepadBinding.parse(id));
                b.label = getLabel(value.get());
            });

            UIOverlay.addOverlay(b.getContext(), panel, 260, 0.6F);
        });

        button.w(BUTTON_WIDTH);

        return button;
    }

    private static List<Label<String>> getChoices()
    {
        List<Label<String>> choices = new ArrayList<>();

        for (GamepadAction action : GamepadAction.values())
        {
            choices.add(new Label<>(getActionLabel(action), GamepadBinding.of(action).toString()));
        }

        for (Map.Entry<String, KeyCombo> entry : KeybindSettings.getCombos().entrySet())
        {
            KeyCombo combo = entry.getValue();
            IKey category = L10n.lang("keybinds.config." + combo.categoryKey + ".title");

            choices.add(new Label<>(IKey.comp(List.of(category, IKey.constant(": "), combo.label)), GamepadBinding.shortcut(entry.getKey()).toString()));
        }

        return choices;
    }

    private static IKey getActionLabel(GamepadAction action)
    {
        return L10n.lang("bbs.ui.gamepad.action." + action.id);
    }
}
