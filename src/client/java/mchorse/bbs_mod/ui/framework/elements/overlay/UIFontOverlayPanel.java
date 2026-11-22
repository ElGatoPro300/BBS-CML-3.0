package mchorse.bbs_mod.ui.framework.elements.overlay;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

import java.util.function.Consumer;

/**
 * Reusable font picker overlay listing TTF/OTF fonts in assets/fonts and built-in/resource-pack fonts.
 */
public class UIFontOverlayPanel extends UIStringOverlayPanel
{
    public static IKey labelFor(String fontId)
    {
        return fontId == null || fontId.trim().isEmpty() ? UIKeys.FONT_DEFAULT : IKey.constant(fontId);
    }

    public static UIFontOverlayPanel open(UIContext context, String current, Consumer<String> callback)
    {
        UIFontOverlayPanel panel = new UIFontOverlayPanel(callback);

        panel.set(current == null ? "" : current);
        UIOverlay.addOverlay(context, panel);

        return panel;
    }

    public UIFontOverlayPanel(Consumer<String> callback)
    {
        super(UIKeys.FONT_PICK, true, BBSModClient.getFonts().getAvailableFonts(), callback);

        this.replaceDefaultLabel();

        UIIcon refresh = new UIIcon(Icons.REFRESH, (b) -> this.refreshFonts());
        UIIcon openFolder = new UIIcon(Icons.FOLDER, (b) -> UIUtils.openFolder(BBSModClient.getFonts().ensureFontsFolder()));

        refresh.tooltip(UIKeys.FONT_REFRESH, Direction.LEFT);
        openFolder.tooltip(UIKeys.FONT_OPEN_FOLDER, Direction.LEFT);

        this.icons.add(refresh, openFolder);
    }

    @Override
    protected String getValue(String string)
    {
        if (string == null || UIKeys.FONT_DEFAULT.get().equals(string))
        {
            return "";
        }

        return string;
    }

    private void replaceDefaultLabel()
    {
        if (!this.strings.list.getList().isEmpty())
        {
            this.strings.list.getList().set(0, UIKeys.FONT_DEFAULT.get());
            this.strings.list.update();
        }
    }

    private void refreshFonts()
    {
        String selected = this.getValue(this.strings.list.getCurrentFirst());

        this.strings.list.clear();
        this.strings.list.add(BBSModClient.getFonts().getAvailableFonts());
        this.strings.list.sort();
        this.strings.list.getList().add(0, UIKeys.FONT_DEFAULT.get());
        this.strings.list.update();
        this.set(selected);
    }
}
