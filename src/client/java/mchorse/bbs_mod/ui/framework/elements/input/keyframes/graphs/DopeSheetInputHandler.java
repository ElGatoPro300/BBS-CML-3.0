package mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.IKeyframeTrackHeaderChrome;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroupPager;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.Scale;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.List;

/**
 * Handles mouse clicks on track headers/chrome/pose toggles, scrolling, panning,
 * and keyframe dragging for {@link UIKeyframeDopeSheet}.
 */
final class DopeSheetInputHandler
{
    private final UIKeyframeDopeSheet owner;
    private final DopeSheetHierarchy hierarchy;

    DopeSheetInputHandler(UIKeyframeDopeSheet owner, DopeSheetHierarchy hierarchy)
    {
        this.owner = owner;
        this.hierarchy = hierarchy;
    }

    boolean mouseClicked(UIContext context)
    {
        if (this.owner.getYAxis().mouseClicked(context))
        {
            return true;
        }

        UIKeyframes keyframes = this.owner.getKeyframes();

        if (context.mouseButton == 0 && keyframes.contentArea.isInside(context))
        {
            if (context.mouseX > keyframes.area.x + keyframes.getLabelWidth())
            {
                /* The pager of a group is drawn across the tracks, so it takes its clicks before they go to the graph */
                return this.clickPagers(context, this.owner.getElements(), this.owner.getDopeSheetY());
            }

            return this.clickElements(context, this.owner.getElements(), 0, this.owner.getDopeSheetY());
        }

        return false;
    }

    void mouseScrolled(UIContext context)
    {
        UIKeyframes keyframes = this.owner.getKeyframes();

        if (context.mouseWheelHorizontal != 0)
        {
            double offsetX = (25F * BBSSettings.scrollingSensitivityHorizontal.get() * context.mouseWheelHorizontal) / keyframes.getXAxis().getZoom();

            keyframes.getXAxis().setShift(keyframes.getXAxis().getShift() - offsetX);
        }
        else if (Window.isShiftPressed())
        {
            this.owner.getYAxis().mouseScroll(context);
        }
        else if (Window.isAltPressed() && context.mouseWheel != 0D)
        {
            if (this.owner.getSelected() != null)
            {
                float delta = (float) (context.mouseWheel * 1F);

                this.owner.moveSelectedBy(delta, true);
            }
            else
            {
                this.owner.setTrackHeight(this.owner.getTrackHeight() - context.mouseWheel);
            }
        }
        else if (context.mouseWheel != 0D)
        {
            keyframes.getXAxis().zoomAnchor(Scale.getAnchorX(context, keyframes.graphArea), Math.copySign(keyframes.getXAxis().getZoomFactor(), context.mouseWheel));
        }
    }

    void handleMouse(UIContext context, int lastX, int lastY)
    {
        UIKeyframes keyframes = this.owner.getKeyframes();

        this.owner.getYAxis().drag(context);

        IKeyframeTrackHeaderChrome chrome = keyframes.getTrackHeaderChrome();

        if (chrome != null && chrome.isDragging())
        {
            chrome.onDragMove(context, this.owner.getTrackHeight());

            if (!Window.isMouseButtonPressed(0))
            {
                chrome.onEndDrag();
            }
        }

        if (keyframes.isNavigating())
        {
            int mouseX = context.mouseX;
            int mouseY = context.mouseY;
            double offset = (mouseX - lastX) / keyframes.getXAxis().getZoom();

            keyframes.getXAxis().setShift(keyframes.getXAxis().getShift() - offset);
            this.owner.getYAxis().scrollBy(-(mouseY - lastY));
        }
    }

    void dragKeyframes(UIContext context, Pair<Keyframe, KeyframeType> type, int originalX, int originalY, float originalT, Object originalV)
    {
        UIKeyframes keyframes = this.owner.getKeyframes();
        float offset = (float) (keyframes.fromGraphX(originalX) - originalT);
        float tick = (float) keyframes.fromGraphX(context.mouseX) - offset;

        if (!Window.isShiftPressed())
        {
            tick = Math.round(keyframes.fromGraphX(context.mouseX) - offset);
        }

        this.owner.setTick(tick, false);
        keyframes.triggerChange();
    }

    /** Gives a click on the keyframe area to the pager of the group header row under the mouse, if there is one. */
    private boolean clickPagers(UIContext context, List<UIKeyframeElement> elements, int y)
    {
        UIKeyframes keyframes = this.owner.getKeyframes();
        double trackHeight = this.owner.getTrackHeight();

        for (UIKeyframeElement element : elements)
        {
            if (element instanceof UIKeyframeGroup group)
            {
                if (group.pager != null && trackHeight >= UIKeyframeGroupPager.MIN_HEIGHT
                    && group.pager.click(context, keyframes.graphArea.x, keyframes.graphArea.w, y, (int) trackHeight))
                {
                    return true;
                }

                if (this.clickPagers(context, group.getVisibleChildren(), y + (int) trackHeight))
                {
                    return true;
                }
            }
            else if (element instanceof UIKeyframeSheet sheet && !this.hierarchy.isVisible(sheet))
            {
                continue;
            }

            y += this.hierarchy.getElementHeight(element);
        }

        return false;
    }

    private boolean clickElements(UIContext context, List<UIKeyframeElement> elements, int offset, int y)
    {
        UIKeyframes keyframes = this.owner.getKeyframes();
        int labelWidth = keyframes.getLabelWidth();
        IKeyframeTrackHeaderChrome chrome = keyframes.getTrackHeaderChrome();
        double trackHeight = this.owner.getTrackHeight();

        for (UIKeyframeElement element : elements)
        {
            if (element instanceof UIKeyframeGroup group)
            {
                if (context.mouseY >= y && context.mouseY < y + trackHeight)
                {
                    if (group.pager != null && trackHeight >= UIKeyframeGroupPager.MIN_HEIGHT
                        && group.pager.click(context, keyframes.graphArea.x, keyframes.graphArea.w, y, (int) trackHeight))
                    {
                        return true;
                    }

                    if (group.action != null && this.isGroupActionHit(context, group, y, labelWidth))
                    {
                        group.action.run();

                        return true;
                    }

                    if (chrome != null && chrome.applies(group))
                    {
                        if (this.handleChromeClick(context, chrome, group))
                        {
                            return true;
                        }

                        /* A chrome can take the click on the label of a group (a mode that marks rows) before it folds */
                        if (!this.isGroupFoldArrowHit(context, y, labelWidth) && context.mouseX < keyframes.area.x + labelWidth && chrome.onHeaderSelect(group))
                        {
                            return true;
                        }

                        if (!group.children.isEmpty()
                            && (this.isGroupFoldArrowHit(context, y, labelWidth)
                                || context.mouseX < keyframes.area.x + labelWidth))
                        {
                            group.collapsed = !group.collapsed;
                            keyframes.notifyGroupCollapsed(group);
                            this.owner.updateScrollSize();

                            return true;
                        }

                        return true;
                    }

                    group.collapsed = !group.collapsed;
                    keyframes.notifyGroupCollapsed(group);
                    this.owner.updateScrollSize();

                    return true;
                }

                if (this.clickElements(context, group.getVisibleChildren(), offset + 10, y + (int) trackHeight))
                {
                    return true;
                }
            }
            else if (element instanceof UIKeyframeSheet sheet)
            {
                if (!this.hierarchy.isVisible(sheet))
                {
                    continue;
                }

                if (context.mouseY >= y && context.mouseY < y + trackHeight)
                {
                    if (chrome != null && chrome.applies(sheet))
                    {
                        if (this.handleChromeClick(context, chrome, sheet))
                        {
                            return true;
                        }

                        if (context.mouseX < keyframes.area.x + labelWidth && chrome.onHeaderSelect(sheet))
                        {
                            return true;
                        }
                    }

                    if (this.owner.hasPoseEye(sheet) && this.isPoseEyeHit(context, y, labelWidth))
                    {
                        this.owner.togglePoseEye(sheet);

                        return true;
                    }

                    if (this.hierarchy.isPoseTabParent(sheet) && this.isPoseTabArrowHit(context, y, labelWidth))
                    {
                        this.hierarchy.togglePoseTab(sheet);
                        this.owner.updateScrollSize();

                        return true;
                    }

                    if (keyframes.tryTrackPick(sheet))
                    {
                        return true;
                    }

                    this.owner.addKeyframe(sheet, keyframes.getTick(), null);

                    return true;
                }
            }

            y += this.hierarchy.getElementHeight(element);
        }

        return false;
    }

    private boolean handleChromeClick(UIContext context, IKeyframeTrackHeaderChrome chrome, UIKeyframeElement element)
    {
        int lx = this.owner.getKeyframes().area.x;
        int relX = context.mouseX - lx;
        boolean hasDrag = chrome.hasDragHandle(element);
        boolean hasExpand = chrome.hasExpandToggle(element);
        int extras = chrome.extraButtons(element);
        int chromeW = (hasDrag ? 18 : 0) + (hasExpand ? 18 : 0) + extras * 18;

        if (chromeW <= 0 || relX < 0 || relX >= chromeW)
        {
            return false;
        }

        if (hasDrag && relX < 18)
        {
            return chrome.onBeginDrag(element, context.mouseY, this.owner.getDopeSheetY());
        }

        if (hasExpand)
        {
            int expandStart = hasDrag ? 18 : 0;

            if (relX >= expandStart && relX < expandStart + 18)
            {
                return chrome.onToggleExpand(element);
            }
        }

        int extraStart = (hasDrag ? 18 : 0) + (hasExpand ? 18 : 0);

        if (extras > 0 && relX >= extraStart)
        {
            return chrome.onExtraButton(element, (relX - extraStart) / 18);
        }

        return false;
    }

    private boolean isGroupFoldArrowHit(UIContext context, int y, int labelWidth)
    {
        int lx = this.owner.getKeyframes().area.x;
        int arrowX = lx + labelWidth - 16;

        return context.mouseX >= arrowX
            && context.mouseX < lx + labelWidth
            && context.mouseY >= y
            && context.mouseY < y + this.owner.getTrackHeight();
    }

    private boolean isGroupActionHit(UIContext context, UIKeyframeGroup group, int y, int labelWidth)
    {
        int x = this.owner.getKeyframes().area.x + labelWidth - group.getActionOffset();
        int minY = y + (int) this.owner.getTrackHeight() / 2 - 8;

        return this.owner.getTrackHeight() >= 12D
            && context.mouseX >= x && context.mouseX < x + 16 && context.mouseY >= minY && context.mouseY < minY + 16;
    }

    private boolean isPoseEyeHit(UIContext context, int y, int labelWidth)
    {
        int x = this.owner.getKeyframes().area.x + labelWidth - 34;
        int minY = y + (int) this.owner.getTrackHeight() / 2 - 8;

        return context.mouseX >= x && context.mouseX < x + 16 && context.mouseY >= minY && context.mouseY < minY + 16;
    }

    private boolean isPoseTabArrowHit(UIContext context, int y, int labelWidth)
    {
        int x = this.owner.getKeyframes().area.x + labelWidth - 16;
        int minY = y + (int) this.owner.getTrackHeight() / 2 - 8;

        return context.mouseX >= x && context.mouseX < x + 16 && context.mouseY >= minY && context.mouseY < minY + 16;
    }
}
