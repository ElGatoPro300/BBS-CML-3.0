package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSMod;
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

        File file = TextureFiles.existingFolder(this.browser.getPath());

        if (file != null)
        {
            menu.action(Icons.FOLDER, UIKeys.TEXTURE_OPEN_FOLDER, () -> UIUtils.openFolder(file));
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
        this.browser.grid.beginRename();
    }

    public void duplicateSelected()
    {
        this.browser.transfers.duplicate(this.browser.grid.getSelected().stream().map(TextureEntry::link).toList());
    }

    public void deleteSelected()
    {
        if (this.browser.transfers.isBusy())
        {
            return;
        }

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

        if (this.copyLinks() && this.browser.getContext() != null)
        {
            this.browser.getContext().notifySuccess(UIKeys.GENERAL_COPY);
        }
    }

    public void cutSelected()
    {
        this.cut = this.browser.grid.getSelected().stream().map(TextureEntry::link).filter(TextureFiles::canModify).toList();

        if (this.copyLinks() && this.browser.getContext() != null)
        {
            this.browser.getContext().notifyInfo(UIKeys.GENERAL_CUT);
        }
    }

    private boolean copyLinks()
    {
        String links = this.browser.grid.getSelected().stream()
            .map((entry) -> entry.link().toString()).collect(Collectors.joining("\n"));

        if (!links.isEmpty())
        {
            Window.setClipboard(links);

            return true;
        }

        return false;
    }

    private List<Link> clipboardLinks()
    {
        String text = Window.getClipboard();
        if (text == null || text.length() > 1048576)
        {
            return List.of();
        }
        return text.lines().limit(1024).filter((line) -> !line.isBlank() && BBSMod.getProvider().getSourceKeys().contains(Link.create(line).source))
            .map(Link::create).filter(link -> TextureFiles.isTexture(link) || TextureFiles.isFolder(link)).distinct().toList();
    }

    public boolean canPaste()
    {
        return !this.clipboardLinks().isEmpty() && !TextureFiles.isReadOnly(this.browser.getPath());
    }

    public void paste()
    {
        List<Link> links = this.clipboardLinks();
        boolean move = !links.isEmpty() && links.stream().allMatch(this.cut::contains);
        this.browser.transfers.transfer(links, this.browser.getPath(), move);

        if (move)
        {
            this.cut = List.of();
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
