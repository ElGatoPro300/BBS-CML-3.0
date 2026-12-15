package mchorse.bbs_mod.ui.film.replays;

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
 * Animated group accordion layout, hit-testing, tree guides, and row rendering for {@link UIReplayList}.
 */
final class ReplayListRenderer
{
    private final UIReplayList list;
    private final ReplayCategoryAnimator groupAnimator;
    private int activeClipBottom = Integer.MAX_VALUE;

    ReplayListRenderer(UIReplayList list, ReplayCategoryAnimator groupAnimator)
    {
        this.list = list;
        this.groupAnimator = groupAnimator;
    }

    int computeAnimatedScrollSize()
    {
        List<ReplayListEntry> entries = this.list.getEntries();
        int s = this.list.scroll.scrollItemSize;
        int total = 0;

        for (int i = 0; i < entries.size(); i++)
        {
            ReplayListEntry entry = entries.get(i);

            if (entry.isGroup())
            {
                total += s;

                int childrenCount = this.countGroupChildren(entries, i);

                if (childrenCount > 0)
                {
                    float progress = this.groupAnimator.getValue(entry.groupPath, this.list.collapsedGroups.contains(entry.groupPath));

                    if (progress < 1F)
                    {
                        total += Math.round(childrenCount * s * progress);
                        i += childrenCount;
                    }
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
        if (this.list.isFilteringEntries() || !this.groupAnimator.isAnimating())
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

            if (entry.isGroup())
            {
                if (mouseY >= y && mouseY < y + s)
                {
                    return i;
                }

                y += s;

                int childrenCount = this.countGroupChildren(entries, i);

                if (childrenCount > 0)
                {
                    float progress = this.groupAnimator.getValue(entry.groupPath, this.list.collapsedGroups.contains(entry.groupPath));

                    if (progress < 1F)
                    {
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

            if (entry.isGroup())
            {
                if (y + s >= this.list.area.y && y < this.list.area.ey())
                {
                    boolean hover = this.isRowHovered(context, y, y + s);

                    this.list.renderEntry(context, entry, i, this.list.area.x, y, hover, this.list.current.contains(i));
                }

                y += s;

                int childrenCount = this.countGroupChildren(entries, i);

                if (childrenCount > 0)
                {
                    float progress = this.groupAnimator.getValue(entry.groupPath, this.list.collapsedGroups.contains(entry.groupPath));

                    if (progress < 1F)
                    {
                        y += this.renderAnimatedGroupChildren(context, entries, i, y, childrenCount, progress, s, isDragging, dragging);
                        i += childrenCount;
                    }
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
        this.renderTreeGuides(context, element, x, y);

        if (element.isGroup())
        {
            this.renderGroupRow(context, element, x, y, hover);

            return;
        }

        x += element.indent;

        Replay replay = element.replay;
        boolean effectiveEnabled = replay.enabled.get() && !element.parentDisabled;

        if (effectiveEnabled)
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

    private void renderTreeGuides(UIContext context, ReplayListEntry element, int x, int y)
    {
        int h = this.list.scroll.scrollItemSize;

        for (int level = 0; level < element.guideColors.length; level++)
        {
            int guideX = x + level * 12 + 5;
            int guideColor = Colors.setA(element.guideColors[level], element.parentDisabled ? 0.16F : 0.35F);

            context.batcher.box(guideX, y, guideX + 1, y + h, guideColor);
        }
    }

    private int renderAnimatedGroupChildren(
        UIContext context,
        List<ReplayListEntry> entries,
        int groupIndex,
        int topY,
        int childrenCount,
        float progress,
        int s,
        boolean isDragging,
        int dragging
    )
    {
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
                    int childIndex = groupIndex + k;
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

    /** Unified group header: custom/auto color accent bar, gradient, folder icon, keyframe badge, count, eye toggle, and chevron. */
    private void renderGroupRow(UIContext context, ReplayListEntry element, int x, int y, boolean hover)
    {
        Replay group = element.replay;
        boolean collapsed = this.list.collapsedGroups.contains(element.groupPath);
        boolean groupEnabled = group.enabled.get();
        boolean effectiveEnabled = groupEnabled && !element.parentDisabled;
        int accent = ReplayGroupController.getColor(group);
        int scrollbarW = this.list.scroll.hasScrollbar() ? this.list.scroll.getScrollbarWidth() : 0;
        int left = x + element.indent;
        int w = this.list.area.w - scrollbarW - element.indent;
        int h = this.list.scroll.scrollItemSize;
        int rightEdge = left + w;
        int dragging = this.list.getDraggingIndex();
        boolean dropTarget = hover && this.list.isDraggingEntry() && this.list.exists(dragging) && this.list.getEntries().get(dragging).isReplay();
        boolean open = this.list.panel.replayEditor.getReplay() == group;
        boolean highlight = hover || dropTarget || open;
        float bgAlphaStart = effectiveEnabled ? (highlight ? 0.34F : 0.16F) : (highlight ? 0.16F : 0.07F);
        float bgAlphaEnd = effectiveEnabled ? (highlight ? 0.10F : 0.03F) : 0.02F;

        context.batcher.box(left, y, rightEdge, y + h, highlight ? 0x36000000 : 0x24000000);
        context.batcher.gradientHBox(left, y, rightEdge, y + h, Colors.setA(accent, bgAlphaStart), Colors.setA(accent, bgAlphaEnd));
        context.batcher.box(left, y + h - 1, rightEdge, y + h, 0x18FFFFFF);
        context.batcher.box(left, y, left + 2, y + h, effectiveEnabled ? (accent | Colors.A100) : Colors.setA(accent, 0.35F));

        if (dropTarget || open)
        {
            context.batcher.outline(left, y, rightEdge, y + h, accent | Colors.A100);
        }

        /* Chevron (collapse/expand) */
        Icon chevron = this.groupAnimator.getRawProgress(element.groupPath, collapsed) > 0.5F
            ? Icons.VERTICAL_ARROW
            : Icons.HORIZONTAL_ARROW;
        int chevronZoneLeft = rightEdge - UIReplayList.GROUP_CHEVRON_ZONE;
        int chevronX = chevronZoneLeft + (UIReplayList.GROUP_CHEVRON_ZONE - chevron.w) / 2;
        boolean chevronHover = hover && context.mouseX >= chevronZoneLeft && context.mouseX < rightEdge;

        context.batcher.icon(chevron, chevronHover || highlight ? Colors.WHITE : 0xFFD0D0D0, chevronX, y + (h - chevron.h) / 2);

        /* Eye visibility toggle */
        int eyeZoneLeft = chevronZoneLeft - UIReplayList.GROUP_EYE_ZONE;
        Icon eyeIcon = groupEnabled ? Icons.VISIBLE : Icons.INVISIBLE;
        int eyeX = eyeZoneLeft + (UIReplayList.GROUP_EYE_ZONE - eyeIcon.w) / 2;
        boolean eyeHover = hover && context.mouseX >= eyeZoneLeft && context.mouseX < chevronZoneLeft;
        int eyeColor = eyeHover
            ? Colors.WHITE
            : (groupEnabled ? Colors.setA(Colors.WHITE, highlight ? 0.85F : 0.55F) : Colors.setA(Colors.LIGHTEST_GRAY, 0.38F));

        context.batcher.icon(eyeIcon, eyeColor, eyeX, y + (h - eyeIcon.h) / 2);

        /* Member count */
        FontRenderer font = context.batcher.getFont();
        String countText = String.valueOf(element.count);
        int countW = font.getWidth(countText);
        int countX = eyeZoneLeft - countW - 3;
        int textY = y + (h - font.getHeight()) / 2;

        context.batcher.textShadow(countText, countX, textY, Colors.setA(Colors.WHITE, effectiveEnabled ? (highlight ? 0.85F : 0.50F) : 0.32F));

        /* Folder icon + optional keyframe badge + group name */
        int folderColor = effectiveEnabled ? (accent | Colors.A100) : Colors.setA(accent, 0.45F);
        int folderX = left + 5;

        context.batcher.icon(Icons.FOLDER, folderColor, folderX, y + (h - Icons.FOLDER.h) / 2);

        int labelX = folderX + Icons.FOLDER.w + 3;

        if (group.hasGroupKeyframes())
        {
            int dotY = y + h / 2 - 2;

            context.batcher.box(labelX, dotY, labelX + 4, dotY + 4, accent | Colors.A100);
            labelX += 7;
        }

        int labelColor = effectiveEnabled ? (highlight ? Colors.WHITE : 0xFFE6E6E6) : Colors.GRAY;
        String label = font.limitToWidth(UIReplayList.groupName(group), Math.max(8, countX - labelX - 4));

        context.batcher.textShadow(label, labelX, textY, labelColor);
    }

    private boolean isRowHovered(UIContext context, int top, int bottom)
    {
        return context.mouseX >= this.list.area.x && context.mouseX < this.list.area.ex()
            && context.mouseY >= top && context.mouseY < bottom;
    }

    private int countGroupChildren(List<ReplayListEntry> entries, int groupIndex)
    {
        int baseIndent = entries.get(groupIndex).indent;
        int count = 0;

        for (int j = groupIndex + 1; j < entries.size(); j++)
        {
            if (entries.get(j).indent <= baseIndent)
            {
                break;
            }

            count += 1;
        }

        return count;
    }
}
