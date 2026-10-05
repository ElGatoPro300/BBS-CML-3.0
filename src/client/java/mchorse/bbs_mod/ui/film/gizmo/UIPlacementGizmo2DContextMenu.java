package mchorse.bbs_mod.ui.film.gizmo;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIDropdown;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.context.ContextAction;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.Consumer;

/**
 * Context menu factory and cascading submenus for 2D placement gizmo.
 */
public class UIPlacementGizmo2DContextMenu
{
    /**
     * Opens right-click context menu organized with cascading submenus.
     */
    public static void open(UIContext context, IPlaceable2D placeable, PlacementGizmo2DSnapEngine snapEngine)
    {
        open(context, placeable, snapEngine, null, null);
    }

    public static void open(UIContext context, IPlaceable2D placeable, PlacementGizmo2DSnapEngine snapEngine, List<IPlaceable2D> overlapping, Consumer<IPlaceable2D> pickCallback)
    {
        Area mouseArea = new Area(context.mouseX, context.mouseY, 0, 0);
        UIDropdown.UIDropdownList rootList = new UIDropdown.UIDropdownList(mouseArea, true);
        ContextMenuManager manager = new ContextMenuManager().custom(rootList);

        /* Submenu 0: Select Layer / Clip (when overlapping) */
        if (overlapping != null && overlapping.size() > 1 && pickCallback != null)
        {
            manager.action(new UIGizmoSubmenu(rootList, Icons.FOLDER, UIKeys.GIZMO_MENU_OVERLAPPING, (sub) ->
            {
                for (IPlaceable2D item : overlapping)
                {
                    String label = item.getIdentifier();
                    int layer = item.getLayer();

                    if (layer > 0)
                    {
                        label += " (L" + layer + ")";
                    }

                    boolean isCurrent = item.getSource() == placeable.getSource();
                    Icon icon = isCurrent ? Icons.CHECKMARK : Icons.IMAGE;
                    String finalLabel = label;

                    sub.action(icon, IKey.raw(finalLabel), () -> pickCallback.accept(item));
                }
            }));
        }

        /* Submenu 1: Alignment */
        manager.action(new UIGizmoSubmenu(rootList, Icons.ALL_DIRECTIONS, UIKeys.GIZMO_MENU_ALIGN, (sub) ->
        {
            sub.action(Icons.MOVE_LEFT, UIKeys.GIZMO_ALIGN_LEFT, () -> placeable.alignHorizontal(0F, 0F));
            sub.action(Icons.HORIZONTAL, UIKeys.GIZMO_ALIGN_HORIZONTAL, () -> placeable.alignHorizontal(0.5F, 0.5F));
            sub.action(Icons.MOVE_RIGHT, UIKeys.GIZMO_ALIGN_RIGHT, () -> placeable.alignHorizontal(1F, 1F));
            sub.action(Icons.ARROW_UP, UIKeys.GIZMO_ALIGN_TOP, () -> placeable.alignVertical(0F, 0F));
            sub.action(Icons.VERTICAL, UIKeys.GIZMO_ALIGN_VERTICAL, () -> placeable.alignVertical(0.5F, 0.5F));
            sub.action(Icons.ARROW_DOWN, UIKeys.GIZMO_ALIGN_BOTTOM, () -> placeable.alignVertical(1F, 1F));
            sub.action(Icons.ALL_DIRECTIONS, UIKeys.GIZMO_ALIGN_BOTH, () -> placeable.center(true, true));
        }));

        /* Submenu 2: Flip & Transform */
        manager.action(new UIGizmoSubmenu(rootList, Icons.REVERSE, UIKeys.GIZMO_MENU_TRANSFORM, (sub) ->
        {
            sub.action(Icons.HORIZONTAL_ARROW, UIKeys.GIZMO_FLIP_HORIZONTAL, () -> placeable.flip(true, false));
            sub.action(Icons.VERTICAL_ARROW, UIKeys.GIZMO_FLIP_VERTICAL, () -> placeable.flip(false, true));

            if (placeable instanceof ImageOverlayPlaceable imgPlaceable)
            {
                sub.action(Icons.IMAGE, UIKeys.CAMERA_PANELS_IMAGE_RESET_NATIVE_SIZE, imgPlaceable::applyNativeSize);
            }

            sub.action(Icons.SCALE, UIKeys.GIZMO_RESET_SCALE, placeable::resetScale);
            sub.action(Icons.REFRESH, UIKeys.GIZMO_RESET_ALL, placeable::resetTransform);
        }));

        /* Submenu 3: Anchor Point */
        manager.action(new UIGizmoSubmenu(rootList, Icons.MOVE_TO, UIKeys.GIZMO_MENU_ANCHOR, (sub) ->
        {
            sub.action(Icons.ARROW_LEFT, UIKeys.GIZMO_ANCHOR_TOP_LEFT, () -> placeable.setAnchor(0F, 0F));
            sub.action(Icons.ARROW_UP, UIKeys.GIZMO_ANCHOR_TOP_CENTER, () -> placeable.setAnchor(0.5F, 0F));
            sub.action(Icons.ARROW_RIGHT, UIKeys.GIZMO_ANCHOR_TOP_RIGHT, () -> placeable.setAnchor(1F, 0F));
            sub.action(Icons.MOVE_LEFT, UIKeys.GIZMO_ANCHOR_CENTER_LEFT, () -> placeable.setAnchor(0F, 0.5F));
            sub.action(Icons.ALL_DIRECTIONS, UIKeys.GIZMO_ANCHOR_CENTER, () -> placeable.setAnchor(0.5F, 0.5F));
            sub.action(Icons.MOVE_RIGHT, UIKeys.GIZMO_ANCHOR_CENTER_RIGHT, () -> placeable.setAnchor(1F, 0.5F));
            sub.action(Icons.MOVE_DOWN, UIKeys.GIZMO_ANCHOR_BOTTOM_LEFT, () -> placeable.setAnchor(0F, 1F));
            sub.action(Icons.ARROW_DOWN, UIKeys.GIZMO_ANCHOR_BOTTOM_CENTER, () -> placeable.setAnchor(0.5F, 1F));
            sub.action(Icons.SHIFT_TO, UIKeys.GIZMO_ANCHOR_BOTTOM_RIGHT, () -> placeable.setAnchor(1F, 1F));
        }));

        /* Submenu 4: Snapping Options */
        manager.action(new UIGizmoSubmenu(rootList, Icons.PROPERTIES, UIKeys.GIZMO_MENU_SNAPPING, (sub) ->
        {
            Icon midIcon = snapEngine.snapToMiddle ? Icons.CHECKMARK : Icons.NONE;
            sub.action(midIcon, UIKeys.GIZMO_SNAP_MIDDLE, () -> snapEngine.snapToMiddle = !snapEngine.snapToMiddle);

            Icon thirdsIcon = snapEngine.snapToThirds ? Icons.CHECKMARK : Icons.NONE;
            sub.action(thirdsIcon, UIKeys.GIZMO_SNAP_THIRDS, () -> snapEngine.snapToThirds = !snapEngine.snapToThirds);

            Icon edgeIcon = snapEngine.snapToEdges ? Icons.CHECKMARK : Icons.NONE;
            sub.action(edgeIcon, UIKeys.GIZMO_SNAP_EDGES, () -> snapEngine.snapToEdges = !snapEngine.snapToEdges);

            Icon smartIcon = snapEngine.smartSnap ? Icons.CHECKMARK : Icons.NONE;
            sub.action(smartIcon, UIKeys.GIZMO_SNAP_SMART, () -> snapEngine.smartSnap = !snapEngine.smartSnap);
        }));

        context.setContextMenu(manager.create());
    }

    /**
     * Submenu action row that hangs a child dropdown menu off this row on hover or click.
     */
    public static class UIGizmoSubmenu extends ContextAction
    {
        private static final int CHEVRON_W = 4;
        private static final int CHEVRON_H = 6;

        private final UIDropdown.UIDropdownList parent;
        private final Area row = new Area();
        private final Consumer<ContextMenuManager> builder;

        public UIGizmoSubmenu(UIDropdown.UIDropdownList parent, Icon icon, IKey label, Consumer<ContextMenuManager> builder)
        {
            super(icon, label, null);

            this.parent = parent;
            this.builder = builder;
            this.runnable = this::open;
        }

        private void open()
        {
            UIContext context = this.parent.getContext();

            if (context == null)
            {
                return;
            }

            UIDropdown.UIDropdownList list = new UIDropdown.UIDropdownList(this.row, true);
            ContextMenuManager manager = new ContextMenuManager().custom(list);

            this.builder.accept(manager);
            manager.create();

            this.parent.openSubmenu(context, list);
        }

        @Override
        public boolean closesMenu()
        {
            return false;
        }

        @Override
        public int getWidth(FontRenderer font)
        {
            return super.getWidth(font) + CHEVRON_W + 8;
        }

        @Override
        public void render(UIContext context, FontRenderer font, int x, int y, int w, int h, boolean hover, boolean selected)
        {
            super.render(context, font, x, y, w, h, hover, selected);

            this.row.set(x, y, w, h);

            int cx = x + w - CHEVRON_W - 6;
            int cy = y + (h - CHEVRON_H) / 2;

            for (int i = 0; i < CHEVRON_W; i++)
            {
                context.batcher.box(cx + i, cy + i, cx + i + 1, cy + CHEVRON_H - i, Colors.WHITE);
            }

            if (hover)
            {
                context.defer(this::open);
            }
        }
    }
}
