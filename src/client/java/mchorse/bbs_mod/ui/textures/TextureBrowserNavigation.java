package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.textures.browser.TextureBrowserPreferences;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;

import java.io.File;
import java.util.List;

/** One navigation path for buttons, keyboard, history and search results. */
public final class TextureBrowserNavigation
{
    private final UITextureBrowser browser;

    public TextureBrowserNavigation(UITextureBrowser browser)
    {
        this.browser = browser;
    }

    public void move(int direction)
    {
        TextureTab tab = this.browser.getCurrentTab();

        if (tab != null && !tab.isEditor())
        {
            this.goTo(tab.getHistoryIndex() + direction);
        }
    }

    public void goTo(int index)
    {
        TextureTab tab = this.browser.getCurrentTab();
        this.browser.saveView();

        if (tab != null && tab.getState().move(index))
        {
            this.browser.drag.cancel();
            this.browser.refreshView();
        }
    }

    public void openHistory()
    {
        ContextMenuManager menu = new ContextMenuManager();
        TextureTab tab = this.browser.getCurrentTab();

        if (tab == null)
        {
            return;
        }

        List<Link> history = tab.getHistory();

        for (int i = history.size() - 1; i >= 0; i--)
        {
            int index = i;
            Link path = history.get(i);
            menu.action(Icons.FOLDER, IKey.raw(path.source.isEmpty() ? "assets" : path.toString()),
                i == tab.getHistoryIndex(), () -> this.goTo(index));
        }

        this.browser.getContext().replaceContextMenu(menu.create());
    }

    public void openViewMenu()
    {
        ContextMenuManager menu = new ContextMenuManager();
        TextureBrowserPreferences.Folder preferences = this.browser.preferences();
        menu.action(Icons.GALLERY, UIKeys.TEXTURES_BROWSER_MOSAIC, preferences.mode.get().equals("mosaic"), () -> this.setMode("mosaic"));
        menu.action(Icons.LIST, UIKeys.TEXTURES_BROWSER_LIST, preferences.mode.get().equals("list"), () -> this.setMode("list"));
        menu.action(Icons.PROPERTIES, UIKeys.TEXTURES_BROWSER_DETAILS, preferences.mode.get().equals("details"), () -> this.setMode("details"));
        menu.action(Icons.FOLDER, UIKeys.TEXTURES_BROWSER_RECURSIVE, preferences.recursive.get(), () ->
        {
            preferences.recursive.set(!preferences.recursive.get());
            this.browser.refreshEntries();
        });
        this.browser.getContext().replaceContextMenu(menu.create());
    }

    public void setMode(String mode)
    {
        this.browser.preferences().mode.set(mode);
        this.browser.grid.scroll.setScroll(0D);
        this.browser.grid.cancelRename();
    }

    public void openSortMenu()
    {
        ContextMenuManager menu = new ContextMenuManager();
        TextureBrowserPreferences.Folder preferences = this.browser.preferences();

        for (TextureSort sort : TextureSort.values())
        {
            menu.action(sort.icon, sort.label, preferences.sort.get().equals(sort.id), () -> this.browser.setSort(sort));
        }

        menu.action(Icons.ARROW_UP, UIKeys.TEXTURES_BROWSER_ASCENDING, !preferences.descending.get(), () -> this.direction(false));
        menu.action(Icons.ARROW_DOWN, UIKeys.TEXTURES_BROWSER_DESCENDING, preferences.descending.get(), () -> this.direction(true));
        this.browser.getContext().replaceContextMenu(menu.create());
    }

    private void direction(boolean descending)
    {
        this.browser.preferences().descending.set(descending);
        this.browser.refreshEntries();
    }

    public void submitPath(String text)
    {
        Link path = Link.create(text);
        File file = TextureFiles.file(path);

        if (file != null && !file.isDirectory())
        {
            if (file.isFile() && TextureFiles.isTexture(path))
            {
                this.reveal(path);
            }
            else
            {
                this.browser.getContext().notifyError(UIKeys.GENERAL_ERROR);
            }

            return;
        }

        this.browser.navigate(path);
    }

    public void reveal(Link link)
    {
        this.browser.navigate(link.parent());
        this.browser.selectWhenReady(link);
    }

    public void updateButtons()
    {
        TextureTab tab = this.browser.getCurrentTab();
        this.browser.back.setEnabled(tab != null && tab.getHistoryIndex() > 0);
        this.browser.forward.setEnabled(tab != null && tab.getHistoryIndex() + 1 < tab.getHistory().size());
        this.browser.up.setEnabled(!this.browser.getPath().source.isEmpty());
    }

    public boolean keyPressed(UIContext context)
    {
        if (this.browser.isCurrentTabEditor())
        {
            return false;
        }

        if (Window.isCtrlPressed() && context.isPressed(InputCodes.KEY_L))
        {
            this.browser.editPath();
        }
        else if (Window.isCtrlPressed() && context.isPressed(InputCodes.KEY_F))
        {
            context.focus(this.browser.search);
        }
        else if (context.isPressed(InputCodes.KEY_F5))
        {
            this.browser.reload();
        }
        else if (Window.isAltPressed() && context.isPressed(InputCodes.KEY_LEFT))
        {
            this.move(-1);
        }
        else if (Window.isAltPressed() && context.isPressed(InputCodes.KEY_RIGHT))
        {
            this.move(1);
        }
        else if (Window.isAltPressed() && context.isPressed(InputCodes.KEY_UP))
        {
            this.browser.goUp();
        }
        else if (Window.isCtrlPressed() && context.isPressed(InputCodes.KEY_T))
        {
            this.browser.openTab(this.browser.getPath());
        }
        else if (Window.isCtrlPressed() && context.isPressed(InputCodes.KEY_W))
        {
            this.browser.closeTab(this.browser.getCurrentTabIndex());
        }
        else if ((!context.isFocused() || this.browser.grid.isFocused()) && Window.isCtrlPressed() && context.isPressed(InputCodes.KEY_A))
        {
            this.browser.grid.selectAll();
        }
        else if ((!context.isFocused() || this.browser.grid.isFocused()) && context.isPressed(InputCodes.KEY_BACKSPACE))
        {
            this.browser.goUp();
        }
        else
        {
            return false;
        }

        return true;
    }
}
