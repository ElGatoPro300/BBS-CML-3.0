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
import java.util.stream.Collectors;

/** File prompts and commands; refreshes the browser only after completed operations. */
public final class TextureBrowserActions
{
    private final UITextureBrowser browser;
    private List<Link> cut = List.of();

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
        Link folder = this.browser.getPath();
        UIOverlay.addOverlay(this.browser.getContext(), new UINewTextureOverlayPanel((request) ->
        {
            Link created = TextureFiles.createTexture(folder, request.name(), request.width(), request.height());
            this.check(created != null);
            if (created != null)
            {
                this.browser.refreshEntries();
                this.browser.openInEditor(created);
            }
            return created != null;
        }), 380, 220);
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
        this.cut = List.of();
        this.copyLinks();
    }

    public void cutSelected()
    {
        this.cut = this.browser.grid.getSelected().stream().filter(TextureEntry::isFile).map(TextureEntry::link).filter(TextureFiles::canModify).toList();
        this.copyLinks();
    }

    private void copyLinks()
    {
        String links = this.browser.grid.getSelected().stream().filter(TextureEntry::isFile)
            .map((entry) -> entry.link().toString()).collect(Collectors.joining("\n"));
        if (!links.isEmpty())
        {
            Window.setClipboard(links);
        }
    }

    private List<Link> clipboardLinks()
    {
        String text = Window.getClipboard();
        if (text == null || text.length() > 1048576)
        {
            return List.of();
        }
        return text.lines().limit(1024).filter((line) -> line.startsWith("assets:"))
            .map(Link::create).filter(TextureFiles::isTexture).distinct().toList();
    }

    public boolean canPaste()
    {
        return !this.clipboardLinks().isEmpty() && !TextureFiles.isReadOnly(this.browser.getPath());
    }

    public void paste()
    {
        List<Link> links = this.clipboardLinks();
        for (Link from : links)
        {
            boolean move = this.cut.contains(from);
            if (move && from.parent().equals(this.browser.getPath()))
            {
                continue;
            }
            Link result = move ? TextureFiles.move(from, this.browser.getPath()) : TextureFiles.copy(from, this.browser.getPath());
            this.check(result != null);
            if (move && result != null)
            {
                this.browser.relocateDocuments(from, result);
                this.cut = this.cut.stream().filter((link) -> !link.equals(from)).toList();
            }
        }
        this.browser.refreshEntries();
        this.browser.tree.refresh();
    }

    private void check(boolean success)
    {
        if (!success)
        {
            this.browser.getContext().notifyError(UIKeys.GENERAL_ERROR);
        }
    }

}
