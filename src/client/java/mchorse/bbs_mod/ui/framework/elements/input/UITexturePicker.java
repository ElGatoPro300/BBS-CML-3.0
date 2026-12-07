package mchorse.bbs_mod.ui.framework.elements.input;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.importers.IImportPathProvider;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.dashboard.textures.UITextureEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIFilteredLinkList;
import mchorse.bbs_mod.ui.framework.elements.input.multilink.UIMultiLinkEditor;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.EventPropagation;
import mchorse.bbs_mod.ui.textures.TextureFiles;
import mchorse.bbs_mod.ui.textures.UITextureBrowser;
import mchorse.bbs_mod.ui.textures.UITextureBrowserTabs;
import mchorse.bbs_mod.ui.textures.UITextureFindOverlayPanel;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.resources.FilteredLink;
import mchorse.bbs_mod.utils.resources.MultiLink;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Texture picker GUI element.
 * Embeds the Windows Explorer style {@link UITextureBrowser} and supports Multi-skins.
 */
public class UITexturePicker extends UIElement implements IImportPathProvider
{
    public static final int MULTI_SIDEBAR_W = 140;

    public final UITextureBrowser browser;
    public final UIIcon close;

    public final UIButton multi;
    public final UIElement multiSidebar;
    public final UIElement multiHeader;
    public final UIFilteredLinkList multiList;
    public final UIMultiLinkEditor editor;

    public final UIElement buttons;
    public final UIIcon add;
    public final UIIcon remove;
    public final UIIcon edit;

    public Consumer<Link> callback;
    public MultiLink multiLink;
    public FilteredLink currentFiltered;
    public Link current;

    private boolean canBeClosed = true;
    private String previewModel = "";
    private ModelForm previewForm;
    private String previewMaterial = "";

    public static UITexturePicker open(UIContext context, Link current, Consumer<Link> callback)
    {
        return open(context.menu.overlay, current, callback);
    }

    public static UITexturePicker open(UIElement parent, Link current, Consumer<Link> callback)
    {
        if (!parent.getChildren(UITexturePicker.class).isEmpty())
        {
            return null;
        }

        UITexturePicker picker = new UITexturePicker(callback);

        picker.full(parent);
        picker.resize();
        picker.fill(current);

        parent.add(picker);

        return picker;
    }

    public static void findAllTextures(UIContext context, Link current, Consumer<String> callback)
    {
        List<String> list = new ArrayList<>();

        for (Link link : BBSMod.getProvider().getLinksFromPath(Link.assets("")))
        {
            String string = link.toString();

            if (TextureFiles.isTexture(link) && !string.contains(":textures/banners/"))
            {
                list.add(string);
            }
        }

        for (Link link : BBSMod.getProvider().getLinksFromPath(new Link("http", "")))
        {
            String string = link.toString();

            if (TextureFiles.isTexture(link))
            {
                list.add(string);
            }
        }

        for (Link link : BBSMod.getProvider().getLinksFromPath(new Link("https", "")))
        {
            String string = link.toString();

            if (TextureFiles.isTexture(link))
            {
                list.add(string);
            }
        }

        UITextureFindOverlayPanel panel = new UITextureFindOverlayPanel(list, current, callback);

        UIOverlay.addOverlay(context, panel, 560, 340);
    }

    public UITexturePicker(Consumer<Link> callback)
    {
        this.callback = callback;

        this.close = new UIIcon(Icons.CLOSE, (b) -> this.close());
        this.multi = new UIButton(UIKeys.TEXTURE_MULTISKIN, (b) -> this.toggleMulti());

        this.browser = new UITextureBrowser(this);
        this.browser.full(this);

        this.browser.topBar.add(this.multi);
        this.browser.layoutTopBar();

        /* MultiSkin UI Sidebar */
        this.multiSidebar = new UIElement();
        this.multiSidebar.relative(this).x(0).y(0).w(MULTI_SIDEBAR_W).h(1F);

        int topH = UITextureBrowserTabs.TABS_HEIGHT + UITextureBrowser.TOP_BAR_H;

        this.multiHeader = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                super.render(context);

                int iconY = this.area.y + (this.area.h - 16) / 2;
                int textY = this.area.y + (this.area.h - context.batcher.getFont().getHeight()) / 2;

                context.batcher.icon(Icons.MATERIAL, this.area.x + 8, iconY);
                context.batcher.textShadow(UIKeys.TEXTURE_MULTISKIN.get(), this.area.x + 28, textY, Colors.WHITE);
                context.batcher.box(this.area.x, this.area.ey() - 1, this.area.ex(), this.area.ey(), BBSSettings.outlineFor(BBSSettings.surfaceDark()));
            }
        };
        this.multiHeader.relative(this.multiSidebar).x(0).y(0).w(1F).h(topH);

        this.buttons = new UIElement();
        this.add = new UIIcon(Icons.ADD, (b) -> this.addMulti());
        this.add.tooltip(UIKeys.TEXTURE_MULTISKIN_ADD);
        this.remove = new UIIcon(Icons.REMOVE, (b) -> this.removeMulti());
        this.remove.tooltip(UIKeys.TEXTURE_MULTISKIN_REMOVE);
        this.edit = new UIIcon(Icons.EDIT, (b) -> this.toggleEditor());
        this.edit.tooltip(UIKeys.TEXTURE_MULTISKIN_EDIT);

        this.buttons.relative(this.multiSidebar).x(6).y(1F, -28).w(1F, -12).h(22);
        this.add.relative(this.buttons).set(0, 0, 22, 22);
        this.remove.relative(this.buttons).set(26, 0, 22, 22);
        this.edit.relative(this.buttons).wh(22, 22).x(1F, -22);

        this.buttons.add(this.add, this.remove, this.edit);

        this.multiList = new UIFilteredLinkList((list) ->
        {
            if (!list.isEmpty())
            {
                this.setFilteredLink(list.get(0));
            }
        });
        this.multiList.sorting();
        this.multiList.relative(this.multiSidebar).x(6).y(topH + 4).w(1F, -12).hTo(this.buttons.getFlex(), -6);

        this.multiSidebar.add(this.multiHeader, this.multiList, this.buttons);
        this.multiSidebar.setVisible(false);

        /* Canvas Editor */
        this.editor = new UIMultiLinkEditor(this);
        this.editor.relative(this).x(MULTI_SIDEBAR_W).y(0).w(1F, -MULTI_SIDEBAR_W).h(1F);
        this.editor.setVisible(false);

        this.add(this.browser, this.multiSidebar, this.editor);

        this.keys().register(Keys.TEXTURE_PICKER_FIND, () ->
        {
            findAllTextures(this.getContext(), this.current, (s) ->
            {
                this.selectCurrent(Link.create(s));
            });
        });

        this.keys().register(Keys.CLOSE, this::close)
            .active(() -> this.canBeClosed || this.editor.isVisible() || this.browser.isCurrentTabEditor());
        /* Focused children handle their own Escape first; the picker owns the remaining close action. */
        this.keys().ignoreFocus();

        this.markContainer().eventPropagataion(EventPropagation.BLOCK);
    }

    public UITexturePicker previewModel(String model)
    {
        this.previewModel = model;

        return this;
    }

    public UITexturePicker previewMaterial(ModelForm form, String material)
    {
        this.previewModel = form.model.get();
        this.previewForm = new ModelForm();
        this.previewForm.copy(form);
        this.previewMaterial = material;
        return this;
    }

    public void configurePreview(UITextureEditor editor)
    {
        if (this.previewForm != null) editor.getPreviewModel().copy(this.previewForm);
        else editor.getPreviewModel().model.set(this.previewModel);
        editor.setPreviewMaterial(this.previewMaterial);
    }

    public String getPreviewModel()
    {
        return this.previewModel;
    }

    public boolean isCanBeClosed()
    {
        return this.canBeClosed;
    }

    public UITexturePicker cantBeClosed()
    {
        this.close.removeFromParent();
        this.eventPropagataion(EventPropagation.PASS);
        this.canBeClosed = false;
        this.browser.layoutTopBar();

        return this;
    }

    public UITexturePicker noMulti()
    {
        this.multi.removeFromParent();
        this.browser.layoutTopBar();

        return this;
    }

    public void fill(Link link)
    {
        if (link instanceof MultiLink)
        {
            this.setMulti(link, false);
        }
        else
        {
            this.current = link;
            Link folder = (link != null && !link.path.isEmpty()) ? link.parent() : this.getDefaultFolder();

            this.browser.navigate(folder);

            if (link != null)
            {
                this.browser.selectByLink(link);
            }
        }
    }

    /**
     * Folder opened when there is no current texture: the one from the settings if it is still
     * a folder of the assets, otherwise the root of the assets.
     */
    private Link getDefaultFolder()
    {
        Link root = Link.assets("");
        Link configured = BBSSettings.textureDefaultPath.get();

        if (configured == null || configured.path.isEmpty())
        {
            return root;
        }

        Link folder = configured.path.endsWith("/") ? configured : configured.parent();

        return TextureFiles.isFolder(folder) ? folder : root;
    }

    public void selectCurrent(Link link)
    {
        this.current = link;

        if (this.multiLink != null && this.currentFiltered != null)
        {
            this.currentFiltered.path = link;
            this.multiLink.recalculateId();
            this.multiList.update();

            if (this.callback != null)
            {
                this.callback.accept(this.multiLink);
            }
        }
        else if (this.callback != null)
        {
            this.callback.accept(link);
        }

        this.browser.setInfo(link);
    }

    public void pick(Link link)
    {
        this.selectCurrent(link);
    }

    public void openInEditor(Link link)
    {
        this.browser.openInEditor(link);
    }

    protected void toggleMulti()
    {
        if (this.multiLink != null)
        {
            this.setMulti(this.multiLink.children.isEmpty() ? this.current : this.multiLink.children.get(0).path, true);
        }
        else
        {
            Link base = this.current != null ? this.current : Link.assets("textures/default.png");

            this.setMulti(new MultiLink(base.toString()), true);
        }
    }

    protected void setMulti(Link skin, boolean notify)
    {
        if (this.editor.isVisible())
        {
            this.toggleEditor();
        }

        boolean show = skin instanceof MultiLink;

        if (show)
        {
            this.multiLink = (MultiLink) ((MultiLink) skin).copy();
            FilteredLink first = this.multiLink.children.isEmpty() ? null : this.multiLink.children.get(0);

            this.multiList.setList(this.multiLink.children);
            this.multiList.setIndex(this.multiLink.children.isEmpty() ? -1 : 0);
            this.setFilteredLink(first);

            this.multiSidebar.relative(this).x(0).y(0).w(MULTI_SIDEBAR_W).h(1F);
            this.browser.relative(this).x(MULTI_SIDEBAR_W).y(0).w(1F, -MULTI_SIDEBAR_W).h(1F);
            this.editor.relative(this).x(MULTI_SIDEBAR_W).y(0).w(1F, -MULTI_SIDEBAR_W).h(1F);
        }
        else
        {
            this.multiLink = null;
            this.currentFiltered = null;
            this.browser.relative(this).x(0).y(0).w(1F).h(1F);
        }

        if (notify)
        {
            if (show && this.callback != null)
            {
                this.multiLink.recalculateId();
                this.callback.accept(skin);
            }
            else
            {
                this.selectCurrent(skin);
            }
        }

        this.multiSidebar.setVisible(show);
        this.resize();
    }

    private void addMulti()
    {
        if (this.multiLink == null)
        {
            return;
        }

        FilteredLink filtered = this.currentFiltered != null ? this.currentFiltered.copyFiltered() : new FilteredLink(this.current != null ? this.current : Link.assets(""));

        this.multiList.add(filtered);
        this.multiList.setIndex(this.multiList.getList().size() - 1);
        this.setFilteredLink(this.multiList.getCurrent().get(0));

        this.multiLink.recalculateId();

        if (this.callback != null)
        {
            this.callback.accept(this.multiLink);
        }
    }

    private void removeMulti()
    {
        int index = this.multiList.getIndex();

        if (index >= 0 && this.multiList.getList().size() > 1)
        {
            this.multiList.getList().remove(index);
            this.multiList.update();
            this.multiList.setIndex(Math.max(0, index - 1));

            if (this.multiList.getIndex() >= 0)
            {
                this.setFilteredLink(this.multiList.getCurrent().get(0));
            }

            this.multiLink.recalculateId();

            if (this.callback != null)
            {
                this.callback.accept(this.multiLink);
            }
        }
    }

    private void setFilteredLink(FilteredLink location)
    {
        this.currentFiltered = location;

        if (location != null)
        {
            this.current = location.path;
            this.editor.setLink(location);

            if (location.path != null && !location.path.path.isEmpty())
            {
                Link folder = location.path.parent();

                this.browser.navigate(folder);
                this.browser.selectByLink(location.path);
            }
        }
    }

    public void toggleEditor()
    {
        this.editor.toggleVisible();
        this.browser.setVisible(!this.editor.isVisible());

        if (this.editor.isVisible())
        {
            this.editor.resetView();
        }
    }

    public void close()
    {
        if (this.editor != null && this.editor.isVisible())
        {
            this.toggleEditor();
            return;
        }

        if (this.browser.isCurrentTabEditor())
        {
            this.browser.closeTab(this.browser.getCurrentTabIndex());
            return;
        }

        if (!this.canBeClosed)
        {
            return;
        }

        this.browser.closeDocuments(this::finishClose);
    }

    private void finishClose()
    {
        boolean wasVisible = this.hasParent();

        if (this.editor != null)
        {
            this.editor.close();
        }

        this.removeFromParent();

        if (this.callback != null && wasVisible)
        {
            if (this.multiLink != null)
            {
                this.multiLink.recalculateId();
            }

            this.callback.accept(this.multiLink != null ? this.multiLink : this.current);
        }
    }

    @Override
    protected void onRemove(UIElement parent)
    {
        UIContext context = parent.getContext();
        if (context != null && context.activeElement instanceof UIElement focused)
        {
            for (UIElement element = focused; element != null; element = element.getParent())
            {
                if (element == this)
                {
                    context.unfocus();
                    break;
                }
            }
        }
        super.onRemove(parent);
    }

    @Override
    public File getImporterPath()
    {
        return TextureFiles.file(this.browser.getPath());
    }

    @Override
    public void render(UIContext context)
    {
        if (this.multiSidebar.isVisible())
        {
            Area multiArea = this.multiSidebar.area;

            if (BBSSettings.isSurfaceBlur())
            {
                UIHomeBackground.renderAuroraSurface(context, multiArea);
            }
            else
            {
                multiArea.render(context.batcher, BBSSettings.surfaceDark());
            }

            int sidebarWash = 0x22000000;
            context.batcher.box(multiArea.x, multiArea.y, multiArea.ex(), multiArea.ey(), sidebarWash);
            context.batcher.box(multiArea.ex() - 1, multiArea.y, multiArea.ex(), multiArea.ey(), BBSSettings.outlineFor(BBSSettings.surfaceDark()));
        }

        super.render(context);
    }
}
