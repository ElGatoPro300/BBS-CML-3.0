package mchorse.bbs_mod.settings.ui;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.Settings;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.NativeFolderPicker;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.io.File;
import java.util.List;

/** Client presentation only; storage policy remains in the shared Java services. */
public final class StorageSettingsUI
{
    public static List<UIElement> path(ValueString value)
    {
        UITextbox textbox = UIValueFactory.stringUI(value, null);
        UIIcon browse = new UIIcon(Icons.FOLDER, button ->
        {
            button.setEnabled(false);
            File initial = value.get().isBlank() ? BBSMod.getLibrary().root().toFile() : new File(value.get());
            NativeFolderPicker.select(UIKeys.GENERAL_BROWSE_FOLDER, initial, selected ->
            {
                button.setEnabled(true);

                if (selected != null)
                {
                    value.set(selected.getAbsolutePath());
                    textbox.setText(value.get());
                }
            });
        });
        browse.tooltip(UIKeys.GENERAL_BROWSE_FOLDER);

        return List.of(UI.labelRow(UIValueFactory.label(value), 20, browse),
            UIValueFactory.commetTooltip(textbox.w(0), value),
            new UIText(UIKeys.STORAGE_HELP).updates(),
            new UIText(UIKeys.STORAGE_ACTIVE),
            new UIText(IKey.constant(BBSMod.getLibrary().root().toString())));
    }

    public static void scope(UIElement element, Settings settings, BaseValue value, Runnable refresh)
    {
        if (!settings.hasPreferences())
        {
            return;
        }

        element.context(menu -> menu.action(Icons.FOLDER, UIKeys.STORAGE_LOCAL, settings.isLocal(value), () ->
        {
            settings.setLocal(value, !settings.isLocal(value));
            refresh.run();
        }));
    }

    public static boolean failed()
    {
        return BBSMod.getLibraryDocuments().conflict() != null
            || BBSMod.getSettings().modules.values().stream().anyMatch(Settings::hasSaveFailed);
    }

    private StorageSettingsUI()
    {}
}
