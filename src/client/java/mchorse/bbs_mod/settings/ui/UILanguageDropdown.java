package mchorse.bbs_mod.settings.ui;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIDropdown;
import mchorse.bbs_mod.ui.framework.elements.context.UISimpleContextMenu;
import mchorse.bbs_mod.ui.utils.Label;

import java.util.List;
import java.util.function.Consumer;

/**
 * Dropdown control populated with supported languages that opens a categorized
 * {@link UILanguageContextMenu} instead of a flat list.
 */
public class UILanguageDropdown extends UIDropdown
{
    private final List<Label<String>> languageLabels;

    public UILanguageDropdown(Consumer<UICirculate> callback)
    {
        super(callback);

        this.languageLabels = BBSModClient.getL10n().getSupportedLanguageLabels();

        for (Label<String> label : this.languageLabels)
        {
            this.addLabel(label.title);
        }
    }

    /**
     * Update the active dropdown selection to match the given language code.
     */
    public void selectLanguage(String code)
    {
        for (int i = 0; i < this.languageLabels.size(); i++)
        {
            if (this.languageLabels.get(i).value.equals(code))
            {
                this.setValue(i);

                return;
            }
        }
    }

    /**
     * Return the language code corresponding to the currently selected entry.
     */
    public String getSelectedLanguage()
    {
        int index = this.getValue();

        if (index >= 0 && index < this.languageLabels.size())
        {
            return this.languageLabels.get(index).value;
        }

        return "";
    }

    @Override
    protected UISimpleContextMenu createMenu(UIContext context)
    {
        return new UILanguageContextMenu(this.area, this.languageLabels, this.getSelectedLanguage(), this::pick);
    }
}
