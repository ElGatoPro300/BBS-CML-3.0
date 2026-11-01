package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.controller.UIGizmoSizeContextMenu;
import mchorse.bbs_mod.ui.film.controller.UIGizmoThicknessContextMenu;
import mchorse.bbs_mod.ui.film.controller.UIGizmoTranslateSpeedContextMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.context.UIContextMenu;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.Supplier;

/** Shared viewport controls for gizmo modes and appearance. */
public final class UIGizmoToolbar extends UIElement
{
    public static UIIcon modeButton(Icon icon, GizmoDrawMode mode, IKey label)
    {
        UIIcon button = new UIIcon(icon, b ->
        {
            Gizmo.INSTANCE.setMode(mode);
            UIUtils.playClick();
        })
        {
            @Override
            public void render(UIContext context)
            {
                this.active(Gizmo.INSTANCE.getMode() == mode);
                super.render(context);
            }
        };
        button.tooltip(label, Direction.RIGHT);
        button.activeBackground(Colors.A50 | Colors.BLUE);
        return button;
    }

    public UIGizmoToolbar()
    {
        this.column(0).vertical().stretch().height(20);
        this.w(20).h(160);
        this.add(modeButton(Icons.ALL_DIRECTIONS, GizmoDrawMode.TRANSLATE, UIKeys.FILM_GIZMO_MOVE),
            modeButton(Icons.SCALE, GizmoDrawMode.SCALE, UIKeys.FILM_GIZMO_SCALE),
            modeButton(Icons.ARC, GizmoDrawMode.ROTATE, UIKeys.FILM_GIZMO_ROTATE),
            modeButton(Icons.SHAPES, GizmoDrawMode.COMBINED, UIKeys.FILM_GIZMO_COMBINED),
            modeButton(Icons.SPHERE, GizmoDrawMode.TOP, UIKeys.FILM_GIZMO_TOP));
        this.option(Icons.MAXIMIZE, UIKeys.FILM_GIZMO_SIZE, UIGizmoSizeContextMenu::new);
        this.option(Icons.LINE, UIKeys.FILM_GIZMO_THICKNESS, UIGizmoThicknessContextMenu::new);
        this.option(Icons.FORWARD, UIKeys.FILM_GIZMO_TRANSLATE_SPEED, UIGizmoTranslateSpeedContextMenu::new);
    }

    private void option(Icon icon, IKey label, Supplier<UIContextMenu> menu)
    {
        UIIcon button = new UIIcon(icon, b -> this.getContext().replaceContextMenu(menu.get()));
        button.tooltip(label, Direction.RIGHT);
        this.add(button);
    }

    @Override
    public void render(UIContext context)
    {
        this.area.render(context.batcher, 0xCC18191C);
        super.render(context);
    }
}
