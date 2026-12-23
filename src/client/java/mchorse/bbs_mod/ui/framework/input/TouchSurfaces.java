package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.ui.film.UIClips;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.elements.IFocusedUIElement;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.IViewport;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIClickable;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.utils.UICanvas;
import mchorse.bbs_mod.ui.framework.elements.utils.UIDraggable;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIModelRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.framework.elements.utils.UIViewportStack;
import mchorse.bbs_mod.ui.input.TouchSurface;
import mchorse.bbs_mod.ui.textures.UITextureGrid;
import mchorse.bbs_mod.ui.utils.ScrollDirection;

import java.util.List;

/**
 * Finds what a finger came down on.
 */
final class TouchSurfaces
{
    private final UIViewportStack stack;
    private final int x;
    private final int y;

    static TouchSurface find(UIBaseMenu menu, int x, int y)
    {
        UIElement root = GamepadTargets.getRoot(menu);
        TouchSurface surface = new TouchSurfaces(UIViewportStack.fromElement(root.getParent()), x, y).walk(root, null);

        return surface == null ? TouchSurface.EMPTY : surface;
    }

    private TouchSurfaces(UIViewportStack stack, int x, int y)
    {
        this.stack = stack;
        this.x = x;
        this.y = y;
    }

    /**
     * @param scroll direction of the surface that scrolls the element is in, or {@code null}
     * @return {@code null} when neither the element nor what it has takes the click
     */
    private TouchSurface walk(UIElement element, ScrollDirection scroll)
    {
        if (!element.isVisible())
        {
            return null;
        }

        boolean inside = element.area.isInside(this.stack.localX(this.x), this.stack.localY(this.y));

        if (!(element instanceof IViewport viewport))
        {
            TouchSurface surface = this.walkChildren(element, scroll);

            return surface == null && inside ? this.getSurface(element, scroll) : surface;
        }

        if (!inside)
        {
            return null;
        }

        ScrollDirection inner = element instanceof UIScrollView view && view.scroll.getMax() > 0 ? view.scroll.direction : scroll;

        viewport.apply(this.stack);

        TouchSurface surface = this.walkChildren(element, inner);

        viewport.unapply(this.stack);

        return surface == null && inner != null ? TouchSurface.SCROLL : surface;
    }

    private TouchSurface walkChildren(UIElement element, ScrollDirection scroll)
    {
        List<IUIElement> children = element.getChildren();

        /* The last ones are on top */
        for (int i = children.size() - 1; i >= 0; i--)
        {
            TouchSurface surface = children.get(i) instanceof UIElement child ? this.walk(child, scroll) : null;

            if (surface != null)
            {
                return surface;
            }
        }

        return null;
    }

    private TouchSurface getSurface(UIElement element, ScrollDirection scroll)
    {
        if (element instanceof UIList<?> || element instanceof UITextureGrid)
        {
            return TouchSurface.SCROLL;
        }

        if (element instanceof UICanvas || element instanceof UIDraggable || element instanceof UIClips || element instanceof UIKeyframes || element instanceof UIModelRenderer)
        {
            return TouchSurface.CONTROL;
        }

        if (element instanceof UIClickable<?> || (element instanceof IFocusedUIElement && !(element instanceof UITrackpad)))
        {
            return scroll == null ? TouchSurface.CONTROL : TouchSurface.SCROLL;
        }

        if (element instanceof UILabel || element instanceof UIText)
        {
            return null;
        }

        /* Trackpads, and elements that aren't known but may be dragged, such as a color picker */
        if (element instanceof UITrackpad || (scroll != null && element.getChildren().isEmpty()))
        {
            return scroll == ScrollDirection.VERTICAL ? TouchSurface.SCROLL_VERTICAL : TouchSurface.CONTROL;
        }

        return null;
    }
}
