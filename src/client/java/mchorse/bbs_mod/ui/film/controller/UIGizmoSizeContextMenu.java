package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.context.UIContextMenu;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;

/**
 * Pop-up for viewport gizmo size ({@link BBSSettings#axesScale}) — adapted from 2.2.
 */
public class UIGizmoSizeContextMenu extends UIContextMenu
{
    public UITrackpad size;

    private final UIElement column;

    public UIGizmoSizeContextMenu()
    {
        this.size = new UITrackpad((v) -> BBSSettings.axesScale.set(v.floatValue()));
        this.size.limit(BBSSettings.axesScale).increment(0.5D).values(0.5D, 0.1D, 5D);
        this.size.setValue(BBSSettings.axesScale.get());

        this.column = UI.column(5, 10,
            UI.label(UIKeys.FILM_GIZMO_SIZE),
            this.size
        );
        this.column.relative(this).w(140);

        this.add(this.column);
        this.column.resize();
    }

    @Override
    public boolean isEmpty()
    {
        return false;
    }

    @Override
    public void setMouse(UIContext context)
    {
        this.column.resize();
        this.xy(context.mouseX(), context.mouseY())
            .wh(this.column.area.w, this.column.area.h)
            .bounds(context.menu.overlay, 5);
    }
}
