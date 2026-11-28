package mchorse.bbs_mod.ui.framework.elements;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.utils.undo.IUndoElement;

import java.util.List;
import java.util.function.Consumer;

/**
 * Tree traversal, visibility ancestry checks, and undo-data collection helpers for {@link UIElement}.
 */
final class UIElementTree
{
    private UIElementTree()
    {}

    static UIBaseMenu.UIRootElement getRoot(UIElement start)
    {
        UIElement element = start;

        while (element.getParent() != null)
        {
            element = element.getParent();
        }

        return element instanceof UIBaseMenu.UIRootElement ? (UIBaseMenu.UIRootElement) element : null;
    }

    static <T extends UIElement> T getParent(UIElement start, Class<T> clazz)
    {
        for (UIElement element = start.getParent(); element != null; element = element.getParent())
        {
            if (clazz.isInstance(element))
            {
                return clazz.cast(element);
            }
        }

        return null;
    }

    static boolean isDescendant(UIElement ancestor, UIElement element)
    {
        if (ancestor == element)
        {
            return false;
        }

        while (element != null)
        {
            if (element.parent == ancestor)
            {
                return true;
            }

            element = element.parent;
        }

        return false;
    }

    static <T> List<T> getChildren(UIElement root, Class<T> clazz, List<T> list, boolean includeItself)
    {
        if (includeItself && clazz.isAssignableFrom(root.getClass()))
        {
            list.add(clazz.cast(root));
        }

        for (IUIElement element : root.getChildren())
        {
            if (clazz.isAssignableFrom(element.getClass()))
            {
                list.add(clazz.cast(element));
            }

            if (element instanceof UIElement)
            {
                getChildren((UIElement) element, clazz, list, includeItself);
            }
        }

        return list;
    }

    static <T> void visitChildren(UIElement root, Class<T> clazz, boolean includeItself, Consumer<T> consumer)
    {
        if (consumer == null)
        {
            return;
        }

        if (includeItself && clazz.isAssignableFrom(root.getClass()))
        {
            consumer.accept(clazz.cast(root));
        }

        for (IUIElement element : root.getChildren())
        {
            if (clazz.isAssignableFrom(element.getClass()))
            {
                consumer.accept(clazz.cast(element));
            }

            if (element instanceof UIElement)
            {
                visitChildren((UIElement) element, clazz, includeItself, consumer);
            }
        }
    }

    static boolean canBeSeen(UIElement start)
    {
        if (!start.hasParent() || !start.isVisible())
        {
            return false;
        }

        UIElement element = start;

        while (true)
        {
            if (!element.isVisible())
            {
                return false;
            }

            UIElement parent = element.getParent();

            if (parent == null)
            {
                break;
            }

            element = parent;
        }

        return element instanceof UIBaseMenu.UIRootElement;
    }

    static void applyAllUndoData(UIElement root, MapType data)
    {
        applyAllUndoData(root, data, IUndoElement.class);
    }

    static <T extends IUndoElement> void applyAllUndoData(UIElement root, MapType data, Class<T> clazz)
    {
        visitChildren(root, clazz, true, (child) ->
        {
            String id = child.getUndoId();

            if (!id.isEmpty() && data.has(id))
            {
                child.applyUndoData(data.getMap(id));
            }
        });
    }

    static MapType collectAllUndoData(UIElement root)
    {
        MapType uiData = new MapType();

        visitChildren(root, IUndoElement.class, true, (child) ->
        {
            String id = child.getUndoId();

            if (!id.isEmpty())
            {
                MapType data = new MapType();

                child.collectUndoData(data);
                uiData.put(id, data);
            }
        });

        return uiData;
    }
}
