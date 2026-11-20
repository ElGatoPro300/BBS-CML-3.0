package mchorse.bbs_mod.collab.permissions;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.context.UIContextMenu;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import mchorse.bbs_mod.ui.utils.keys.InputCodes;

import java.util.List;

/**
 * Read-only shield and badge overlay attached to locked panels when a player
 * has level-0 access or lacks permission for that panel's domain.
 */
public class ReadOnlyOverlay extends UIElement
{
    private static final int VEIL_COLOR = 0x55000000;
    private static final int BADGE_BG = 0xCC161822;
    private static final int BADGE_BORDER = 0xFF8C4646;

    private final boolean clickThrough;

    public static void ensureAttached(UIElement target, boolean locked)
    {
        ensureOverlay(target, locked, false);
    }

    public static void ensureBadgeAttached(UIElement target, boolean locked)
    {
        ensureOverlay(target, locked, true);
    }

    public static void detach(UIElement target)
    {
        if (target == null)
        {
            return;
        }

        ReadOnlyOverlay existing = findDirect(target);

        if (existing != null)
        {
            existing.removeFromParent();
        }
    }

    public static boolean isInsideShield(UIElement element)
    {
        UIElement cursor = element;

        while (cursor != null)
        {
            if (cursor instanceof ReadOnlyOverlay)
            {
                return true;
            }

            ReadOnlyOverlay direct = findDirect(cursor);

            if (direct != null && !direct.clickThrough)
            {
                return true;
            }

            cursor = cursor.getParent();
        }

        return false;
    }

    private static void ensureOverlay(UIElement target, boolean locked, boolean clickThrough)
    {
        if (target == null)
        {
            return;
        }

        ReadOnlyOverlay existing = findDirect(target);

        if (!locked)
        {
            if (existing != null)
            {
                existing.removeFromParent();
            }

            return;
        }

        if (existing != null && existing.clickThrough != clickThrough)
        {
            existing.removeFromParent();
            existing = null;
        }

        if (existing == null)
        {
            existing = new ReadOnlyOverlay(target, clickThrough);
            target.add(existing);
            existing.resize();

            return;
        }

        List<IUIElement> children = target.getChildren();

        if (!children.isEmpty() && children.get(children.size() - 1) != existing)
        {
            existing.removeFromParent();
            target.add(existing);
            existing.resize();
        }
    }

    private static ReadOnlyOverlay findDirect(UIElement parent)
    {
        for (IUIElement child : parent.getChildren())
        {
            if (child instanceof ReadOnlyOverlay overlay)
            {
                return overlay;
            }
        }

        return null;
    }

    public ReadOnlyOverlay(UIElement target, boolean clickThrough)
    {
        this.clickThrough = clickThrough;
        this.relative(target).full(target);
        this.noCulling();
    }

    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        return !this.clickThrough && this.area.isInside(context);
    }

    @Override
    protected boolean subMouseScrolled(UIContext context)
    {
        return !this.clickThrough && this.area.isInside(context);
    }

    @Override
    protected boolean subKeyPressed(UIContext context)
    {
        return !this.clickThrough && this.area.isInside(context) && !context.isPressed(InputCodes.KEY_ESCAPE);
    }

    @Override
    public UIContextMenu createContextMenu(UIContext context)
    {
        return null;
    }

    @Override
    public void render(UIContext context)
    {
        if (!this.clickThrough)
        {
            this.area.render(context.batcher, VEIL_COLOR);
            this.renderCenterBadge(context);
        }
        else
        {
            this.renderCornerBadge(context);
        }
    }

    private void renderCenterBadge(UIContext context)
    {
        FontRenderer font = context.batcher.getFont();
        String label = UIKeys.COLLAB_BBSOP_VIEW_ONLY.get();
        int padX = 8;
        int iconW = 16;
        int gap = 4;
        int boxW = padX * 2 + iconW + gap + font.getWidth(label);
        int boxH = 22;
        int x = this.area.mx(boxW);
        int y = this.area.my(boxH);

        context.batcher.box(x, y, x + boxW, y + boxH, BADGE_BG);
        context.batcher.outline(x, y, x + boxW, y + boxH, BADGE_BORDER);
        context.batcher.icon(Icons.LOCKED, Colors.LIGHTEST_GRAY, x + padX, y + 3);
        context.batcher.textShadow(label, x + padX + iconW + gap, y + (boxH - font.getHeight()) / 2 + 1, Colors.WHITE);
    }

    private void renderCornerBadge(UIContext context)
    {
        FontRenderer font = context.batcher.getFont();
        String label = UIKeys.COLLAB_BBSOP_VIEW_ONLY.get();
        int padX = 6;
        int iconW = 12;
        int gap = 4;
        int boxW = padX * 2 + iconW + gap + font.getWidth(label);
        int boxH = 18;
        int x = this.area.ex() - boxW - 6;
        int y = this.area.y + 4;

        context.batcher.box(x, y, x + boxW, y + boxH, BADGE_BG);
        context.batcher.outline(x, y, x + boxW, y + boxH, BADGE_BORDER);
        context.batcher.icon(Icons.LOCKED, Colors.LIGHTEST_GRAY, x + padX, y + 1);
        context.batcher.textShadow(label, x + padX + iconW + gap, y + (boxH - font.getHeight()) / 2 + 1, Colors.WHITE);
    }
}
