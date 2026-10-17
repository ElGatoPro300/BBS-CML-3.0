package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.io.File;
import java.util.List;

/** File prompts and commands; refreshes the browser only after completed operations. */
public final class TextureBrowserActions
{
    private final UITextureBrowser browser;

    public TextureBrowserActions(UITextureBrowser browser)
    {
        this.browser = browser;
    }

    public void openNewMenu(UIIcon button)
    {
        ContextMenuManager menu = new ContextMenuManager();

        menu.action(Icons.FOLDER, UIKeys.TEXTURES_BROWSER_NEW_FOLDER, this::createFolder);
        menu.action(Icons.IMAGE, UIKeys.TEXTURES_BROWSER_NEW_TEXTURE, this::createTexture);

        File file = TextureFiles.file(this.browser.getPath());

        if (file != null && file.exists())
        {
            menu.action(Icons.FOLDER, UIKeys.TEXTURE_OPEN_FOLDER, () -> UIUtils.openFolder(file.isDirectory() ? file : file.getParentFile()));
        }

        UIContext context = this.browser.getContext();

        if (context != null)
        {
            context.replaceContextMenu(menu.create());
        }
    }

    public void fillBlankContextMenu(ContextMenuManager menu)
    {
        menu.action(Icons.ADD, UIKeys.TEXTURES_BROWSER_NEW_FOLDER, this::createFolder);
        menu.action(Icons.IMAGE, UIKeys.TEXTURES_BROWSER_NEW_TEXTURE, this::createTexture);

        if (this.canPaste())
        {
            menu.action(Icons.PASTE, UIKeys.GENERAL_PASTE, this::paste);
        }

        menu.action(Icons.REFRESH, UIKeys.TEXTURES_BROWSER_REFRESH, this.browser::refreshEntries);
    }

    public void createFolder()
    {
        UIPromptOverlayPanel prompt = new UIPromptOverlayPanel(
            UIKeys.TEXTURES_BROWSER_NEW_FOLDER,
            UIKeys.TEXTURES_BROWSER_ENTER_FOLDER_NAME,
            (name) ->
            {
                if (name != null && !name.trim().isEmpty())
                {
                    this.check(TextureFiles.createFolder(this.browser.getPath(), name.trim()) != null);
                    this.browser.refreshEntries();
                    this.browser.tree.refresh();
                }
            }
        );

        UIOverlay.addOverlay(this.browser.getContext(), prompt);
    }

    public void createTexture()
    {
        UIPromptOverlayPanel prompt = new UIPromptOverlayPanel(
            UIKeys.TEXTURES_BROWSER_NEW_TEXTURE,
            UIKeys.TEXTURES_BROWSER_ENTER_TEXTURE_NAME,
            (name) ->
            {
                if (name != null && !name.trim().isEmpty())
                {
                    Link created = TextureFiles.createTexture(this.browser.getPath(), name.trim(), 64, 64);

                    this.check(created != null);

                    this.browser.refreshEntries();

                    if (created != null)
                    {
                        this.browser.openInEditor(created);
                    }
                }
            }
        );

        UIOverlay.addOverlay(this.browser.getContext(), prompt);
    }

    public void renameSelected()
    {
        List<TextureEntry> selected = this.browser.grid.getSelected();

        if (selected.isEmpty())
        {
            return;
        }

        TextureEntry entry = selected.get(0);
        UIPromptOverlayPanel prompt = new UIPromptOverlayPanel(
            UIKeys.GENERAL_RENAME,
            UIKeys.TEXTURES_BROWSER_ENTER_NEW_NAME,
            (name) ->
            {
                if (name != null && !name.trim().isEmpty())
                {
                    Link renamed = TextureFiles.rename(entry.link(), name.trim());

                    if (renamed != null)
                    {
                        this.browser.relocateDocuments(entry.link(), renamed);
                    }

                    this.check(renamed != null);
                    this.browser.refreshEntries();
                    this.browser.tree.refresh();
                }
            }
        );
        prompt.text.setText(entry.name());

        UIOverlay.addOverlay(this.browser.getContext(), prompt);
    }

    public void duplicateSelected()
    {
        for (TextureEntry entry : this.browser.grid.getSelected())
        {
            this.check(TextureFiles.duplicate(entry.link()) != null);
        }

        this.browser.refreshEntries();
    }

    public void deleteSelected()
    {
        List<TextureEntry> selected = List.copyOf(this.browser.grid.getSelected());

        if (selected.isEmpty())
        {
            return;
        }

        UIConfirmOverlayPanel confirm = new UIConfirmOverlayPanel(
            UIKeys.GENERAL_REMOVE,
            UIKeys.TEXTURES_BROWSER_CONFIRM_DELETE,
            (yes) ->
            {
                if (yes)
                {
                    this.browser.closeAffectedDocuments(selected.stream().map(TextureEntry::link).toList(), () ->
                    {
                        for (TextureEntry entry : selected)
                        {
                            this.check(TextureFiles.delete(entry.link()));
                        }

                        this.browser.refreshEntries();
                        this.browser.tree.refresh();
                        this.browser.grid.clearSelection();
                        this.browser.info.set(null);
                    });
                }
            }
        );

        UIOverlay.addOverlay(this.browser.getContext(), confirm);
    }

    public void copySelected()
    {
        List<TextureEntry> selected = this.browser.grid.getSelected();

        if (!selected.isEmpty())
        {
            Window.setClipboard(selected.get(0).link().toString());
        }
    }

    public boolean canPaste()
    {
        String clip = Window.getClipboard();

        return clip != null && clip.startsWith("assets:") && TextureFiles.isTexture(Link.create(clip));
    }

    public void paste()
    {
        String clip = Window.getClipboard();

        if (clip != null && !clip.isEmpty())
        {
            Link from = Link.create(clip);

            this.check(TextureFiles.copy(from, this.browser.getPath()) != null);
            this.browser.refreshEntries();
        }
    }

    private void check(boolean success)
    {
        if (!success)
        {
            this.browser.getContext().notifyError(UIKeys.GENERAL_ERROR);
        }
    }

}
