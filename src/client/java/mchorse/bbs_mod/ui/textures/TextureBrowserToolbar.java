package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

/** Shared dock supplies the body; this collaborator owns the browser command chrome. */
public final class TextureBrowserToolbar
{
    private final UITextureBrowser browser;
    private final UIElement navigation;
    private final UIElement commands;
    private final UIIcon cut;
    private final UIIcon copy;
    private final UIIcon paste;
    private final UIIcon rename;
    private final UIIcon delete;
    private final UIIcon cancel;

    public TextureBrowserToolbar(UITextureBrowser browser)
    {
        this.browser = browser;
        this.navigation = UI.row(1, browser.back, browser.forward, browser.up, browser.history, browser.refresh);
        this.cut = this.command(Icons.CUT, UIKeys.GENERAL_CUT, browser::cutSelected);
        this.copy = this.command(Icons.COPY, UIKeys.GENERAL_COPY, browser::copySelected);
        this.paste = this.command(Icons.PASTE, UIKeys.GENERAL_PASTE, browser::paste);
        this.rename = this.command(Icons.EDIT, UIKeys.GENERAL_RENAME, browser::renameSelected);
        this.delete = this.command(Icons.REMOVE, UIKeys.GENERAL_REMOVE, browser::deleteSelected);
        this.commands = UI.row(2, browser.newBtn, this.cut, this.copy, this.paste, this.rename, this.delete, browser.sortBtn, browser.view);

        for (UIIcon icon : this.navigation.getChildren(UIIcon.class))
        {
            icon.wh(20, 22);
        }

        for (UIIcon icon : this.commands.getChildren(UIIcon.class))
        {
            icon.wh(22, 22);
        }

        this.cancel = this.command(Icons.CLOSE, UIKeys.GENERAL_CANCEL, browser.transfers::cancel);
        this.cancel.relative(browser).x(1F, -22).y(1F, -18).wh(18, 18);
        browser.add(this.cancel);
        browser.topBar.add(this.navigation, this.commands);
    }

    private UIIcon command(Icon icon, IKey label, Runnable action)
    {
        UIIcon button = TextureEditorStyle.icon(icon, label, b -> action.run());
        button.tooltip(label, Direction.BOTTOM);
        return button;
    }

    public void update()
    {
        boolean hasSelection = !this.browser.grid.getSelected().isEmpty();
        boolean canModifySelection = hasSelection && this.browser.grid.getSelected().stream().anyMatch((e) -> TextureFiles.canModify(e.link()));
        boolean writable = !TextureFiles.isReadOnly(this.browser.getPath());

        this.cut.setEnabled(canModifySelection);
        this.copy.setEnabled(hasSelection);
        this.paste.setEnabled(writable);
        this.rename.setEnabled(this.browser.grid.getSelected().size() == 1 && canModifySelection);
        this.delete.setEnabled(canModifySelection);
        this.cancel.setVisible(this.browser.transfers.isBusy());
    }

    public void layout()
    {
        UITextureBrowser browser = this.browser;
        this.navigation.relative(browser.topBar).xy(4, 0).w(104).h(24);
        this.commands.relative(browser.topBar).xy(4, 24).w(192).h(24);
        browser.search.relative(browser.topBar).x(1F, -144).y(2).w(140).h(20);
        browser.crumbs.relative(browser.topBar).xy(112, 2).w(1F, -262).h(20);
        browser.manualPath.relative(browser.topBar).xy(112, 2).w(1F, -262).h(20);

        if (browser.picker != null && browser.picker.multi != null && browser.picker.multi.hasParent())
        {
            browser.picker.multi.relative(browser.topBar).x(1F, -100).y(26).w(96).h(20);
        }

        if (browser.picker != null && browser.picker.isCanBeClosed())
        {
            browser.picker.close.wh(18, 18).relative(browser.tabs).x(1F, -22).y(1);

            if (!browser.picker.close.hasParent())
            {
                browser.tabs.add(browser.picker.close);
            }
        }

        browser.topBar.resize();
    }
}
