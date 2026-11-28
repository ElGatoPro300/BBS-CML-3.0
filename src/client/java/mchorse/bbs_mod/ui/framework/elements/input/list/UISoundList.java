package mchorse.bbs_mod.ui.framework.elements.input.list;

import mchorse.bbs_mod.audio.SoundCatalog.Entry;
import mchorse.bbs_mod.audio.SoundLikeManager;
import mchorse.bbs_mod.audio.VanillaSoundSource;
import mchorse.bbs_mod.collab.sync.OversizedRowPainter;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.NaturalOrderComparator;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.Consumer;

/**
 * Unified sound list for Custom, Minecraft/mod, and Favorites tabs with inline favorite star,
 * cached imported/download indicator, and optional rename/delete actions.
 */
public final class UISoundList extends UIList<Entry>
{
    private static final int ICON_SLOT = 20;
    private static final int STAR_ACTIVE_COLOR = 0xffffc845;
    private static final int STAR_INACTIVE_COLOR = 0x88aab3c2;
    private static final int IMPORTED_COLOR = 0xff6ee7a8;

    private final SoundLikeManager likeManager;

    private boolean showLocalActions;
    private Consumer<Entry> onToggleFavorite;
    private Consumer<Entry> onImport;
    private Consumer<Entry> onRename;
    private Consumer<Entry> onDelete;

    public UISoundList(Consumer<List<Entry>> callback, SoundLikeManager likeManager)
    {
        super(callback);

        this.likeManager = likeManager;
        this.scroll.scrollItemSize = UIStringList.DEFAULT_HEIGHT;
        this.scroll.scrollSpeed *= 2;
    }

    public void setShowLocalActions(boolean show)
    {
        this.showLocalActions = show;
    }

    public void onToggleFavorite(Consumer<Entry> callback)
    {
        this.onToggleFavorite = callback;
    }

    public void onImport(Consumer<Entry> callback)
    {
        this.onImport = callback;
    }

    public void onRename(Consumer<Entry> callback)
    {
        this.onRename = callback;
    }

    public void onDelete(Consumer<Entry> callback)
    {
        this.onDelete = callback;
    }

    public void selectById(String id)
    {
        if (id == null || id.isEmpty())
        {
            this.deselect();

            return;
        }

        for (int i = 0; i < this.list.size(); i++)
        {
            if (id.equals(this.list.get(i).id()))
            {
                this.setIndex(i);
                this.scroll.scrollIntoView(i * this.scroll.scrollItemSize, this.scroll.scrollItemSize);

                return;
            }
        }

        this.deselect();
    }

    @Override
    protected boolean sortElements()
    {
        this.list.sort((a, b) -> NaturalOrderComparator.compare(true, a.displayName(), b.displayName()));

        return true;
    }

    @Override
    protected String elementToString(UIContext context, int i, Entry element)
    {
        return element == null ? "" : element.displayName();
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.area.isInside(context) && context.mouseButton == 0)
        {
            int visibleIndex = this.scroll.getIndex(context.mouseX, context.mouseY);
            Entry entry = this.getElementAt(visibleIndex);

            if (entry != null && this.handleActionClick(context.mouseX, entry))
            {
                return true;
            }
        }

        return super.subMouseClicked(context);
    }

    @Override
    protected void renderElementPart(UIContext context, Entry element, int i, int x, int y, boolean hover, boolean selected)
    {
        if (element == null)
        {
            return;
        }

        int rightEdge = this.getRightEdge();
        int actionWidth = this.getActionWidth(element);
        int textMaxW = Math.max(0, rightEdge - x - actionWidth - 10);
        String label = context.batcher.getFont().limitToWidth(element.displayName(), textMaxW);
        int textY = y + (this.scroll.scrollItemSize - context.batcher.getFont().getHeight()) / 2;
        int textColor = element.missing() ? Colors.RED : (hover ? Colors.HIGHLIGHT : Colors.WHITE);

        context.batcher.textShadow(label, x + 6, textY, textColor);

        int iconCenterY = y + this.scroll.scrollItemSize / 2;
        int cursorRight = rightEdge;

        /* Slot 0 (rightmost): Favorite star */
        boolean favorite = this.likeManager != null && this.likeManager.isSoundLiked(element.id());

        if (favorite || hover || selected)
        {
            int centerX = cursorRight - ICON_SLOT / 2;
            boolean iconHover = hover && this.isInsideSlot(context.mouseX, cursorRight);
            int color = favorite
                ? STAR_ACTIVE_COLOR
                : (iconHover ? Colors.WHITE : STAR_INACTIVE_COLOR);

            context.batcher.icon(Icons.FAVORITE, color, centerX, iconCenterY, 0.5F, 0.5F);
        }

        cursorRight -= ICON_SLOT;

        /* Slot 1+: Context actions */
        if (!element.local())
        {
            boolean imported = VanillaSoundSource.getImportedLink(element) != null;

            if (imported || hover || selected)
            {
                int centerX = cursorRight - ICON_SLOT / 2;
                boolean iconHover = hover && this.isInsideSlot(context.mouseX, cursorRight);

                if (imported)
                {
                    context.batcher.icon(Icons.CHECKMARK, IMPORTED_COLOR, centerX, iconCenterY, 0.5F, 0.5F);
                }
                else
                {
                    context.batcher.icon(Icons.DOWNLOAD, iconHover ? Colors.WHITE : STAR_INACTIVE_COLOR, centerX, iconCenterY, 0.5F, 0.5F);
                }
            }
        }
        else if (this.showLocalActions && !element.missing() && hover)
        {
            int removeCenterX = cursorRight - ICON_SLOT / 2;
            boolean removeHover = this.isInsideSlot(context.mouseX, cursorRight);

            context.batcher.icon(Icons.REMOVE, removeHover ? Colors.RED : STAR_INACTIVE_COLOR, removeCenterX, iconCenterY, 0.5F, 0.5F);
            cursorRight -= ICON_SLOT;

            int editCenterX = cursorRight - ICON_SLOT / 2;
            boolean editHover = this.isInsideSlot(context.mouseX, cursorRight);

            context.batcher.icon(Icons.EDIT, editHover ? Colors.WHITE : STAR_INACTIVE_COLOR, editCenterX, iconCenterY, 0.5F, 0.5F);
        }

        if (element.local())
        {
            OversizedRowPainter.paintRow(context, element.id(), x, y, this.area.w, this.scroll.scrollItemSize);
        }
    }

    private boolean handleActionClick(int mouseX, Entry entry)
    {
        int cursorRight = this.getRightEdge();

        /* Favorite star */
        if (this.isInsideSlot(mouseX, cursorRight))
        {
            if (this.onToggleFavorite != null)
            {
                this.onToggleFavorite.accept(entry);
            }

            return true;
        }

        cursorRight -= ICON_SLOT;

        if (!entry.local())
        {
            if (this.isInsideSlot(mouseX, cursorRight) && VanillaSoundSource.getImportedLink(entry) == null)
            {
                if (this.onImport != null)
                {
                    this.onImport.accept(entry);
                }

                return true;
            }

            return false;
        }

        if (this.showLocalActions && !entry.missing())
        {
            if (this.isInsideSlot(mouseX, cursorRight))
            {
                if (this.onDelete != null)
                {
                    this.onDelete.accept(entry);
                }

                return true;
            }

            cursorRight -= ICON_SLOT;

            if (this.isInsideSlot(mouseX, cursorRight))
            {
                if (this.onRename != null)
                {
                    this.onRename.accept(entry);
                }

                return true;
            }
        }

        return false;
    }

    private int getRightEdge()
    {
        int scrollbar = this.scroll.scrollSize > this.area.h ? 8 : 0;

        return this.area.ex() - scrollbar;
    }

    private int getActionWidth(Entry entry)
    {
        if (!entry.local())
        {
            return ICON_SLOT * 2;
        }

        return this.showLocalActions && !entry.missing() ? ICON_SLOT * 3 : ICON_SLOT;
    }

    private boolean isInsideSlot(int mouseX, int slotRight)
    {
        return mouseX >= slotRight - ICON_SLOT && mouseX < slotRight;
    }
}
