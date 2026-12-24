package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.resources.LinkPaths;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;

/** Snapshot the dragged identities so hovering another tab cannot change the operation. */
public final class TextureBrowserDrag
{
    private final UITextureBrowser browser;
    private List<Link> links = List.of();
    private int startX;
    private int startY;
    private boolean dragging;
    private boolean dropped;
    private TextureTab hoveredTab;
    private long hoverSince;

    public TextureBrowserDrag(UITextureBrowser browser)
    {
        this.browser = browser;
    }

    public void arm(UIContext context, TextureEntry entry)
    {
        this.cancel();

        if (this.browser.transfers.isBusy())
        {
            return;
        }

        this.links = this.browser.grid.getSelected().stream().map(TextureEntry::link).toList();
        this.startX = context.mouseX;
        this.startY = context.mouseY;
    }

    public boolean isDragging()
    {
        return this.dragging;
    }

    public boolean wasDropped()
    {
        return this.dropped;
    }

    public void cancel()
    {
        this.links = List.of();
        this.dragging = false;
        this.dropped = false;
        this.hoveredTab = null;
    }

    private Link target(UIContext context)
    {
        if (this.browser.tree.area.isInside(context))
        {
            return this.browser.tree.hoveredFolder(context);
        }

        for (UITextureBrowserTabElement element : this.browser.tabs.getChildren(UITextureBrowserTabElement.class))
        {
            if (element.area.isInside(context) && !element.getTab().isEditor())
            {
                return element.getTab().getPath();
            }
        }

        if (this.browser.crumbs.area.isInside(context))
        {
            return this.browser.crumbs.hoveredFolder();
        }

        if (this.browser.grid.area.isInside(context))
        {
            TextureEntry entry = this.browser.grid.getEntryAt(context.mouseX, context.mouseY);
            return entry != null && entry.folder() ? entry.link() : this.browser.getPath();
        }

        return null;
    }

    private boolean valid(Link target)
    {
        return target != null && !TextureFiles.isReadOnly(target)
            && this.links.stream().noneMatch(source -> source.equals(target) || LinkPaths.contains(source, target));
    }

    public boolean release(UIContext context)
    {
        if (context.mouseButton != 0 || this.links.isEmpty())
        {
            return false;
        }

        boolean moved = this.dragging || Math.abs(context.mouseX - this.startX) > 5 || Math.abs(context.mouseY - this.startY) > 5;
        List<Link> sources = this.links;
        Link target = this.target(context);
        boolean valid = this.valid(target);
        this.cancel();
        this.dropped = moved;

        if (moved && valid)
        {
            boolean move = !Window.isCtrlPressed() && sources.stream().allMatch(TextureFiles::canModify);
            this.browser.transfers.transfer(sources, target, move);
        }

        return moved;
    }

    public void render(UIContext context)
    {
        if (this.links.isEmpty())
        {
            return;
        }

        if (!Window.isMouseButtonPressed(0))
        {
            this.cancel();
            return;
        }

        this.dragging |= Math.abs(context.mouseX - this.startX) > 5 || Math.abs(context.mouseY - this.startY) > 5;

        if (!this.dragging)
        {
            return;
        }

        Link target = this.target(context);
        boolean valid = this.valid(target);
        int x = context.mouseX + 12;
        int y = context.mouseY + 12;
        String count = UIKeys.TEXTURES_BROWSER_SELECTION_COUNT.format(this.links.size()).get();
        String path = target == null ? "" : target.toString();
        int width = Math.max(context.batcher.getFont().getWidth(count), context.batcher.getFont().getWidth(path)) + 30;
        context.batcher.box(x, y, x + width, y + 38, BBSSettings.surfaceDark());
        context.batcher.outline(x, y, x + width, y + 38, valid ? TextureEditorStyle.accent() : Colors.RED);
        context.batcher.icon(Window.isCtrlPressed() || this.links.stream().anyMatch(link -> !TextureFiles.canModify(link)) ? Icons.COPY : Icons.CUT,
            0xffffffff, x + 4, y + 3);
        context.batcher.textShadow(count, x + 24, y + 6, 0xffffffff);
        context.batcher.textShadow(path, x + 4, y + 23, 0xffcccccc);
        this.hoverTab(context);
    }

    private void hoverTab(UIContext context)
    {
        TextureTab hovered = null;

        for (UITextureBrowserTabElement element : this.browser.tabs.getChildren(UITextureBrowserTabElement.class))
        {
            if (element.area.isInside(context) && !element.getTab().isEditor())
            {
                hovered = element.getTab();
            }
        }

        if (hovered != this.hoveredTab)
        {
            this.hoveredTab = hovered;
            this.hoverSince = System.currentTimeMillis();
        }
        else if (hovered != null && hovered != this.browser.getCurrentTab() && System.currentTimeMillis() - this.hoverSince > 650L)
        {
            List<Link> sources = this.links;
            this.browser.switchTab(this.browser.getTabs().indexOf(hovered));
            this.links = sources;
            this.dragging = true;
        }
    }
}
