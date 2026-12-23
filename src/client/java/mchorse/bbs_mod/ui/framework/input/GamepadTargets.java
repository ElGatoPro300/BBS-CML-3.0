package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.elements.IFocusedUIElement;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.IViewport;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIClickable;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIViewportStack;
import mchorse.bbs_mod.ui.input.FocusFinder.Box;
import mchorse.bbs_mod.ui.utils.Area;

import java.util.ArrayList;
import java.util.List;

/**
 * Finds the controls of a menu a gamepad can go to, where they are on the screen.
 */
final class GamepadTargets
{
    private final UIBaseMenu menu;
    private final UIViewportStack stack;
    private final List<Target> targets = new ArrayList<>();

    /**
     * @param container the scrolling element it is in, or {@code null}
     * @param visible whether its center can be seen right now
     */
    record Target(UIElement element, int index, Box box, UIElement container, boolean visible, Runnable reveal)
    {
        boolean isSame(Target target)
        {
            return this.element == target.element && this.index == target.index;
        }
    }

    static List<Target> collect(UIBaseMenu menu)
    {
        UIElement root = getRoot(menu);
        GamepadTargets targets = new GamepadTargets(menu, UIViewportStack.fromElement(root.getParent()));

        targets.walk(root, menu.viewport, null);

        return targets.targets;
    }

    /** What is on top takes all the input, so nothing below it can be reached. */
    private static UIElement getRoot(UIBaseMenu menu)
    {
        if (menu.context.hasContextMenu())
        {
            return menu.context.contextMenu;
        }

        List<IUIElement> overlays = menu.overlay.getChildren();

        for (int i = overlays.size() - 1; i >= 0; i--)
        {
            if (overlays.get(i) instanceof UIOverlay overlay && !overlay.getChildren(UIOverlayPanel.class).isEmpty())
            {
                return overlay;
            }
        }

        return menu.getRoot();
    }

    private GamepadTargets(UIBaseMenu menu, UIViewportStack stack)
    {
        this.menu = menu;
        this.stack = stack;
    }

    private void walk(UIElement element, Area clip, UIScrollView scroll)
    {
        if (!element.isEnabled())
        {
            return;
        }

        if (element instanceof IGamepadTargets places)
        {
            Area visible = this.intersect(clip, element.area);

            places.collectGamepadTargets((index, x, y, w, h, reveal) ->
            {
                boolean scrolls = reveal != null;

                this.add(element, index, x, y, w, h, scrolls ? visible : clip, scrolls ? element : scroll, reveal);
            });
        }
        else if (element instanceof UIClickable<?> || element instanceof IFocusedUIElement)
        {
            this.add(element, 0, element.area.x, element.area.y, element.area.w, element.area.h, clip, scroll, () -> this.menu.context.scrollTo(element));
        }

        if (element instanceof IViewport viewport)
        {
            Area inside = this.intersect(clip, element.area);

            viewport.apply(this.stack);
            this.walkChildren(element, inside, element instanceof UIScrollView view ? view : scroll);
            viewport.unapply(this.stack);
        }
        else
        {
            this.walkChildren(element, clip, scroll);
        }
    }

    private void walkChildren(UIElement element, Area clip, UIScrollView scroll)
    {
        for (IUIElement child : element.getChildren())
        {
            if (child instanceof UIElement childElement)
            {
                this.walk(childElement, clip, scroll);
            }
        }
    }

    private void add(UIElement element, int index, int x, int y, int w, int h, Area clip, UIElement container, Runnable reveal)
    {
        if (w <= 0 || h <= 0 || clip.w <= 0 || clip.h <= 0)
        {
            return;
        }

        Box box = new Box(this.stack.globalX(x), this.stack.globalY(y), w, h);
        boolean visible = clip.isInside((int) box.centerX(), (int) box.centerY());

        if (visible || container != null)
        {
            this.targets.add(new Target(element, index, box, container, visible, reveal));
        }
    }

    /** @param area in the coordinates of the current viewport */
    private Area intersect(Area clip, Area area)
    {
        int x = Math.max(clip.x, this.stack.globalX(area.x));
        int y = Math.max(clip.y, this.stack.globalY(area.y));
        int ex = Math.min(clip.ex(), this.stack.globalX(area.ex()));
        int ey = Math.min(clip.ey(), this.stack.globalY(area.ey()));

        return new Area(x, y, Math.max(0, ex - x), Math.max(0, ey - y));
    }
}
