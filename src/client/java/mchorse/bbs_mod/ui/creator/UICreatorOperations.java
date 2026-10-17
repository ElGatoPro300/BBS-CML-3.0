package mchorse.bbs_mod.ui.creator;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * UICreatorOperations — Pure scene graph operations, BBS clipboard, and alignment utilities.
 *
 * <p>Handles horizontal/vertical alignment, spacing distribution, container grouping,
 * z-order layering, grid snapping, and BBS clipboard integration.</p>
 */
public class UICreatorOperations
{
    public static final String CLIPBOARD_KEY = "_UICreatorElements";

    /* Clipboard Operations using BBS Window Clipboard System */

    public static void copyElements(Set<UIElement> elements)
    {
        if (elements == null || elements.isEmpty())
        {
            return;
        }

        MapType root = new MapType();
        ListType list = new ListType();

        for (UIElement elem : elements)
        {
            if (elem != null)
            {
                list.add(UICreatorExporter.elementToData(elem));
            }
        }

        root.put("elements", list);
        Window.setClipboard(root, CLIPBOARD_KEY);
    }

    public static void copyElement(UIElement element)
    {
        if (element == null)
        {
            return;
        }

        MapType root = new MapType();
        ListType list = new ListType();
        list.add(UICreatorExporter.elementToData(element));
        root.put("elements", list);
        Window.setClipboard(root, CLIPBOARD_KEY);
    }

    public static boolean hasClipboard()
    {
        return Window.getClipboardMap(CLIPBOARD_KEY) != null;
    }

    public static List<UIElement> pasteElements(UIElement targetParent, int localX, int localY)
    {
        if (targetParent == null)
        {
            return Collections.emptyList();
        }

        MapType root = Window.getClipboardMap(CLIPBOARD_KEY);

        if (root == null || !root.has("elements"))
        {
            return Collections.emptyList();
        }

        ListType list = root.getList("elements");
        List<UIElement> created = new ArrayList<>();

        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;

        for (BaseType item : list)
        {
            if (item instanceof MapType map)
            {
                minX = Math.min(minX, map.getInt("x", 0));
                minY = Math.min(minY, map.getInt("y", 0));
            }
        }

        if (minX == Integer.MAX_VALUE)
        {
            minX = 0;
            minY = 0;
        }

        int targetOriginX = targetParent.area.x;
        int targetOriginY = targetParent.area.y;

        for (BaseType item : list)
        {
            if (item instanceof MapType map)
            {
                UIElement elem = UICreatorImporter.elementFromData(map);

                if (elem != null)
                {
                    int relX = map.getInt("x", 0) - minX;
                    int relY = map.getInt("y", 0) - minY;

                    int posX = localX >= 0 ? (localX - targetOriginX + relX) : (map.getInt("x", 0) + 10);
                    int posY = localY >= 0 ? (localY - targetOriginY + relY) : (map.getInt("y", 0) + 10);

                    elem.relative(targetParent).xy(posX, posY);
                    targetParent.add(elem);
                    created.add(elem);
                }
            }
        }

        targetParent.resize();

        return created;
    }

    public static List<UIElement> duplicateElements(Set<UIElement> elements, UIElement targetParent)
    {
        if (elements == null || elements.isEmpty() || targetParent == null)
        {
            return Collections.emptyList();
        }

        List<UIElement> created = new ArrayList<>();

        for (UIElement elem : elements)
        {
            if (elem == null)
            {
                continue;
            }

            MapType data = UICreatorExporter.elementToData(elem);
            UIElement copy = UICreatorImporter.elementFromData(data);

            if (copy != null)
            {
                UIElement parent = elem.hasParent() ? elem.getParent() : targetParent;
                int ox = elem.getFlex().x.offset + 10;
                int oy = elem.getFlex().y.offset + 10;

                copy.relative(parent).xy(ox, oy);
                parent.add(copy);
                created.add(copy);
            }
        }

        targetParent.resize();

        return created;
    }

    /* Alignment Operations */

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

    public static void anchor(UIElement target, UIElement parent, int ax, int ay)
    {
        if (target == null)
        {
            return;
        }

        int pw = parent != null ? parent.area.w : 640;
        int ph = parent != null ? parent.area.h : 360;
        int ew = target.area.w;
        int eh = target.area.h;

        int nx = ax == 0 ? 10 : (ax == 1 ? (pw - ew) / 2 : pw - ew - 10);
        int ny = ay == 0 ? 10 : (ay == 1 ? (ph - eh) / 2 : ph - eh - 10);

        target.xy(nx, ny);

        if (parent != null)
        {
            parent.resize();
        }
    }

    public static void snapToGrid(UIElement target, UIElement parent, int gridSize)
    {
        if (target == null || gridSize <= 1) return;
        int curX = target.getFlex().x.offset;
        int curY = target.getFlex().y.offset;
        int snappedX = Math.round((float) curX / gridSize) * gridSize;
        int snappedY = Math.round((float) curY / gridSize) * gridSize;
        target.xy(snappedX, snappedY);
        if (parent != null) parent.resize();
    }

    public static void packContainer(UICreatorContainer container)
    {
        if (container == null) return;
        int maxR = 0;
        int maxB = 0;
        for (IUIElement child : container.getChildren())
        {
            if (child instanceof UIElement ce)
            {
                int r = ce.getFlex().x.offset + ce.area.w;
                int b = ce.getFlex().y.offset + ce.area.h;
                maxR = Math.max(maxR, r);
                maxB = Math.max(maxB, b);
            }
        }
        int pad = container.padding;
        container.wh(Math.max(40, maxR + pad), Math.max(20, maxB + pad));
        if (container.hasParent()) container.getParent().resize();
    }

    /* Distribution Operations */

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

    /* Z-Order Layering Operations */

    public static void bringToFront(UIElement target, UIElement parent)
    {
        if (target == null || parent == null) return;
        List<IUIElement> children = parent.getChildren();
        if (children.remove(target))
        {
            children.add(target);
            parent.resize();
        }
    }

    public static void sendToBack(UIElement target, UIElement parent)
    {
        if (target == null || parent == null) return;
        List<IUIElement> children = parent.getChildren();
        if (children.remove(target))
        {
            children.add(0, target);
            parent.resize();
        }
    }

    public static void bringForward(UIElement target, UIElement parent)
    {
        if (target == null || parent == null) return;
        List<IUIElement> children = parent.getChildren();
        int idx = children.indexOf(target);
        if (idx >= 0 && idx < children.size() - 1)
        {
            children.remove(idx);
            children.add(idx + 1, target);
            parent.resize();
        }
    }

    public static void sendBackward(UIElement target, UIElement parent)
    {
        if (target == null || parent == null) return;
        List<IUIElement> children = parent.getChildren();
        int idx = children.indexOf(target);
        if (idx > 0)
        {
            children.remove(idx);
            children.add(idx - 1, target);
            parent.resize();
        }
    }

    /* Grouping Operations */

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
