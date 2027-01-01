package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.resources.LinkPaths;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.textures.TextureProjectIO;
import mchorse.bbs_mod.ui.dashboard.textures.UITextureEditor;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UISaveChangesOverlayPanel;
import mchorse.bbs_mod.utils.resources.Pixels;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** Document lifecycle and identity, shared by individual and batch tab actions. */
public final class TextureBrowserDocuments
{
    private final UITextureBrowser browser;

    public TextureBrowserDocuments(UITextureBrowser browser)
    {
        this.browser = browser;
    }

    public void close(List<TextureTab> tabs, Runnable onComplete)
    {
        this.closeNext(new ArrayList<>(tabs), onComplete, () -> {});
    }

    public void closeAffected(List<Link> links, Runnable onComplete)
    {
        this.closeAffected(links, onComplete, () -> {});
    }

    public void closeAffected(List<Link> links, Runnable onComplete, Runnable onCancel)
    {
        List<TextureTab> affected = new ArrayList<>();

        for (TextureTab tab : this.browser.getTabs())
        {
            if (tab.isEditor() && links.stream().anyMatch((link) -> LinkPaths.contains(link, tab.getEditorLink())))
            {
                affected.add(tab);
            }
        }

        this.closeNext(affected, onComplete, onCancel);
    }

    public void relocate(Link from, Link to)
    {
        for (TextureTab tab : this.browser.getTabs())
        {
            tab.relocate(from, to);
        }

        BBSSettings.textureBrowser.relocate(from, to);
        TexturePins.store(TexturePins.getPins().stream().map((link) -> LinkPaths.relocate(link, from, to)).toList());

        if (this.browser.picker != null && LinkPaths.contains(from, this.browser.picker.current))
        {
            this.browser.picker.selectCurrent(LinkPaths.relocate(this.browser.picker.current, from, to));
        }

        this.browser.refreshView();
    }

    private void closeNext(List<TextureTab> tabs, Runnable onComplete, Runnable onCancel)
    {
        if (tabs.isEmpty())
        {
            onComplete.run();
            return;
        }

        TextureTab tab = tabs.remove(0);
        Runnable next = () ->
        {
            this.closeNow(tab);
            this.closeNext(tabs, onComplete, onCancel);
        };

        if (tab.isEditor() && tab.getEditor().isDirty())
        {
            this.browser.switchTab(this.browser.getTabs().indexOf(tab));
            UISaveChangesOverlayPanel.open(this.browser.getContext(), tab.getEditor().getTexture().toString(),
                () -> tab.getEditor().saveCurrentTexture(next), next, onCancel);
        }
        else
        {
            next.run();
        }
    }

    private void closeNow(TextureTab tab)
    {
        int index = this.browser.getTabs().indexOf(tab);

        if (index >= 0)
        {
            this.browser.saveView();
            Link editedLink = tab.getEditorLink();
            Link selectedLink = tab.getSelected() != null ? tab.getSelected() : editedLink;

            if (tab.isEditor())
            {
                tab.closeEditor();
            }

            if (this.browser.getTabs().size() == 1)
            {
                Link fallbackPath = selectedLink != null ? selectedLink.parent() : new Link("", "");
                tab.setPath(this.browser.getPath() != null && !this.browser.getPath().path.isEmpty() ? this.browser.getPath() : fallbackPath);
                tab.setSelected(selectedLink);
                tab.getState().current().selected = selectedLink == null ? List.of() : List.of(selectedLink);
                this.browser.refreshView();
                return;
            }

            this.browser.getTabs().remove(index);

            int currentIndex = this.browser.getCurrentTabIndex();

            if (currentIndex >= this.browser.getTabs().size())
            {
                currentIndex = this.browser.getTabs().size() - 1;
            }
            else if (currentIndex == index)
            {
                currentIndex = Math.max(0, index - 1);
            }
            else if (currentIndex > index)
            {
                currentIndex--;
            }

            TextureTab targetTab = this.browser.getTabs().get(currentIndex);

            if (targetTab != null && selectedLink != null && !targetTab.isEditor())
            {
                targetTab.setSelected(selectedLink);
            }

            this.browser.activateTab(currentIndex);
        }
    }

    private UITextureEditor createEditor(Link link, Pixels pixels, boolean ignoreNative)
    {
        UITextureEditor editor = new UITextureEditor().saveCallback((savedLink) ->
        {
            if (this.browser.picker != null)
            {
                this.browser.picker.selectCurrent(savedLink);
            }
        });

        editor.renameCallback((newLink) ->
        {
            for (TextureTab tab : this.browser.getTabs())
            {
                if (tab.getEditor() == editor)
                {
                    tab.setEditorLink(newLink);
                    tab.setSelected(newLink);
                    this.browser.tabs.sync();
                    break;
                }
            }
        });

        editor.saveTargetAllowed((target) -> this.browser.getTabs().stream()
            .noneMatch((tab) -> tab.isEditor() && tab.getEditor() != editor && target.equals(tab.getEditorLink())));

        editor.colorSupplier(() -> this.browser.tools.primary.picker.color);
        editor.backgroundSupplier(() -> (float) this.browser.tools.brightness.getValue());
        editor.setBrushSize((int) this.browser.tools.brushSize.getValue());
        editor.setDocument(link, pixels, ignoreNative);
        if (this.browser.picker != null)
        {
            this.browser.picker.configurePreview(editor);
        }
        this.browser.tools.bind(editor);
        editor.full(this.browser.tools.canvasHost);

        return editor;
    }

    public void openInEditor(Link link)
    {
        this.openInEditor(link, false);
    }

    private void openInEditor(Link link, boolean ignoreNative)
    {
        if (link == null)
        {
            return;
        }

        for (int i = 0; i < this.browser.getTabs().size(); i++)
        {
            TextureTab tab = this.browser.getTabs().get(i);

            if (tab.isEditor() && link.equals(tab.getEditorLink()))
            {
                this.browser.switchTab(i);
                return;
            }
        }

        UITextureEditor editor;

        try (InputStream stream = BBSMod.getProvider().getAsset(link))
        {
            Pixels pixels = Pixels.fromPNGStream(stream);
            editor = this.createEditor(link, pixels, ignoreNative);
        }
        catch (Exception e)
        {
            e.printStackTrace();
            File file = TextureFiles.file(link);
            if (!ignoreNative && file != null && new File(file.getPath() + TextureProjectIO.EXTENSION).isFile())
            {
                UIOverlay.addOverlay(this.browser.getContext(), new UIConfirmOverlayPanel(
                    UIKeys.GENERAL_ERROR, UIKeys.TEX_RECOVER_PROJECT.format(link.toString()),
                    (yes) ->
                    {
                        if (yes)
                        {
                            this.openInEditor(link, true);
                        }
                    }));
            }
            else
            {
                this.browser.getContext().notifyError(UIKeys.TEX_PROJECT_ERROR.format(link.toString()));
            }
            return;
        }

        this.browser.saveView();
        TextureTab currentTab = this.browser.getCurrentTab();

        if (currentTab != null && !currentTab.isEditor())
        {
            currentTab.setSelected(link);
            currentTab.setEditor(editor);
            this.browser.refreshView();
        }
        else
        {
            TextureTab newTab = new TextureTab(link.parent());

            newTab.setSelected(link);
            newTab.setEditor(editor);
            this.browser.getTabs().add(newTab);
            this.browser.switchTab(this.browser.getTabs().size() - 1);
        }
    }

}
