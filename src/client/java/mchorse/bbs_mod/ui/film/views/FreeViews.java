package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.graphics.window.SceneContext;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The secondary views of the film editor. All of them are optional and independent of each other. */
public final class FreeViews
{
    /** The panels of the dock, the first one is from when there was only one. */
    private static final List<String> IDS = List.of(UIFreeCameraPanel.ID, "free_camera_2", "free_camera_3");

    private final List<UIFreeCameraPanel> views = new ArrayList<>();

    public static boolean isView(String id)
    {
        return IDS.contains(id);
    }

    public static List<String> getIds()
    {
        return IDS;
    }

    public static IKey getLabel(String id)
    {
        int index = IDS.indexOf(id);

        return index <= 0 ? UIKeys.FILM_FREE_VIEW_TITLE : UIKeys.FILM_FREE_VIEW_TITLE_NUMBER.format(index + 1);
    }

    public FreeViews(UIFilmPanel film)
    {
        for (int i = 0; i < IDS.size(); i++)
        {
            this.views.add(new UIFreeCameraPanel(film));
        }
    }

    public void register(Map<String, UIElement> panels)
    {
        for (int i = 0; i < IDS.size(); i++)
        {
            panels.put(IDS.get(i), this.views.get(i));
        }
    }

    public List<UIFreeCameraPanel> getAll()
    {
        return this.views;
    }

    /** The view that takes the keys and the mouse of the window, or null. */
    UIFreeCameraPanel getNavigated(UIContext context)
    {
        for (UIFreeCameraPanel view : this.views)
        {
            if (view.capturesNavigation(context))
            {
                return view;
            }
        }

        return null;
    }

    /** The view under the mouse, or null. */
    public UIFreeCameraPanel getHovered()
    {
        for (UIFreeCameraPanel view : this.views)
        {
            if (view.isHovered())
            {
                return view;
            }
        }

        return null;
    }

    /** The first view that is on, or null. */
    public UIFreeCameraPanel getActive()
    {
        for (UIFreeCameraPanel view : this.views)
        {
            if (view.isActive())
            {
                return view;
            }
        }

        return null;
    }

    public boolean isDrawing()
    {
        return this.views.stream().anyMatch((view) -> view.getView() != null);
    }

    public void renderMarkers(SceneContext context)
    {
        for (UIFreeCameraPanel view : this.views)
        {
            view.renderMarker(context);
        }
    }

    public void close()
    {
        this.views.forEach(UIFreeCameraPanel::close);
    }
}
