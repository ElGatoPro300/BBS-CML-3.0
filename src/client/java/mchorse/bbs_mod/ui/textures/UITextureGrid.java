package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.textures.browser.BrowserGridLayout;
import mchorse.bbs_mod.textures.browser.BrowserSelection;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IFocusedUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MathUtils;

import org.lwjgl.glfw.GLFW;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Folder listing with one geometry model for all views and desktop selection gestures. */
public class UITextureGrid extends UIScrollView implements IFocusedUIElement
{
    public static final int GAP = BrowserGridLayout.GAP;
    public static final int PADDING = BrowserGridLayout.PADDING;
    public static final int MIN_CELL = 48;
    public static final int MAX_CELL = 180;
    public static final int DEFAULT_CELL = 76;

    private final UITextureBrowser browser;
    private final BrowserSelection<Link> selection = new BrowserSelection<>();
    private final UITextbox rename;
    private Link renaming;
    private boolean focused;
    private int cellSize = DEFAULT_CELL;
    private long lastClickTime;
    private Link lastClicked;
    private Link collapseOnRelease;
    private boolean marquee;
    private int startX;
    private int startY;
    private List<Link> marqueeBase = List.of();
    private String prefix = "";
    private long typedAt;

    public UITextureGrid(UITextureBrowser browser)
    {
        this.browser = browser;
        this.scroll.scrollItemSize = 1;
        this.scroll.scrollSpeed = 40;
        this.context(this::buildContextMenu);
        this.rename = new UITextbox()
        {
            @Override
            public boolean subKeyPressed(UIContext context)
            {
                if (this.isFocused() && context.isPressed(GLFW.GLFW_KEY_ENTER))
                {
                    UITextureGrid.this.commitRename(this.getText());
                    return true;
                }

                if (this.isFocused() && context.isPressed(GLFW.GLFW_KEY_ESCAPE))
                {
                    UITextureGrid.this.cancelRename();
                    context.focus(UITextureGrid.this);
                    return true;
                }

                return super.subKeyPressed(context);
            }

            @Override
            public void unfocus(UIContext context)
            {
                super.unfocus(context);
                UITextureGrid.this.cancelRename();
            }
        };
        this.rename.setVisible(false);
        this.add(this.rename);
    }

    public BrowserGridLayout geometry()
    {
        String mode = this.browser.preferences().mode.get();
        int width = Math.max(1, this.area.w - (this.scroll.hasScrollbar() ? this.scroll.getScrollbarWidth() : 0));
        return new BrowserGridLayout(width, this.cellSize, !mode.equals("mosaic"), mode.equals("details"));
    }

    @Override
    public boolean isFocused()
    {
        return this.focused;
    }

    @Override
    public void focus(UIContext context)
    {
        this.focused = true;
    }

    @Override
    public void unfocus(UIContext context)
    {
        this.focused = false;
        this.marquee = false;
    }

    @Override
    public void selectAll(UIContext context)
    {
        this.restoreSelection(this.links());
    }

    @Override
    public void unselect(UIContext context)
    {
        this.clearSelection();
    }

    private List<Link> links()
    {
        return this.browser.getEntries().stream().map(TextureEntry::link).toList();
    }

    public int getCellSize()
    {
        return this.cellSize;
    }

    public void setCellSize(int size)
    {
        this.cellSize = MathUtils.clamp(size, MIN_CELL, MAX_CELL);
    }

    public List<TextureEntry> getSelected()
    {
        return this.browser.getEntries().stream().filter(entry -> this.selection.contains(entry.link())).toList();
    }

    public boolean isSelected(TextureEntry entry)
    {
        return this.selection.contains(entry.link());
    }

    public void selectAll()
    {
        List<Link> all = this.links();

        if (!all.isEmpty())
        {
            this.selection.replace(all);
            this.selectionChanged();
        }
    }

    public void select(TextureEntry entry, boolean multi)
    {
        if (entry == null)
        {
            this.clearSelection();
            return;
        }

        if (multi)
        {
            List<Link> selected = new ArrayList<>(this.selection.selected());
            selected.remove(entry.link());
            selected.add(entry.link());
            this.selection.replace(selected);
        }
        else
        {
            this.selection.replace(List.of(entry.link()));
        }

        this.selectionChanged();
    }

    public void restoreSelection(List<Link> links)
    {
        List<Link> visible = this.links();
        this.selection.replace(links.stream().filter(visible::contains).toList());
        this.selectionChanged();
    }

    private void selectionChanged()
    {
        List<TextureEntry> selected = this.getSelected();
        TextureTab tab = this.browser.getCurrentTab();

        if (tab != null && !tab.isEditor())
        {
            tab.setSelected(selected.isEmpty() ? null : selected.getLast().link());
        }

        this.browser.info.setSelection(selected);
    }

    public void clearSelection()
    {
        this.selection.replace(List.of());
        this.marquee = false;
        this.collapseOnRelease = null;
        this.cancelRename();
        this.selectionChanged();
    }

    public void beginRename()
    {
        List<TextureEntry> selected = this.getSelected();

        if (selected.size() != 1 || !TextureFiles.canModify(selected.getFirst().link()) || this.browser.transfers.isBusy())
        {
            return;
        }

        TextureEntry entry = selected.getFirst();
        this.renaming = entry.link();
        this.rename.setText(entry.name());
        this.rename.setVisible(true);
        this.positionRename();
        this.getContext().focus(this.rename);
        this.rename.selectAll(this.getContext());
    }

    public void cancelRename()
    {
        this.renaming = null;
        this.rename.setVisible(false);
    }

    private void commitRename(String name)
    {
        Link from = this.renaming;
        this.cancelRename();
        this.getContext().focus(this);

        if (from != null && !name.equals(TextureEntry.of(from).name()))
        {
            this.browser.transfers.rename(from, name);
        }
    }

    private void positionRename()
    {
        int index = this.links().indexOf(this.renaming);

        if (index < 0)
        {
            this.cancelRename();
            return;
        }

        BrowserGridLayout layout = this.geometry();
        this.rename.relative(this).xy(layout.x(index), layout.y(index) - (int) this.scroll.getScroll()
            + (layout.rows() ? 0 : layout.itemHeight() - 22)).w(layout.rows() ? Math.min(240, layout.itemWidth()) : layout.itemWidth()).h(22);
        this.rename.resize();
    }

    @Override
    public boolean subMouseScrolled(UIContext context)
    {
        if (!this.area.isInside(context))
        {
            return false;
        }

        if (Window.isCtrlPressed())
        {
            this.setCellSize(this.cellSize + (context.mouseWheel > 0 ? 8 : -8));
            this.browser.preferences().cellSize.set(this.cellSize);
            return true;
        }

        return this.scroll.mouseScroll(context);
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.scroll.mouseClicked(context))
        {
            return true;
        }

        if (!this.area.isInside(context))
        {
            return false;
        }

        TextureEntry clicked = this.getEntryAt(context.mouseX, context.mouseY);

        if (context.mouseButton == 2 && clicked != null && clicked.folder())
        {
            this.browser.openTab(clicked.link());
            return true;
        }

        if (context.mouseButton != 0)
        {
            return super.subMouseClicked(context);
        }

        if (this.geometry().details() && context.mouseY < this.area.y + this.geometry().header())
        {
            TextureGridRenderer.sortHeader(this.browser, context.mouseX - this.area.x, this.geometry().width());
            return true;
        }

        context.focus(this);
        boolean control = Window.isCtrlPressed();
        boolean shift = Window.isShiftPressed();
        this.collapseOnRelease = null;

        if (clicked != null)
        {
            long now = System.currentTimeMillis();
            boolean doubleClick = !control && !shift && clicked.link().equals(this.lastClicked) && now - this.lastClickTime < 400L;
            this.lastClickTime = doubleClick ? 0L : now;
            this.lastClicked = clicked.link();

            if (!control && !shift && this.selection.contains(clicked.link()))
            {
                this.collapseOnRelease = clicked.link();
            }
            else
            {
                this.selection.select(this.links(), clicked.link(), control, shift);
                this.selectionChanged();
            }

            if (doubleClick)
            {
                this.openEntry(clicked);
            }
            else if (!control && !shift)
            {
                this.browser.drag.arm(context, clicked);

                if (clicked.isFile())
                {
                    this.browser.pickTexture(clicked.link());
                }
            }
        }
        else
        {
            this.marqueeBase = control || shift ? this.selection.selected() : List.of();
            this.selection.replace(this.marqueeBase);
            this.selectionChanged();
            this.marquee = true;
            this.startX = context.mouseX - this.area.x;
            this.startY = context.mouseY - this.area.y + (int) this.scroll.getScroll();
        }

        return true;
    }

    @Override
    public boolean subKeyPressed(UIContext context)
    {
        if (!this.focused || this.browser.isCurrentTabEditor())
        {
            return false;
        }

        List<Link> entries = this.links();

        if (entries.isEmpty())
        {
            return false;
        }

        int current = entries.indexOf(this.selection.focused());
        int columns = this.geometry().columns();
        int target = Math.max(0, current);

        if (context.isPressed(GLFW.GLFW_KEY_LEFT)) target = current < 0 ? 0 : current - 1;
        else if (context.isPressed(GLFW.GLFW_KEY_RIGHT)) target = current + 1;
        else if (context.isPressed(GLFW.GLFW_KEY_UP)) target = current < 0 ? 0 : current - columns;
        else if (context.isPressed(GLFW.GLFW_KEY_DOWN)) target = current < 0 ? 0 : current + columns;
        else if (context.isPressed(GLFW.GLFW_KEY_HOME)) target = 0;
        else if (context.isPressed(GLFW.GLFW_KEY_END)) target = entries.size() - 1;
        else if (context.isPressed(GLFW.GLFW_KEY_ENTER))
        {
            this.openEntry(this.browser.getEntries().get(target));
            return true;
        }
        else if (context.isPressed(GLFW.GLFW_KEY_F2))
        {
            this.beginRename();
            return true;
        }
        else if (context.isPressed(GLFW.GLFW_KEY_ESCAPE))
        {
            /* Escape only stops a gesture in progress (marquee or drag); otherwise it goes on to close the picker */
            boolean gesture = this.marquee || this.browser.drag.isDragging();

            this.clearSelection();
            this.browser.drag.cancel();

            return gesture;
        }
        else
        {
            return false;
        }

        target = Math.max(0, Math.min(entries.size() - 1, target));
        this.selection.select(entries, entries.get(target), Window.isCtrlPressed(), Window.isShiftPressed());
        this.selectionChanged();
        this.ensureVisible(target);
        return true;
    }

    public void scrollTo(Link link)
    {
        if (link == null)
        {
            return;
        }

        int index = this.links().indexOf(link);

        if (index < 0)
        {
            return;
        }

        BrowserGridLayout layout = this.geometry();

        this.scroll.setSize(layout.height(this.browser.getEntries().size()));
        this.ensureVisible(index);
        this.scroll.clamp();
    }

    private void ensureVisible(int index)
    {
        BrowserGridLayout layout = this.geometry();
        int top = layout.y(index);

        if (top < this.scroll.getScroll() + layout.header())
        {
            this.scroll.setScroll(top - layout.header());
        }
        else if (top + layout.itemHeight() > this.scroll.getScroll() + this.area.h)
        {
            this.scroll.setScroll(top + layout.itemHeight() - this.area.h);
        }
    }

    @Override
    public boolean subTextInput(UIContext context)
    {
        if (!this.focused || Window.isCtrlPressed() || Window.isAltPressed() || Character.isISOControl(context.getInputCharacter()))
        {
            return false;
        }

        long now = System.currentTimeMillis();
        String character = String.valueOf(context.getInputCharacter()).toLowerCase(Locale.ROOT);
        this.prefix = now - this.typedAt > 900L ? character : this.prefix + character;
        this.typedAt = now;
        List<TextureEntry> entries = this.browser.getEntries();
        int start = this.links().indexOf(this.selection.focused());

        for (int offset = 1; offset <= entries.size(); offset++)
        {
            int index = Math.floorMod(start + offset, entries.size());
            TextureEntry entry = entries.get(index);

            if (entry.name().toLowerCase(Locale.ROOT).startsWith(this.prefix))
            {
                this.select(entry, false);
                this.ensureVisible(index);
                break;
            }
        }

        return true;
    }

    @Override
    public boolean subMouseReleased(UIContext context)
    {
        this.scroll.mouseReleased(context);

        if (context.mouseButton == 0)
        {
            this.marquee = false;

            if (this.collapseOnRelease != null && !this.browser.drag.wasDropped())
            {
                this.selection.replace(List.of(this.collapseOnRelease));
                this.selectionChanged();
            }

            this.collapseOnRelease = null;
        }

        return super.subMouseReleased(context);
    }

    public void openEntry(TextureEntry entry)
    {
        if (entry == null)
        {
            return;
        }

        if (entry.folder()) this.browser.navigate(entry.link());
        else this.browser.pick(entry.link());
    }

    public TextureEntry getEntryAt(int mouseX, int mouseY)
    {
        if (!this.area.isInside(mouseX, mouseY) || (this.scroll.hasScrollbar() && this.scroll.getScrollArea().isInside(mouseX, mouseY))
            || (this.geometry().details() && mouseY < this.area.y + this.geometry().header()))
        {
            return null;
        }

        int index = this.geometry().indexAt(mouseX - this.area.x, mouseY - this.area.y + (int) this.scroll.getScroll(), this.browser.getEntries().size());
        return index < 0 ? null : this.browser.getEntries().get(index);
    }

    private void buildContextMenu(ContextMenuManager menu)
    {
        UIContext context = this.getContext();

        if (context == null)
        {
            return;
        }

        TextureEntry entry = this.getEntryAt(context.mouseX, context.mouseY);

        if (entry != null)
        {
            if (!this.selection.contains(entry.link()))
            {
                this.select(entry, false);
            }

            menu.action(Icons.FOLDER, UIKeys.SELECTION_OPEN, () -> this.openEntry(entry));

            if (entry.folder())
            {
                menu.action(Icons.ADD, UIKeys.TEXTURES_BROWSER_OPEN_IN_NEW_TAB, () -> this.browser.openTab(entry.link()));

                boolean pinned = TexturePins.isPinned(entry.link());

                menu.action(Icons.BOOKMARK, pinned ? UIKeys.TEXTURES_BROWSER_UNPIN : UIKeys.TEXTURES_BROWSER_PIN, () ->
                {
                    TexturePins.toggle(entry.link());
                    this.browser.tree.rebuild();
                });
            }
            else
            {
                menu.action(Icons.EDIT, UIKeys.GENERAL_EDIT, () -> this.browser.openInEditor(entry.link()));
                menu.action(Icons.FOLDER, UIKeys.TEXTURES_BROWSER_REVEAL, () -> this.browser.navigation.reveal(entry.link()));
            }

            menu.action(Icons.COPY, UIKeys.GENERAL_COPY, this.browser::copySelected);
            menu.action(Icons.CUT, UIKeys.GENERAL_CUT, this.browser::cutSelected);
            menu.action(Icons.DUPE, UIKeys.GENERAL_DUPE, this.browser::duplicateSelected);

            menu.action(Icons.EDIT, UIKeys.GENERAL_RENAME, () -> this.browser.renameSelected());
            menu.action(Icons.REMOVE, UIKeys.GENERAL_REMOVE, () -> this.browser.deleteSelected());

            File file = TextureFiles.existingFolder(entry.link());

            if (file != null)
            {
                menu.action(Icons.FOLDER, UIKeys.TEXTURE_OPEN_FOLDER, () -> UIUtils.openFolder(file));
            }
        }
        else
        {
            this.browser.fillBlankContextMenu(menu);
        }
    }

    /** Drops the marquee or the drag that a press started, for when the press turns out to be a scroll. */
    public void cancelDrag()
    {
        this.marquee = false;
        this.browser.drag.cancel();
    }

    private void updateMarquee(UIContext context)
    {
        if (!this.marquee)
        {
            return;
        }

        if (!Window.isMouseButtonPressed(0))
        {
            this.marquee = false;
            return;
        }

        if (context.mouseY < this.area.y + 12) this.scroll.setScroll(this.scroll.getScroll() - 5D);
        else if (context.mouseY > this.area.ey() - 12) this.scroll.setScroll(this.scroll.getScroll() + 5D);
        this.scroll.clamp();
        int x = context.mouseX - this.area.x;
        int y = context.mouseY - this.area.y + (int) this.scroll.getScroll();
        BrowserGridLayout layout = this.geometry();
        List<Link> next = new ArrayList<>(this.marqueeBase);
        List<TextureEntry> entries = this.browser.getEntries();

        for (int i = 0; i < entries.size(); i++)
        {
            if (layout.intersects(i, this.startX, this.startY, x, y) && !next.contains(entries.get(i).link()))
            {
                next.add(entries.get(i).link());
            }
        }

        if (!next.equals(this.selection.selected()))
        {
            this.selection.replace(next);
            this.selectionChanged();
        }

        context.batcher.box(this.area.x + Math.min(this.startX, x), this.area.y + Math.min(this.startY, y) - (int) this.scroll.getScroll(),
            this.area.x + Math.max(this.startX, x), this.area.y + Math.max(this.startY, y) - (int) this.scroll.getScroll(), TextureEditorStyle.hover());
        context.batcher.outline(this.area.x + Math.min(this.startX, x), this.area.y + Math.min(this.startY, y) - (int) this.scroll.getScroll(),
            this.area.x + Math.max(this.startX, x), this.area.y + Math.max(this.startY, y) - (int) this.scroll.getScroll(), TextureEditorStyle.accentSoft());
    }

    @Override
    public void render(UIContext context)
    {
        List<TextureEntry> entries = this.browser.getEntries();
        BrowserGridLayout layout = this.geometry();
        this.scroll.setSize(layout.height(entries.size()));
        this.scroll.clamp();
        this.scroll.drag(context.mouseX, context.mouseY);
        int offset = (int) this.scroll.getScroll();
        context.batcher.clip(this.area, context);
        int first = Math.max(0, (offset - layout.header() - PADDING) / layout.stride() * layout.columns());
        int last = Math.min(entries.size(), first + (this.area.h / layout.stride() + 3) * layout.columns());

        for (int i = first; i < last; i++)
        {
            TextureEntry entry = entries.get(i);
            int x = this.area.x + layout.x(i);
            int y = this.area.y + layout.y(i) - offset;
            boolean hover = this.area.isInside(context) && entry.equals(this.getEntryAt(context.mouseX, context.mouseY));

            if (layout.rows())
            {
                TextureGridRenderer.row(this.browser, context, entry, x, y, layout.itemWidth(), hover, this.isSelected(entry), layout.details());
            }
            else
            {
                TextureCellRenderer.render(context, entry, this.browser.images, x, y, layout.itemWidth(), layout.itemHeight(), hover, this.isSelected(entry));
            }
        }

        this.updateMarquee(context);

        if (layout.details())
        {
            TextureGridRenderer.header(this.browser, context, this.area.x + PADDING, this.area.y, layout.itemWidth());
        }

        if (this.rename.isVisible())
        {
            this.positionRename();
            this.rename.render(context);
        }

        this.scroll.renderScrollbar(context.batcher);
        context.batcher.unclip(context);
    }
}
