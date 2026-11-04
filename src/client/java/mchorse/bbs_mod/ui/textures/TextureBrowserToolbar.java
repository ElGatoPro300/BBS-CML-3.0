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
    private final UIIcon cancel;

    public TextureBrowserToolbar(UITextureBrowser browser)
    {
        this.browser = browser;
        this.navigation = UI.row(1, browser.back, browser.forward, browser.up, browser.history, browser.refresh);
        this.commands = UI.row(2, browser.newBtn,
            this.command(Icons.CUT, UIKeys.GENERAL_CUT, browser::cutSelected),
            this.command(Icons.COPY, UIKeys.GENERAL_COPY, browser::copySelected),
            this.command(Icons.PASTE, UIKeys.GENERAL_PASTE, browser::paste),
            this.command(Icons.EDIT, UIKeys.GENERAL_RENAME, browser::renameSelected),
            this.command(Icons.REMOVE, UIKeys.GENERAL_REMOVE, browser::deleteSelected), browser.sortBtn, browser.view);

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
        UIIcon button = new UIIcon(icon, b -> action.run());
        button.tooltip(label, Direction.BOTTOM);
        return button;
    }

    public void update()
    {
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
