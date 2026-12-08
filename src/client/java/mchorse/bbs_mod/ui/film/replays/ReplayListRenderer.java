package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.presence.CollabTimelineCursorRenderer;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;

/**
 * Animated folder layout, hit-testing, and row rendering for {@link UIReplayList}.
 */
final class ReplayListRenderer
{
    private final UIReplayList list;
    private final ReplayCategoryController categories;
    private final ReplayCategoryAnimator categoryAnimator;
    private int activeClipBottom = Integer.MAX_VALUE;

    ReplayListRenderer(UIReplayList list, ReplayCategoryController categories, ReplayCategoryAnimator categoryAnimator)
    {
        this.list = list;
        this.categories = categories;
        this.categoryAnimator = categoryAnimator;
    }

    int computeAnimatedScrollSize()
    {
        List<ReplayListEntry> entries = this.list.getEntries();
        int s = this.list.scroll.scrollItemSize;
        int total = 0;

        for (int i = 0; i < entries.size(); i++)
        {
            ReplayListEntry entry = entries.get(i);

            if (entry.isFolder())
            {
                total += s;

                int childrenCount = this.countFolderChildren(entries, i);

                if (childrenCount > 0)
                {
                    String cat = Replay.normalizeCategory(entry.folderName);
                    float progress = this.categoryAnimator.getValue(cat, this.list.collapsedCategories.contains(cat));

                    total += Math.round(childrenCount * s * progress);
                    i += childrenCount;
                }
            }
            else
            {
                total += s;
            }
        }

        return total;
    }

    int getReplayEntryIndexAt(int mouseX, int mouseY, boolean allowEmptyTail)
    {
        if (this.list.isFilteringEntries() || !this.categoryAnimator.isAnimating())
        {
            return this.list.scroll.getIndex(mouseX, mouseY);
        }

        if (!this.list.area.isInside(mouseX, mouseY))
        {
            return -1;
        }

        List<ReplayListEntry> entries = this.list.getEntries();
        int s = this.list.scroll.scrollItemSize;
        int y = this.list.area.y - (int) this.list.scroll.getScroll();

        for (int i = 0; i < entries.size(); i++)
        {
            ReplayListEntry entry = entries.get(i);

            if (entry.isFolder())
            {
                if (mouseY >= y && mouseY < y + s)
                {
                    return i;
                }

                y += s;

                int childrenCount = this.countFolderChildren(entries, i);

                if (childrenCount > 0)
                {
                    String cat = Replay.normalizeCategory(entry.folderName);
                    float progress = this.categoryAnimator.getValue(cat, this.list.collapsedCategories.contains(cat));
                    int visibleH = Math.round(childrenCount * s * progress);

                    if (mouseY >= y && mouseY < y + visibleH)
                    {
                        int offset = Math.min(childrenCount - 1, (mouseY - y) / s);

                        return i + 1 + offset;
                    }

                    y += visibleH;
                    i += childrenCount;
                }
            }
            else
            {
                if (mouseY >= y && mouseY < y + s)
                {
                    return i;
                }

                y += s;
            }
        }

        return allowEmptyTail && mouseY >= y ? -2 : -1;
    }

    void renderAnimatedList(UIContext context)
    {
        List<ReplayListEntry> entries = this.list.getEntries();
        int s = this.list.scroll.scrollItemSize;
        int y = this.list.area.y - (int) this.list.scroll.getScroll();
        int dragging = this.list.getDraggingIndex();
        boolean isDragging = this.list.isDraggingEntry();

        for (int i = 0; i < entries.size(); i++)
        {
            ReplayListEntry entry = entries.get(i);

            if (entry.isFolder())
            {
                if (y + s >= this.list.area.y && y < this.list.area.ey())
                {
                    boolean hover = this.isRowHovered(context, y, y + s);

                    this.list.renderEntry(context, entry, i, this.list.area.x, y, hover, this.list.current.contains(i));
                }

                y += s;

                int childrenCount = this.countFolderChildren(entries, i);

                if (childrenCount > 0)
                {
                    y += this.renderAnimatedFolderChildren(context, entries, entry, i, y, childrenCount, s, isDragging, dragging);
                    i += childrenCount;
                }
            }
            else
            {
                if (y + s >= this.list.area.y && y < this.list.area.ey() && !(isDragging && dragging == i))
                {
                    boolean hover = this.isRowHovered(context, Math.max(this.list.area.y, y), Math.min(this.list.area.ey(), y + s));

                    this.list.renderEntry(context, entry, i, this.list.area.x, y, hover, this.list.current.contains(i));
                }

                y += s;
            }
        }
    }

    void renderElementPart(UIContext context, ReplayListEntry element, int i, int x, int y, boolean hover, boolean selected)
    {
        if (element.isFolder())
        {
            this.renderFolderRow(context, element, x, y, hover);

            return;
        }

        if (element.isGroup())
        {
            this.renderGroupRow(context, element, x, y, hover);

            return;
        }

        if (element.indent > 0 && !element.categoryName.isEmpty())
        {
            int guideColor = Colors.setA(this.categories.getColor(this.list.panel.getData(), element.categoryName), 0.35F);

            context.batcher.box(x + 5, y, x + 6, y + this.list.scroll.scrollItemSize, guideColor);
        }

        x += element.indent;

        Replay replay = element.replay;

        if (replay.enabled.get())
        {
            this.list.renderSuperElementPart(context, element, i, x, y, hover, selected);
        }
        else
        {
            context.batcher.textShadow(
                this.list.formatEntryLabel(context, i, element),
                x + 4,
                y + (this.list.scroll.scrollItemSize - context.batcher.getFont().getHeight()) / 2,
                hover ? Colors.mulRGB(Colors.HIGHLIGHT, 0.75F) : Colors.GRAY
            );
        }

        Form form = replay.form.get();

        if (form != null)
        {
            int clipBottom = Math.min(y + 20, this.activeClipBottom);

            if (clipBottom > y + 2)
            {
                int formX = this.list.area.x + this.list.area.w - 30;

                context.batcher.clip(formX, y, 40, clipBottom - y, context);

                int formY = y - 10;

                FormUtilsClient.renderUI(form, context, formX, formY, formX + 40, formY + 40);

                context.batcher.unclip(context);

                if (replay.fp.get() && formY + 20 < clipBottom)
                {
                    context.batcher.outlinedIcon(Icons.ARROW_UP, formX, formY + 20, 0.5F, 0.5F);
                }
            }
        }

        Film film = this.list.panel.getData();

        if (film != null && film.getId() != null)
        {
            int globalIndex = film.replays.getList().indexOf(replay);

            CollabTimelineCursorRenderer.renderReplayRowPresence(context, film.getId(), globalIndex, this.list.area.ex(), y, this.list.scroll.scrollItemSize);
        }
    }

    private int renderAnimatedFolderChildren(
        UIContext context,
        List<ReplayListEntry> entries,
        ReplayListEntry folder,
        int folderIndex,
        int topY,
        int childrenCount,
        int s,
        boolean isDragging,
        int dragging
    )
    {
        String cat = Replay.normalizeCategory(folder.folderName);
        boolean collapsed = this.list.collapsedCategories.contains(cat);
        float progress = this.categoryAnimator.getValue(cat, collapsed);
        int visibleH = Math.round(childrenCount * s * progress);
        int blockTop = Math.max(this.list.area.y, topY);
        int blockBottom = Math.min(this.list.area.ey(), topY + visibleH);

        if (visibleH > 0 && blockBottom > blockTop)
        {
            this.activeClipBottom = blockBottom;
            context.batcher.clip(this.list.area.x, blockTop, this.list.area.w, blockBottom - blockTop, context);

            try
            {
                for (int k = 1; k <= childrenCount; k++)
                {
                    int childIndex = folderIndex + k;
                    int childY = topY + (k - 1) * s;

                    if (childY + s <= blockTop || childY >= blockBottom || (isDragging && dragging == childIndex))
                    {
                        continue;
                    }

                    boolean childHover = this.isRowHovered(context, Math.max(blockTop, childY), Math.min(blockBottom, childY + s));

                    this.list.renderEntry(context, entries.get(childIndex), childIndex, this.list.area.x, childY, childHover, this.list.current.contains(childIndex));
                }
            }
            finally
            {
                this.activeClipBottom = Integer.MAX_VALUE;
                context.batcher.unclip(context);
            }
        }

        return visibleH;
    }

    private void renderFolderRow(UIContext context, ReplayListEntry element, int x, int y, boolean hover)
    {
        Film film = this.list.panel.getData();
        String normalized = Replay.normalizeCategory(element.folderName);
        boolean collapsed = this.list.collapsedCategories.contains(normalized);
        int accent = this.categories.getColor(film, normalized);
        int scrollbarW = this.list.scroll.hasScrollbar() ? this.list.scroll.getScrollbarWidth() : 0;
        int w = this.list.area.w - scrollbarW;
        int h = this.list.scroll.scrollItemSize;
        int dragging = this.list.getDraggingIndex();
        boolean dropTarget = hover && this.list.isDraggingEntry() && this.list.exists(dragging) && this.list.getEntries().get(dragging).isReplay();
        boolean highlight = hover || dropTarget;

        context.batcher.box(x, y, x + w, y + h, highlight ? 0x36000000 : 0x24000000);
        context.batcher.gradientHBox(x, y, x + w, y + h,
            Colors.setA(accent, highlight ? 0.34F : 0.16F),
            Colors.setA(accent, highlight ? 0.10F : 0.03F));
        context.batcher.box(x, y + h - 1, x + w, y + h, 0x18FFFFFF);
        context.batcher.box(x, y, x + 2, y + h, accent | Colors.A100);

        if (dropTarget)
        {
            context.batcher.outline(x, y, x + w, y + h, accent | Colors.A100);
        }

        Icon chevron = this.categoryAnimator.getRawProgress(normalized, collapsed) > 0.5F
            ? Icons.VERTICAL_ARROW
            : Icons.HORIZONTAL_ARROW;
        int chevronX = x + w - chevron.w;
        int chevronY = y + (h - chevron.h) / 2;

        context.batcher.icon(chevron, highlight ? Colors.WHITE : 0xFFD0D0D0, chevronX, chevronY);

        FontRenderer font = context.batcher.getFont();
        String countText = String.valueOf(element.count);
        int countW = font.getWidth(countText);
        int countX = chevronX - countW - 2;
        int textY = y + (h - font.getHeight()) / 2;

        context.batcher.textShadow(countText, countX, textY, Colors.setA(Colors.WHITE, highlight ? 0.85F : 0.50F));

        int labelX = x + 7;
        String label = font.limitToWidth(element.folderName, Math.max(8, countX - labelX - 6));

        context.batcher.textShadow(label, labelX, textY, highlight ? Colors.WHITE : 0xFFE6E6E6);
    }

    /** A group header: tinted with the accent color, a folder icon, the name, the count and the chevron. */
    private void renderGroupRow(UIContext context, ReplayListEntry element, int x, int y, boolean hover)
    {
        boolean collapsed = this.list.collapsedGroups.contains(element.groupPath);
        int accent = BBSSettings.primaryColor(Colors.A100);
        int scrollbarW = this.list.scroll.hasScrollbar() ? this.list.scroll.getScrollbarWidth() : 0;
        int left = x + element.indent;
        int w = this.list.area.w - scrollbarW - element.indent;
        int h = this.list.scroll.scrollItemSize;
        int dragging = this.list.getDraggingIndex();
        boolean dropTarget = hover && this.list.isDraggingEntry() && this.list.exists(dragging) && this.list.getEntries().get(dragging).isReplay();
        boolean open = this.list.panel.replayEditor.getReplay() == element.replay;
        boolean highlight = hover || dropTarget || open;

        context.batcher.box(left, y, left + w, y + h, highlight ? 0x36000000 : 0x24000000);
        context.batcher.gradientHBox(left, y, left + w, y + h,
            Colors.setA(accent, highlight ? 0.26F : 0.12F),
            Colors.setA(accent, highlight ? 0.08F : 0.02F));
        context.batcher.box(left, y + h - 1, left + w, y + h, 0x18FFFFFF);

        if (dropTarget || open)
        {
            context.batcher.outline(left, y, left + w, y + h, accent | Colors.A100);
        }

        Icon chevron = collapsed ? Icons.HORIZONTAL_ARROW : Icons.VERTICAL_ARROW;
        int chevronX = left + w - chevron.w;

        context.batcher.icon(chevron, highlight ? Colors.WHITE : 0xFFD0D0D0, chevronX, y + (h - chevron.h) / 2);

        FontRenderer font = context.batcher.getFont();
        String countText = String.valueOf(element.count);
        int countX = chevronX - font.getWidth(countText) - 2;
        int textY = y + (h - font.getHeight()) / 2;

        context.batcher.textShadow(countText, countX, textY, Colors.setA(Colors.WHITE, highlight ? 0.85F : 0.50F));
        context.batcher.icon(Icons.FOLDER, accent | Colors.A100, left + 3, y + (h - Icons.FOLDER.h) / 2);

        int labelX = left + 3 + Icons.FOLDER.w + 4;

        context.batcher.textShadow(font.limitToWidth(UIReplayList.groupName(element.replay), Math.max(8, countX - labelX - 6)), labelX, textY, highlight ? Colors.WHITE : 0xFFE6E6E6);
    }

    private boolean isRowHovered(UIContext context, int top, int bottom)
    {
        return context.mouseX >= this.list.area.x && context.mouseX < this.list.area.ex()
            && context.mouseY >= top && context.mouseY < bottom;
    }

    private int countFolderChildren(List<ReplayListEntry> entries, int folderIndex)
    {
        int count = 0;

        for (int j = folderIndex + 1; j < entries.size(); j++)
        {
            ReplayListEntry candidate = entries.get(j);

            if (candidate.isFolder() || candidate.indent <= 0)
            {
                break;
            }

            count++;
        }

        return count;
    }
}
