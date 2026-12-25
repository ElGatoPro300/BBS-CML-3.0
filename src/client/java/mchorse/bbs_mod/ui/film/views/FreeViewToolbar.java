package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.ui.utils.GizmoDrawMode;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Bottom transport and shared gizmo modes, using standard BBS layout widgets.
 */
final class FreeViewToolbar
{
    static final int HEIGHT = 24;

    static UIElement create(UIFreeCameraPanel panel, UIToggle toggle, UIIcon reset, UIIcon align, UIIcon lock, UIIcon flat, UIIcon saved, UIIcon quality)
    {
        UIScrollView row = new UIScrollView(ScrollDirection.HORIZONTAL);

        row.scroll.noScrollbar();
        row.row(0).scroll().height(20);
        row.relative(panel).x(0.5F).y(1F, -2).anchor(0.5F, 1F).w(1F, -4).h(20);
        row.getFlex().w.max = 228;

        UIIcon activation = new UIIcon(Icons.CAMERA, pressed -> panel.setActive(!toggle.getValue()))
        {
            @Override
            public void render(UIContext context)
            {
                this.active(toggle.getValue());
                super.render(context);
            }
        };

        UIElement divider = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                context.batcher.box(this.area.mx(), this.area.y + 3, this.area.mx() + 1, this.area.ey() - 3,
                    Colors.setA(Colors.WHITE, 0.25F));
                super.render(context);
            }
        };

        divider.wh(8, 20);
        activation.tooltip(UIKeys.FILM_FREE_VIEW_HELP);
        row.add(
            activation,
            reset,
            align,
            lock,
            flat,
            saved,
            quality,
            divider,
            mode(Icons.ALL_DIRECTIONS, GizmoDrawMode.TRANSLATE, UIKeys.FILM_GIZMO_MOVE),
            mode(Icons.SCALE, GizmoDrawMode.SCALE, UIKeys.FILM_GIZMO_SCALE),
            mode(Icons.ARC, GizmoDrawMode.ROTATE, UIKeys.FILM_GIZMO_ROTATE),
            mode(Icons.SHAPES, GizmoDrawMode.COMBINED, UIKeys.FILM_GIZMO_COMBINED));

        return row;
    }

    private static UIIcon mode(Icon icon, GizmoDrawMode mode, IKey label)
    {
        UIIcon button = new UIIcon(icon, pressed -> Gizmo.INSTANCE.setMode(mode))
        {
            @Override
            public void render(UIContext context)
            {
                this.active(Gizmo.INSTANCE.getMode() == mode);
                super.render(context);
            }
        };

        button.activePrimary();
        button.tooltip(label);

        return button;
    }
}
