package mchorse.bbs_mod.ui.framework.elements.input.list;

import mchorse.bbs_mod.collab.sync.OversizedRowPainter;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.video.VideoCatalog.Entry;
import mchorse.bbs_mod.video.VideoFavorites;

import java.util.List;
import java.util.function.Consumer;

/**
 * Video library list with clean relative filenames, format badge, inline favorite star,
 * and hover rename/delete actions.
 */
public final class UIVideoList extends UIList<Entry>
{
    private static final int ICON_SLOT = 20;
    private static final int STAR_ACTIVE_COLOR = 0xffffc845;
    private static final int STAR_INACTIVE_COLOR = 0x88aab3c2;
    private static final int BADGE_BG = 0x33ffffff;
    private static final int BADGE_TEXT = 0xffcbd5e1;

    private boolean showFileActions = true;
    private Consumer<Entry> onToggleFavorite;
    private Consumer<Entry> onRename;
    private Consumer<Entry> onDelete;

    public UIVideoList(Consumer<List<Entry>> callback)
    {
        super(callback);

        this.scroll.scrollItemSize = UIStringList.DEFAULT_HEIGHT;
        this.scroll.scrollSpeed *= 2;
    }

    public void setShowFileActions(boolean show)
    {
        this.showFileActions = show;
    }

    public void onToggleFavorite(Consumer<Entry> callback)
    {
        this.onToggleFavorite = callback;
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
        boolean showHoverActions = this.showFileActions && !element.missing() && hover;
        int reservedRight = showHoverActions ? ICON_SLOT * 3 : ICON_SLOT;

        String badge = element.formatBadge();
        int badgeW = badge.isEmpty() || showHoverActions ? 0 : context.batcher.getFont().getWidth(badge) + 8;
        int textMaxW = Math.max(0, rightEdge - x - reservedRight - badgeW - 12);
        String label = context.batcher.getFont().limitToWidth(element.displayName(), textMaxW);
        int textY = y + (this.scroll.scrollItemSize - context.batcher.getFont().getHeight()) / 2;
        int textColor = element.missing() ? Colors.RED : (hover ? Colors.HIGHLIGHT : Colors.WHITE);

        context.batcher.textShadow(label, x + 6, textY, textColor);

        int iconCenterY = y + this.scroll.scrollItemSize / 2;
        int cursorRight = rightEdge;

        /* Slot 0: Favorite star */
        boolean favorite = VideoFavorites.isFavorite(element.id());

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

        if (showHoverActions)
        {
            int removeCenterX = cursorRight - ICON_SLOT / 2;
            boolean removeHover = this.isInsideSlot(context.mouseX, cursorRight);

            context.batcher.icon(Icons.REMOVE, removeHover ? Colors.RED : STAR_INACTIVE_COLOR, removeCenterX, iconCenterY, 0.5F, 0.5F);
            cursorRight -= ICON_SLOT;

            int editCenterX = cursorRight - ICON_SLOT / 2;
            boolean editHover = this.isInsideSlot(context.mouseX, cursorRight);

            context.batcher.icon(Icons.EDIT, editHover ? Colors.WHITE : STAR_INACTIVE_COLOR, editCenterX, iconCenterY, 0.5F, 0.5F);
        }
        else if (badgeW > 0)
        {
            int bx = cursorRight - badgeW - 2;
            int by = y + 4;
            int bh = this.scroll.scrollItemSize - 8;

            context.batcher.box(bx, by, bx + badgeW, by + bh, BADGE_BG);
            context.batcher.text(badge, bx + 4, textY, BADGE_TEXT);
        }

        OversizedRowPainter.paintRow(context, element.id(), x, y, this.area.w, this.scroll.scrollItemSize);
    }

    private boolean handleActionClick(int mouseX, Entry entry)
    {
        int cursorRight = this.getRightEdge();

        if (this.isInsideSlot(mouseX, cursorRight))
        {
            if (this.onToggleFavorite != null)
            {
                this.onToggleFavorite.accept(entry);
            }

            return true;
        }

        cursorRight -= ICON_SLOT;

        if (this.showFileActions && !entry.missing())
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

    private boolean isInsideSlot(int mouseX, int slotRight)
    {
        return mouseX >= slotRight - ICON_SLOT && mouseX < slotRight;
    }
}
