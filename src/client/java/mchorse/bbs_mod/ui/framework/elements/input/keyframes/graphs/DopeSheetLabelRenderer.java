package mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierTrackPickVisuals;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.IKeyframeTrackHeaderChrome;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.tooltips.ITooltip;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.TreeGuides;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;

/**
 * Renders the left-hand track/group label column, tree guides, header chrome icons,
 * pose-eye icons, group buttons, and Alt-expanded full labels for {@link UIKeyframeDopeSheet}.
 */
final class DopeSheetLabelRenderer
{
    /* Narrowest a track name is cut to when the icons leave no room (Alt + hover shows it in full) */
    private static final int MIN_LABEL_WIDTH = 12;

    /** The gradient of a row at rest, in every timeline: the one of the hover (0.35 to 0.08), softer. */
    private static final float REST_TINT_START = 0.16F;
    private static final float REST_TINT_END = 0.03F;
    /** The rows that hang from another one (see {@link UIKeyframeElement#child}) take a softer tint and bar */
    private static final float CHILD_TINT_START = 0.08F;
    private static final float CHILD_TINT_END = 0.015F;
    private static final float CHILD_HOVER_START = 0.22F;
    private static final float CHILD_HOVER_END = 0.05F;
    private static final float CHILD_BAR = 0.5F;

    private final UIKeyframeDopeSheet owner;
    private final DopeSheetHierarchy hierarchy;

    private boolean tooltipHovered;

    /** The cut label under the cursor while Alt is held: drawn in full over the tracks after the labels. */
    private String expandedLabel;
    private UIKeyframeElement expandedElement;
    private int expandedOffset;
    private int expandedX;
    private int expandedY;
    private int expandedTextX;
    private int expandedTrailing;

    DopeSheetLabelRenderer(UIKeyframeDopeSheet owner, DopeSheetHierarchy hierarchy)
    {
        this.owner = owner;
        this.hierarchy = hierarchy;
    }

    void beginFrame()
    {
        this.tooltipHovered = false;
    }

    void finishFrame()
    {
        UIKeyframes keyframes = this.owner.getKeyframes();

        if (!this.tooltipHovered && keyframes.tooltip instanceof RowTooltip)
        {
            keyframes.tooltip = null;
        }
    }

    void renderAllLabels(UIContext context, List<UIKeyframeElement> elements)
    {
        this.expandedLabel = null;

        if (!elements.isEmpty())
        {
            this.renderLabels(context, elements, 0, this.owner.getDopeSheetY(), false);
            this.renderExpandedLabel(context);
        }
    }

    private void renderLabels(UIContext context, List<UIKeyframeElement> elements, int offset, int y, boolean guided)
    {
        UIKeyframes keyframes = this.owner.getKeyframes();
        Area area = keyframes.area;
        int w = keyframes.getLabelWidth();
        int th = (int) this.owner.getTrackHeight();

        /* Render background */
        context.batcher.box(area.x + w - 1, area.y, area.x + w, area.ey(), Colors.A12);

        context.batcher.clip(area.x, area.y, w, area.h, context);

        for (int i = 0; i < elements.size(); i++)
        {
            UIKeyframeElement element = elements.get(i);

            if (guided)
            {
                this.renderGuide(context, area, offset, y, this.hierarchy.getElementHeight(element), i == elements.size() - 1);
            }

            if (element instanceof UIKeyframeSheet sheet)
            {
                if (this.hierarchy.isVisible(sheet))
                {
                    this.renderSheetLabel(context, area, sheet, offset, y, w);
                }
            }
            else if (element instanceof UIKeyframeGroup group)
            {
                this.renderGroupLabel(context, area, group, offset, y, w);
            }

            if (element instanceof UIKeyframeGroup group)
            {
                this.renderLabels(context, group.getVisibleChildren(), offset + 10, y + th, group.hierarchyGuides);
            }

            y += this.hierarchy.getElementHeight(element);
        }

        context.batcher.unclip(context);
    }

    private void renderGuide(UIContext context, Area area, int offset, int y, int height, boolean last)
    {
        int th = (int) this.owner.getTrackHeight();
        int x = area.x + offset - 10;

        if (y + height < area.y || y > area.ey())
        {
            return;
        }

        TreeGuides.render(context.batcher, x, y, th, 1, 0, true, area.x + 5 + offset);

        if (!last)
        {
            int gx = TreeGuides.guideX(x, 0);

            context.batcher.box(gx, y + th / 2, gx + 1, y + height, TreeGuides.DEFAULT_COLOR);
        }
    }

    private void renderGroupLabel(UIContext context, Area area, UIKeyframeGroup group, int offset, int y, int w)
    {
        double trackHeight = this.owner.getTrackHeight();

        if (y + trackHeight < area.y || y > area.ey())
        {
            return;
        }

        /* Hover: whole row (label + track area) */
        boolean hover = area.isInside(context) && context.mouseY >= y && context.mouseY < y + trackHeight;
        int my = y + (int) trackHeight / 2;
        int lx = area.x;
        int th = (int) trackHeight;
        int rowIdx = Math.abs((y - this.owner.getDopeSheetY()) / Math.max(1, th));
        int laneBg = (rowIdx % 2 == 0) ? 0x05ffffff : 0x00000000;
        IKeyframeTrackHeaderChrome chrome = this.owner.getKeyframes().getTrackHeaderChrome();
        int chromePad = this.chromePad(chrome, group, hover);

        if (laneBg != 0 && !hover)
        {
            context.batcher.box(lx, y, lx + w, y + th, laneBg);
        }

        if (hover)
        {
            context.batcher.gradientHBox(lx, y, lx + w, y + th, Colors.setA(group.color, group.child ? CHILD_HOVER_START : 0.35F), Colors.setA(group.color, group.child ? CHILD_HOVER_END : 0.08F));
        }
        else
        {
            context.batcher.gradientHBox(lx, y, lx + w, y + th, Colors.setA(group.color, group.child ? CHILD_TINT_START : REST_TINT_START), Colors.setA(group.color, group.child ? CHILD_TINT_END : REST_TINT_END));
        }

        if (chrome != null && chrome.applies(group))
        {
            chrome.renderExtras(context, group, lx, y, w, th, hover);
        }

        /* Subtle row divider at bottom */
        context.batcher.box(lx, y + th - 1, lx + w, y + th, 0x0cffffff);

        context.batcher.box(lx, y, lx + 2, y + th, group.child ? Colors.setA(group.color, CHILD_BAR) : group.color | Colors.A100);

        if (chromePad > 0)
        {
            this.renderChromeIcons(context, chrome, group, lx, my, hover);
        }

        FontRenderer font = context.batcher.getFont();
        String label = group.title.get();
        int textColor = hover ? Colors.WHITE : Colors.setA(Colors.WHITE, 0.75F);

        /* Fold arrow: always when children exist; otherwise only without chrome. */
        boolean showFold = group.showsFold()
            && (!group.children.isEmpty() || chrome == null || !chrome.applies(group));
        int trailing = chrome != null && chrome.applies(group) ? chrome.trailingWidth(group, hover) : (showFold ? 18 : 0);

        if (th < 12)
        {
            trailing = showFold ? 18 : 0;
        }

        int actionWidth = group.actionIcon != null && th >= 12 ? 18 : 0;
        int maxTextWidth = w - 5 - offset - chromePad - Math.max(trailing, 4) - actionWidth - 2;

        label = font.limitToWidth(label, Math.max(maxTextWidth, MIN_LABEL_WIDTH));

        this.markExpandedLabel(context, group, group.title.get(), label, lx, y, lx + 5 + offset + chromePad, w, offset);
        context.batcher.textShadow(label, lx + 5 + offset + chromePad, my - font.getHeight() / 2, textColor);

        if (showFold)
        {
            int ty = my - 8;

            context.batcher.icon(group.collapsed ? Icons.HORIZONTAL_ARROW : Icons.VERTICAL_ARROW, lx + w - 16, ty);
        }

        int iconX = lx + w - (showFold ? 34 : 16);

        if (actionWidth > 0)
        {
            this.renderGroupAction(context, group, lx + w - group.getActionOffset(), my, hover);
            iconX -= actionWidth;
        }

        if (group.icon != null && th >= 12)
        {
            context.batcher.icon(group.icon, iconX, my - 8);
            iconX -= 18;
        }

        if (group.badge != null && th >= 12)
        {
            context.batcher.icon(group.badge, iconX, my - 8);
        }
    }

    private void renderGroupAction(UIContext context, UIKeyframeGroup group, int x, int my, boolean rowHover)
    {
        boolean hover = rowHover && context.mouseX >= x && context.mouseX < x + 16;

        context.batcher.icon(group.actionIcon, hover ? Colors.WHITE : Colors.mulRGB(Colors.WHITE, 0.55F), x, my - 8);

        if (hover && group.actionTooltip != null)
        {
            this.tooltipHovered = true;
            this.owner.getKeyframes().tooltip = new RowTooltip(group.actionTooltip);
        }
    }

    private void renderSheetLabel(UIContext context, Area area, UIKeyframeSheet sheet, int offset, int y, int w)
    {
        double trackHeight = this.owner.getTrackHeight();

        if (y + trackHeight < area.y || y > area.ey())
        {
            return;
        }

        UIKeyframes keyframes = this.owner.getKeyframes();
        boolean hover = area.isInside(context) && context.mouseY >= y && context.mouseY < y + trackHeight;
        boolean pickPulse = keyframes.shouldHighlightTrackPick(sheet);
        int my = y + (int) trackHeight / 2;
        int lx = area.x;
        int th = (int) trackHeight;
        int rowIdx = Math.abs((y - this.owner.getDopeSheetY()) / Math.max(1, th));
        int laneBg = (rowIdx % 2 == 0) ? 0x05ffffff : 0x00000000;
        IKeyframeTrackHeaderChrome chrome = keyframes.getTrackHeaderChrome();
        int chromePad = this.chromePad(chrome, sheet, hover);

        if (laneBg != 0 && !hover && !pickPulse)
        {
            context.batcher.box(lx, y, lx + w, y + th, laneBg);
        }

        if (pickPulse)
        {
            float alpha = ModifierTrackPickVisuals.trackAlpha(hover);

            context.batcher.box(lx, y, lx + w, y + th, Colors.setA(sheet.color, alpha));
        }
        else if (hover)
        {
            context.batcher.gradientHBox(lx, y, lx + w, y + th, Colors.setA(sheet.color, sheet.child ? CHILD_HOVER_START : 0.35F), Colors.setA(sheet.color, sheet.child ? CHILD_HOVER_END : 0.08F));
        }
        else
        {
            context.batcher.gradientHBox(lx, y, lx + w, y + th, Colors.setA(sheet.color, sheet.child ? CHILD_TINT_START : REST_TINT_START), Colors.setA(sheet.color, sheet.child ? CHILD_TINT_END : REST_TINT_END));
        }

        if (chrome != null && chrome.applies(sheet))
        {
            chrome.renderExtras(context, sheet, lx, y, w, th, hover);
        }

        /* Subtle row divider at bottom */
        context.batcher.box(lx, y + th - 1, lx + w, y + th, 0x0cffffff);
        context.batcher.box(lx, y, lx + 2, y + th, sheet.child ? Colors.setA(sheet.color, CHILD_BAR) : sheet.color | Colors.A100);

        if (chromePad > 0)
        {
            this.renderChromeIcons(context, chrome, sheet, lx, my, hover);
        }

        TreeGuides.Meta meta = this.hierarchy.poseTabMetas.get(sheet);
        int textOffset = offset + this.hierarchy.getSheetIndent(sheet) + chromePad;

        if (meta != null && meta.depth() > 0)
        {
            int textX = lx + 4 + textOffset;

            TreeGuides.render(context.batcher, lx + chromePad, y, th, meta, textX);
        }

        FontRenderer font = context.batcher.getFont();
        int textColor = hover ? Colors.WHITE : Colors.setA(Colors.WHITE, 0.75F);
        String label = sheet.title.get();
        boolean iconsShown = trackHeight >= 12D;
        int maxTextWidth = w - 4 - textOffset - (iconsShown && (sheet.getIcon() != null || this.hierarchy.isPoseTabParent(sheet)) ? 18 : 4) - (iconsShown && this.owner.hasPoseEye(sheet) ? 18 : 0);

        label = font.limitToWidth(label, Math.max(maxTextWidth, MIN_LABEL_WIDTH));

        this.markExpandedLabel(context, sheet, sheet.title.get(), label, lx, y, lx + 4 + textOffset, w, offset);
        context.batcher.textShadow(label, lx + 4 + textOffset, my - font.getHeight() / 2, textColor);

        if (this.hierarchy.isPoseTabParent(sheet) && trackHeight >= 12D)
        {
            boolean expanded = this.hierarchy.poseTabParents.contains(sheet)
                ? this.hierarchy.expandedPoseTabs.contains(sheet)
                : this.owner.poseTree.isExpanded(sheet);

            context.batcher.icon(expanded ? Icons.VERTICAL_ARROW : Icons.HORIZONTAL_ARROW, lx + w - 16, my - 8);
        }

        if (this.owner.hasPoseEye(sheet) && trackHeight >= 12D)
        {
            boolean eyeHover = hover && context.mouseX >= lx + w - 34 && context.mouseX < lx + w - 18;
            boolean eyeOn = this.owner.isPoseEyeOn(sheet);

            context.batcher.icon(eyeOn ? Icons.VISIBLE : Icons.INVISIBLE, eyeHover ? Colors.WHITE : Colors.mulRGB(Colors.WHITE, 0.55F), lx + w - 34, my - 8);

            if (eyeHover)
            {
                this.tooltipHovered = true;
                keyframes.tooltip = new RowTooltip(eyeOn ? UIKeys.KEYFRAMES_POSE_EYE_HIDE : UIKeys.KEYFRAMES_POSE_EYE_SHOW);
            }
        }

        Icon icon = sheet.getIcon();

        if (icon != null && trackHeight >= 12D && !this.hierarchy.isPoseTabParent(sheet))
        {
            context.batcher.icon(icon, lx + w - 16, my - icon.h / 2);
        }
    }

    private int chromePad(IKeyframeTrackHeaderChrome chrome, UIKeyframeElement element, boolean hover)
    {
        if (chrome == null || !hover || !chrome.applies(element))
        {
            return 0;
        }

        int pad = 0;

        if (chrome.hasDragHandle(element))
        {
            pad += 18;
        }

        if (chrome.hasExpandToggle(element))
        {
            pad += 18;
        }

        return pad + chrome.extraButtons(element) * 18;
    }

    private void markExpandedLabel(UIContext context, UIKeyframeElement element, String full, String shown, int lx, int y, int textX, int w, int offset)
    {
        boolean row = context.mouseY >= y && context.mouseY < y + this.owner.getTrackHeight();

        if (!Window.isAltPressed() || !row || context.mouseX < lx || context.mouseX >= lx + w || full.equals(shown))
        {
            return;
        }

        IKeyframeTrackHeaderChrome chrome = this.owner.getKeyframes().getTrackHeaderChrome();

        this.expandedLabel = full;
        this.expandedElement = element;
        this.expandedOffset = offset;
        this.expandedX = lx;
        this.expandedY = y;
        this.expandedTextX = textX;
        this.expandedTrailing = Math.max(18, chrome != null && chrome.applies(element) ? chrome.trailingWidth(element, true) : 0);
    }

    private void renderExpandedLabel(UIContext context)
    {
        if (this.expandedLabel == null)
        {
            return;
        }

        FontRenderer font = context.batcher.getFont();
        Area area = this.owner.getKeyframes().area;
        String label = this.expandedLabel;
        UIKeyframeElement element = this.expandedElement;
        int offset = this.expandedOffset;
        int y = this.expandedY;
        int th = (int) this.owner.getTrackHeight();
        int width = Math.min(area.w, this.expandedTextX - this.expandedX + font.getWidth(label) + this.expandedTrailing + 8);

        this.expandedLabel = null;
        this.expandedElement = null;

        context.batcher.box(this.expandedX, y, this.expandedX + width, y + th, Colors.A100 | 0x1c1c1c);
        context.batcher.clip(area.x, y, area.x + width, y + th, context);

        if (element instanceof UIKeyframeSheet sheet)
        {
            this.renderSheetLabel(context, area, sheet, offset, y, width);
        }
        else if (element instanceof UIKeyframeGroup group)
        {
            this.renderGroupLabel(context, area, group, offset, y, width);
        }

        context.batcher.unclip(context);

        this.expandedLabel = null;
    }

    private void renderChromeIcons(UIContext context, IKeyframeTrackHeaderChrome chrome, UIKeyframeElement element, int lx, int my, boolean rowHover)
    {
        boolean hasDrag = chrome.hasDragHandle(element);
        boolean hasExpand = chrome.hasExpandToggle(element);
        int dragX = lx;
        int expandX = hasDrag ? lx + 18 : lx;
        boolean dragHover = hasDrag && rowHover && context.mouseX >= dragX && context.mouseX < dragX + 18;
        boolean expandHover = hasExpand && rowHover && context.mouseX >= expandX && context.mouseX < expandX + 18;
        int muted = Colors.setA(Colors.WHITE, 0.5F);
        int dragTint = dragHover ? Colors.WHITE : muted;
        int expandTint = expandHover ? Colors.WHITE : muted;

        if (hasDrag)
        {
            context.batcher.icon(chrome.dragIcon(), dragTint, dragX, my - 8);
        }

        if (hasExpand)
        {
            context.batcher.icon(chrome.expandIcon(chrome.isExpanded(element)), expandTint, expandX, my - 8);
        }

        int extras = chrome.extraButtons(element);
        int extraX = lx + (hasDrag ? 18 : 0) + (hasExpand ? 18 : 0);

        for (int i = 0; i < extras; i++)
        {
            int x = extraX + i * 18;
            boolean hover = rowHover && context.mouseX >= x && context.mouseX < x + 18;
            int tint = hover ? Colors.WHITE : (chrome.extraButtonActive(element, i) ? BBSSettings.primaryColor(Colors.A100) : muted);

            if (chrome.extraButtonDimmed(element, i))
            {
                tint = Colors.mulA(tint, 0.5F);
            }

            Icon icon = chrome.extraButtonIcon(element, i);

            if (icon != null)
            {
                context.batcher.icon(icon, tint, x, my - 8);
            }
        }
    }

    /** The tip of a button of a row, next to the mouse. */
    private static final class RowTooltip implements ITooltip
    {
        private final IKey label;

        private RowTooltip(IKey label)
        {
            this.label = label;
        }

        @Override
        public IKey getLabel()
        {
            return this.label;
        }

        @Override
        public void renderTooltip(UIContext context)
        {
            context.batcher.textCard(this.label.get(), context.mouseX + 12, context.mouseY + 8);
        }
    }
}
