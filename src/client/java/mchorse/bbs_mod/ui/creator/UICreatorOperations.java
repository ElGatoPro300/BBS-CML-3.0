package mchorse.bbs_mod.ui.creator;

import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * UICreatorOperations — Pure scene graph operations and alignment utilities.
 *
 * <p>Handles horizontal/vertical alignment, spacing distribution, container grouping,
 * and z-order modifications.</p>
 */
public class UICreatorOperations
{
    public static void alignLeft(UIElement target, UIElement parent)
    {
        if (target == null || parent == null) return;
        target.x(0);
        parent.resize();
    }

    public static void alignCenterH(UIElement target, UIElement parent)
    {
        if (target == null || parent == null) return;
        int x = Math.max(0, (parent.area.w - target.area.w) / 2);
        target.x(x);
        parent.resize();
    }

    public static void alignRight(UIElement target, UIElement parent)
    {
        if (target == null || parent == null) return;
        int x = Math.max(0, parent.area.w - target.area.w);
        target.x(x);
        parent.resize();
    }

    public static void alignTop(UIElement target, UIElement parent)
    {
        if (target == null || parent == null) return;
        target.y(0);
        parent.resize();
    }

    public static void alignCenterV(UIElement target, UIElement parent)
    {
        if (target == null || parent == null) return;
        int y = Math.max(0, (parent.area.h - target.area.h) / 2);
        target.y(y);
        parent.resize();
    }

    public static void alignBottom(UIElement target, UIElement parent)
    {
        if (target == null || parent == null) return;
        int y = Math.max(0, parent.area.h - target.area.h);
        target.y(y);
        parent.resize();
    }

    public static void alignCenterBoth(UIElement target, UIElement parent)
    {
        if (target == null || parent == null) return;
        int x = Math.max(0, (parent.area.w - target.area.w) / 2);
        int y = Math.max(0, (parent.area.h - target.area.h) / 2);
        target.xy(x, y);
        parent.resize();
    }

    public static void alignFill(UIElement target, UIElement parent)
    {
        if (target == null || parent == null) return;
        target.xy(0, 0).wh(parent.area.w, parent.area.h);
        parent.resize();
    }

    public static void distributeH(List<UIElement> elements)
    {
        if (elements == null || elements.size() < 3)
        {
            return;
        }

        List<UIElement> sorted = new ArrayList<>(elements);
        sorted.sort(Comparator.comparingInt((e) -> e.area.x));

        UIElement parent = sorted.get(0).hasParent() ? sorted.get(0).getParent() : null;
        int parentX = parent != null ? parent.area.x : 0;

        int minX = sorted.get(0).area.x;
        int maxRight = sorted.get(sorted.size() - 1).area.ex();
        int totalWidth = 0;

        for (UIElement e : sorted)
        {
            totalWidth += e.area.w;
        }

        int availableGap = maxRight - minX - totalWidth;
        int gap = availableGap / (sorted.size() - 1);
        int curX = minX - parentX;

        for (UIElement e : sorted)
        {
            e.x(curX);
            curX += e.area.w + gap;
        }

        if (parent != null)
        {
            parent.resize();
        }
    }

    public static void distributeV(List<UIElement> elements)
    {
        if (elements == null || elements.size() < 3)
        {
            return;
        }

        List<UIElement> sorted = new ArrayList<>(elements);
        sorted.sort(Comparator.comparingInt((e) -> e.area.y));

        UIElement parent = sorted.get(0).hasParent() ? sorted.get(0).getParent() : null;
        int parentY = parent != null ? parent.area.y : 0;

        int minY = sorted.get(0).area.y;
        int maxBottom = sorted.get(sorted.size() - 1).area.ey();
        int totalHeight = 0;

        for (UIElement e : sorted)
        {
            totalHeight += e.area.h;
        }

        int availableGap = maxBottom - minY - totalHeight;
        int gap = availableGap / (sorted.size() - 1);
        int curY = minY - parentY;

        for (UIElement e : sorted)
        {
            e.y(curY);
            curY += e.area.h + gap;
        }

        if (parent != null)
        {
            parent.resize();
        }
    }

    public static UICreatorContainer groupIntoContainer(Set<UIElement> elements, UIElement parent)
    {
        if (elements == null || elements.isEmpty() || parent == null)
        {
            return null;
        }

        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;

        for (UIElement elem : elements)
        {
            minX = Math.min(minX, elem.area.x);
            minY = Math.min(minY, elem.area.y);
            maxX = Math.max(maxX, elem.area.ex());
            maxY = Math.max(maxY, elem.area.ey());
        }

        UICreatorContainer container = new UICreatorContainer();
        int relX = minX - parent.area.x;
        int relY = minY - parent.area.y;
        int w = Math.max(40, maxX - minX);
        int h = Math.max(20, maxY - minY);

        container.relative(parent).xy(relX, relY).wh(w, h);
        parent.add(container);

        for (UIElement elem : elements)
        {
            int elemRelX = elem.area.x - minX;
            int elemRelY = elem.area.y - minY;

            elem.removeFromParent();
            elem.relative(container).xy(elemRelX, elemRelY);
            container.add(elem);
        }

        parent.resize();

        return container;
    }

    public static void ungroupContainer(UICreatorContainer container, UIElement parent)
    {
        if (container == null || parent == null)
        {
            return;
        }

        int originX = container.area.x - parent.area.x;
        int originY = container.area.y - parent.area.y;

        List<IUIElement> children = new ArrayList<>(container.getChildren());

        for (IUIElement child : children)
        {
            if (child instanceof UIElement uie)
            {
                int childRelX = originX + (uie.area.x - container.area.x);
                int childRelY = originY + (uie.area.y - container.area.y);

                uie.removeFromParent();
                uie.relative(parent).xy(childRelX, childRelY);
                parent.add(uie);
            }
        }

        container.removeFromParent();
        parent.resize();
    }
}
