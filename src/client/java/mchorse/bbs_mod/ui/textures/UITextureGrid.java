package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IFocusedUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.utils.ScrollFade;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.MathUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Center mosaic grid of folder and texture cards with zoom, selection, and navigation.
 */
public class UITextureGrid extends UIScrollView implements IFocusedUIElement
{
    public static final int GAP = 6;
    public static final int PADDING = 6;
    public static final int MIN_CELL = 48;
    public static final int MAX_CELL = 180;
    public static final int DEFAULT_CELL = 76;

    private final UITextureBrowser browser;
    private boolean focused;
    private int cellSize = DEFAULT_CELL;
    private final List<TextureEntry> selected = new ArrayList<>();
    private final ScrollFade fade = new ScrollFade();
    private long lastClickTime = 0L;
    private TextureEntry lastClickedEntry = null;

    public UITextureGrid(UITextureBrowser browser)
    {
        this.browser = browser;
        this.scroll.scrollItemSize = 1;
        this.scroll.scrollSpeed = 40;
        this.context(this::buildContextMenu);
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
    }

    @Override
    public void selectAll(UIContext context)
    {
        this.selected.clear();
        this.selected.addAll(this.browser.getEntries());
    }

    @Override
    public void unselect(UIContext context)
    {
        this.clearSelection();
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
        return this.selected;
    }

    public boolean isSelected(TextureEntry entry)
    {
        return this.selected.contains(entry);
    }

    public void select(TextureEntry entry, boolean multi)
    {
        if (!multi)
        {
            this.selected.clear();
        }

        if (entry != null && !this.selected.contains(entry))
        {
            this.selected.add(entry);
        }

        TextureTab tab = this.browser.getCurrentTab();

        if (tab != null && !tab.isEditor())
        {
            tab.setSelected(entry != null ? entry.link() : null);
        }

        if (entry != null && entry.isFile())
        {
            this.browser.setInfo(entry.link());
        }
        else
        {
            this.browser.setInfo(null);
        }
    }

    public void clearSelection()
    {
        this.selected.clear();

        TextureTab tab = this.browser.getCurrentTab();

        if (tab != null && !tab.isEditor())
        {
            tab.setSelected(null);
        }
    }

    @Override
    public boolean subMouseScrolled(UIContext context)
    {
        if (this.area.isInside(context))
        {
            if (Window.isCtrlPressed())
            {
                int delta = context.mouseWheel > 0 ? 8 : -8;

                this.setCellSize(this.cellSize + delta);

                return true;
            }

            return this.scroll.mouseScroll(context);
        }

        return super.subMouseScrolled(context);
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.scroll.mouseClicked(context))
        {
            return true;
        }

        if (this.area.isInside(context) && context.mouseButton == 0)
        {
            TextureEntry clicked = this.getEntryAt(context.mouseX, context.mouseY);
            long now = System.currentTimeMillis();
            boolean doubleClick = clicked != null && clicked == this.lastClickedEntry && (now - this.lastClickTime < 400L);

            context.focus(this);
            this.lastClickTime = now;
            this.lastClickedEntry = clicked;

            if (clicked != null)
            {
                boolean multi = Window.isShiftPressed() || Window.isCtrlPressed();

                this.select(clicked, multi);

                if (doubleClick)
                {
                    this.openEntry(clicked);
                }
                else if (clicked.isFile())
                {
                    this.browser.pickTexture(clicked.link());
                }

                return true;
            }
            else
            {
                this.clearSelection();
                this.browser.setInfo(null);

                return true;
            }
        }

        return super.subMouseClicked(context);
    }

    @Override
    public boolean subKeyPressed(UIContext context)
    {
        if (!this.isFocused() || this.browser.isCurrentTabEditor())
        {
            return super.subKeyPressed(context);
        }
        List<TextureEntry> entries = this.browser.getEntries();
        if (entries.isEmpty())
        {
            return super.subKeyPressed(context);
        }
        int columns = Math.max(1, (this.area.w - PADDING * 2 - this.scroll.getScrollbarWidth() + GAP) / (this.cellSize + GAP));
        int current = this.selected.isEmpty() ? 0 : Math.max(0, entries.indexOf(this.selected.getLast()));
        int delta = 0;
        if (context.isPressed(InputCodes.KEY_LEFT)) delta = -1;
        else if (context.isPressed(InputCodes.KEY_RIGHT)) delta = 1;
        else if (context.isPressed(InputCodes.KEY_UP)) delta = -columns;
        else if (context.isPressed(InputCodes.KEY_DOWN)) delta = columns;
        else if (context.isPressed(InputCodes.KEY_ENTER))
        {
            this.openEntry(entries.get(current));
            return true;
        }
        else if (context.isPressed(InputCodes.KEY_F2))
        {
            this.browser.renameSelected();
            return true;
        }
        if (delta != 0)
        {
            int index = Math.max(0, Math.min(entries.size() - 1, current + delta));
            this.select(entries.get(index), Window.isShiftPressed());
            int top = PADDING + index / columns * (this.cellSize + GAP);
            if (top < this.scroll.getScroll()) this.scroll.setScroll(top);
            else if (top + this.cellSize > this.scroll.getScroll() + this.area.h) this.scroll.setScroll(top + this.cellSize - this.area.h);
            return true;
        }
        return super.subKeyPressed(context);
    }

    @Override
    public boolean subMouseReleased(UIContext context)
    {
        this.scroll.mouseReleased(context);

        return super.subMouseReleased(context);
    }

    public void openEntry(TextureEntry entry)
    {
        if (entry == null)
        {
            return;
        }

        if (entry.folder())
        {
            this.browser.navigate(entry.link());
        }
        else
        {
            this.browser.pick(entry.link());
        }
    }

    public TextureEntry getEntryAt(int mouseX, int mouseY)
    {
        if (!this.area.isInside(mouseX, mouseY) || (this.scroll.hasScrollbar() && this.scroll.getScrollArea().isInside(mouseX, mouseY)))
        {
            return null;
        }

        List<TextureEntry> entries = this.browser.getEntries();
        int availableW = Math.max(100, this.area.w - PADDING * 2 - (this.scroll.hasScrollbar() ? this.scroll.getScrollbarWidth() : 0));
        int perRow = Math.max(1, (availableW + GAP) / (this.cellSize + GAP));

        int rx = mouseX - this.area.x - PADDING;
        int ry = mouseY - this.area.y - PADDING + (int) this.scroll.getScroll();

        if (rx < 0 || ry < 0)
        {
            return null;
        }

        int col = rx / (this.cellSize + GAP);
        int row = ry / (this.cellSize + GAP);

        if (col >= perRow)
        {
            return null;
        }

        int inCellX = rx % (this.cellSize + GAP);
        int inCellY = ry % (this.cellSize + GAP);

        if (inCellX > this.cellSize || inCellY > this.cellSize)
        {
            return null;
        }

        int index = row * perRow + col;

        return (index >= 0 && index < entries.size()) ? entries.get(index) : null;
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
            if (!this.selected.contains(entry))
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
                menu.action(Icons.COPY, UIKeys.GENERAL_COPY, this.browser::copySelected);
                menu.action(Icons.CUT, UIKeys.GENERAL_CUT, this.browser::cutSelected);
                menu.action(Icons.DUPE, UIKeys.GENERAL_DUPE, () -> this.browser.duplicateSelected());
                menu.action(Icons.EDIT, UIKeys.GENERAL_EDIT, () -> this.browser.openInEditor(entry.link()));
            }

            menu.action(Icons.EDIT, UIKeys.GENERAL_RENAME, () -> this.browser.renameSelected());
            menu.action(Icons.REMOVE, UIKeys.GENERAL_REMOVE, () -> this.browser.deleteSelected());

            File file = TextureFiles.file(entry.link());

            if (file != null && file.exists())
            {
                menu.action(Icons.FOLDER, UIKeys.TEXTURE_OPEN_FOLDER, () -> UIUtils.openFolder(file.isDirectory() ? file : file.getParentFile()));
            }
        }
        else
        {
            this.browser.fillBlankContextMenu(menu);
        }
    }

    @Override
    public void render(UIContext context)
    {
        List<TextureEntry> entries = this.browser.getEntries();
        int availableW = Math.max(100, this.area.w - PADDING * 2 - (this.scroll.hasScrollbar() ? this.scroll.getScrollbarWidth() : 0));
        int perRow = Math.max(1, (availableW + GAP) / (this.cellSize + GAP));
        int totalRows = (entries.size() + perRow - 1) / perRow;
        int totalH = totalRows > 0 ? (PADDING * 2 + totalRows * this.cellSize + (totalRows - 1) * GAP) : 0;

        this.scroll.setSize(totalH);
        this.scroll.clamp();
        this.scroll.drag(context.mouseX, context.mouseY);

        int scrollY = (int) this.scroll.getScroll();

        context.batcher.clip(this.area, context);

        for (int i = 0; i < entries.size(); i++)
        {
            int col = i % perRow;
            int row = i / perRow;
            int x = this.area.x + PADDING + col * (this.cellSize + GAP);
            int y = this.area.y + PADDING + row * (this.cellSize + GAP) - scrollY;

            if (y + this.cellSize < this.area.y || y > this.area.ey())
            {
                continue;
            }

            TextureEntry entry = entries.get(i);
            boolean hover = this.area.isInside(context) && context.mouseX >= x && context.mouseX < x + this.cellSize
                && context.mouseY >= y && context.mouseY < y + this.cellSize
                && !(this.scroll.hasScrollbar() && this.scroll.getScrollArea().isInside(context.mouseX, context.mouseY));
            boolean selected = this.selected.contains(entry);

            TextureCellRenderer.render(context, entry, x, y, this.cellSize, this.cellSize, hover, selected);
        }

        this.scroll.renderScrollbar(context.batcher);

        context.batcher.unclip(context);
    }
}
