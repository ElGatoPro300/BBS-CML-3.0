package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIClips;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.input.GamepadContext;
import mchorse.bbs_mod.ui.windows.DetachedPanelMenu;

/**
 * Tells what the user is doing in a menu, for the bindings of the gamepad.
 */
public final class GamepadContexts
{
    private GamepadContexts()
    {}

    /** @param fly whether the button that flies the camera while held is down */
    public static GamepadContext find(UIBaseMenu menu, int x, int y, boolean fly)
    {
        if (UIOverlay.has(menu.context) || menu.context.hasContextMenu())
        {
            return GamepadContext.INTERFACE;
        }

        UIFilmPanel film = getFilm(menu);

        if (film != null && film.getController().isControlling())
        {
            return GamepadContext.ACTOR;
        }

        if ((film != null && film.isFlying()) || (fly && film == null && menu instanceof UIDashboard dashboard && dashboard.orbitUI.getControl()))
        {
            return GamepadContext.FLIGHT;
        }

        return isOver(menu, UIClips.class, x, y) || isOver(menu, UIKeyframes.class, x, y) ? GamepadContext.TIMELINE : GamepadContext.INTERFACE;
    }

    /** @return the film editor the menu shows, or {@code null} */
    public static UIFilmPanel getFilm(UIBaseMenu menu)
    {
        if (menu instanceof DetachedPanelMenu detached)
        {
            return detached.getFilm();
        }

        return menu instanceof UIDashboard dashboard && dashboard.getPanels().panel instanceof UIFilmPanel film ? film : null;
    }

    private static <T extends UIElement> boolean isOver(UIBaseMenu menu, Class<T> type, int x, int y)
    {
        for (T element : menu.getRoot().getChildren(type))
        {
            if (element.area.isInside(x, y) && element.canBeSeen())
            {
                return true;
            }
        }

        return false;
    }
}
