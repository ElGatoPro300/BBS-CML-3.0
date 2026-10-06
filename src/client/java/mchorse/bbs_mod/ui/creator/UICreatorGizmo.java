package mchorse.bbs_mod.ui.creator;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * UICreatorGizmo — 2D transform manipulator for UICreator.
 *
 * <p>Provides 8 handles for moving and resizing elements with multi-selection support,
 * smart magnetic alignment guides, and container auto-layout reordering.</p>
 */
public class UICreatorGizmo
{
    private static final int HANDLE_SIZE = 3;
    private static final int HANDLE_HIT = 5;
    private static final int MIN_SIZE = 10;
    private static final int SNAP_THRESHOLD = 5;

    public static final int MODE_NONE = 0;
    public static final int MODE_MOVE = 1;
    public static final int MODE_NW = 2;
    public static final int MODE_N = 3;
    public static final int MODE_NE = 4;
    public static final int MODE_E = 5;
    public static final int MODE_SE = 6;
    public static final int MODE_S = 7;
    public static final int MODE_SW = 8;
    public static final int MODE_W = 9;

    private final UIElement canvas;
    private UIElement target;
    private final Set<UIElement> multiTargets = new LinkedHashSet<>();
    private final Map<UIElement, int[]> multiStartPositions = new HashMap<>();

    private int mode = MODE_NONE;
    private int startMouseX;
    private int startMouseY;
    private int startElemX;
    private int startElemY;
    private int startElemW;
    private int startElemH;
    private int gridSize = 1;

    private int guideX = -1;
    private int guideY = -1;
    private float zoom = 1F;

    private Runnable onChange;

    public UICreatorGizmo(UIElement canvas)
    {
        this.canvas = canvas;
    }

    public void setZoom(float zoom)
    {
        this.zoom = zoom > 0F ? zoom : 1F;
    }

    public void setTarget(UIElement target)
    {
        this.setTarget(target, null);
    }

    public void setTarget(UIElement target, Set<UIElement> multiSelection)
    {
        this.target = target;
        this.multiTargets.clear();

        if (multiSelection != null && multiSelection.size() > 1)
        {
            this.multiTargets.addAll(multiSelection);

            if (this.target == null)
            {
                this.target = multiSelection.iterator().next();
            }
        }
        else if (target != null)
        {
            this.multiTargets.add(target);
        }

        this.mode = MODE_NONE;
        this.guideX = -1;
        this.guideY = -1;
    }

    public UIElement getTarget()
    {
        return this.target;
    }

    public Set<UIElement> getMultiTargets()
    {
        return Collections.unmodifiableSet(this.multiTargets);
    }

    public boolean isMultiSelecting()
    {
        return this.multiTargets.size() > 1;
    }

    public void setGridSize(int gridSize)
    {
        this.gridSize = Math.max(1, gridSize);
    }

    public int getGridSize()
    {
        return this.gridSize;
    }

    public void setOnChange(Runnable onChange)
    {
        this.onChange = onChange;
    }

    public boolean isDragging()
    {
        return this.mode != MODE_NONE;
    }

    private int snap(int val)
    {
        if (this.gridSize <= 1)
        {
            return val;
        }

        return Math.round((float) val / this.gridSize) * this.gridSize;
    }

    public boolean mouseClicked(UIContext context)
    {
        if (context.mouseButton != 0 || this.target == null)
        {
            return false;
        }

        int mx = context.mouseX;
        int my = context.mouseY;

        /* If multi-selection active, test union bounding box drag */
        if (this.multiTargets.size() > 1)
        {
            int minX = Integer.MAX_VALUE;
            int minY = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE;
            int maxY = Integer.MIN_VALUE;

            for (UIElement elem : this.multiTargets)
            {
                minX = Math.min(minX, elem.area.x);
                minY = Math.min(minY, elem.area.y);
                maxX = Math.max(maxX, elem.area.ex());
                maxY = Math.max(maxY, elem.area.ey());
            }

            int hit = Math.max(2, (int) Math.ceil(HANDLE_HIT / this.zoom));

            if (mx >= minX - hit && mx <= maxX + hit && my >= minY - hit && my <= maxY + hit)
            {
                this.mode = MODE_MOVE;
                this.startMouseX = mx;
                this.startMouseY = my;
                this.multiStartPositions.clear();

                for (UIElement elem : this.multiTargets)
                {
                    Area pArea = elem.hasParent() ? elem.getParent().area : this.canvas.area;

                    this.multiStartPositions.put(elem, new int[] { elem.area.x - pArea.x, elem.area.y - pArea.y });
                }

                return true;
            }

            return false;
        }

        Area a = this.target.area;
        int x1 = a.x;
        int y1 = a.y;
        int x2 = a.x + a.w;
        int y2 = a.y + a.h;
        int hx = (x1 + x2) / 2;
        int hy = (y1 + y2) / 2;

        /* Test corner and edge resize handles first */
        if (this.hitTest(mx, my, x1, y1)) this.mode = MODE_NW;
        else if (this.hitTest(mx, my, hx, y1)) this.mode = MODE_N;
        else if (this.hitTest(mx, my, x2, y1)) this.mode = MODE_NE;
        else if (this.hitTest(mx, my, x2, hy)) this.mode = MODE_E;
        else if (this.hitTest(mx, my, x2, y2)) this.mode = MODE_SE;
        else if (this.hitTest(mx, my, hx, y2)) this.mode = MODE_S;
        else if (this.hitTest(mx, my, x1, y2)) this.mode = MODE_SW;
        else if (this.hitTest(mx, my, x1, hy)) this.mode = MODE_W;
        else if (a.isInside(context)) this.mode = MODE_MOVE;

        if (this.mode != MODE_NONE)
        {
            Area parentArea = this.target.hasParent() ? this.target.getParent().area : this.canvas.area;

            this.startMouseX = mx;
            this.startMouseY = my;
            this.startElemX = a.x - parentArea.x;
            this.startElemY = a.y - parentArea.y;
            this.startElemW = a.w;
            this.startElemH = a.h;

            return true;
        }

        return false;
    }

    private boolean hitTest(int mx, int my, int hx, int hy)
    {
        int hit = Math.max(2, (int) Math.ceil(HANDLE_HIT / this.zoom));

        return Math.abs(mx - hx) <= hit && Math.abs(my - hy) <= hit;
    }

    public boolean mouseReleased(UIContext context)
    {
        if (this.mode != MODE_NONE)
        {
            this.mode = MODE_NONE;
            this.guideX = -1;
            this.guideY = -1;
            this.multiStartPositions.clear();

            if (this.onChange != null)
            {
                this.onChange.run();
            }

            return true;
        }

        return false;
    }

    public void update(UIContext context)
    {
        if (this.mode == MODE_NONE || this.target == null)
        {
            return;
        }

        int dx = context.mouseX - this.startMouseX;
        int dy = context.mouseY - this.startMouseY;

        this.guideX = -1;
        this.guideY = -1;

        if (this.multiTargets.size() > 1 && this.mode == MODE_MOVE)
        {
            this.updateMultiMove(dx, dy);

            return;
        }

        Area parentArea = this.target.hasParent() ? this.target.getParent().area : this.canvas.area;
        int maxW = parentArea.w;
        int maxH = parentArea.h;
        boolean isAutoLayout = this.target.hasParent() && (this.target.getParent() instanceof UICreatorContainer container) && container.layoutMode != UICreatorContainer.LAYOUT_FREEFORM;

        if (this.mode == MODE_MOVE)
        {
            if (isAutoLayout)
            {
                this.updateContainerReorder(context, (UICreatorContainer) this.target.getParent());

                return;
            }

            int targetX = this.startElemX + dx;
            int targetY = this.startElemY + dy;

            /* Magnetic guide snapping */
            targetX = this.calculateSnapX(targetX, this.startElemW);
            targetY = this.calculateSnapY(targetY, this.startElemH);

            int nx = MathUtils.clamp(this.snap(targetX), 0, Math.max(0, maxW - this.startElemW));
            int ny = MathUtils.clamp(this.snap(targetY), 0, Math.max(0, maxH - this.startElemH));

            this.target.xy(nx, ny);
        }
        else if (this.mode == MODE_E)
        {
            int maxAllowedW = Math.max(MIN_SIZE, maxW - this.startElemX);
            int nw = MathUtils.clamp(this.snap(this.startElemW + dx), MIN_SIZE, maxAllowedW);

            this.target.w(nw);
        }
        else if (this.mode == MODE_S)
        {
            int maxAllowedH = Math.max(MIN_SIZE, maxH - this.startElemY);
            int nh = MathUtils.clamp(this.snap(this.startElemH + dy), MIN_SIZE, maxAllowedH);

            this.target.h(nh);
        }
        else if (this.mode == MODE_SE)
        {
            int maxAllowedW = Math.max(MIN_SIZE, maxW - this.startElemX);
            int maxAllowedH = Math.max(MIN_SIZE, maxH - this.startElemY);
            int nw = MathUtils.clamp(this.snap(this.startElemW + dx), MIN_SIZE, maxAllowedW);
            int nh = MathUtils.clamp(this.snap(this.startElemH + dy), MIN_SIZE, maxAllowedH);

            this.target.wh(nw, nh);
        }
        else if (this.mode == MODE_W)
        {
            if (isAutoLayout)
            {
                int maxAllowedW = Math.max(MIN_SIZE, maxW - this.startElemX);
                int nw = MathUtils.clamp(this.snap(this.startElemW - dx), MIN_SIZE, maxAllowedW);

                this.target.w(nw);
            }
            else
            {
                int snappedDx = MathUtils.clamp(this.snap(dx), -this.startElemX, this.startElemW - MIN_SIZE);
                int nw = this.startElemW - snappedDx;

                this.target.x(this.startElemX + snappedDx).w(nw);
            }
        }
        else if (this.mode == MODE_N)
        {
            if (isAutoLayout)
            {
                int maxAllowedH = Math.max(MIN_SIZE, maxH - this.startElemY);
                int nh = MathUtils.clamp(this.snap(this.startElemH - dy), MIN_SIZE, maxAllowedH);

                this.target.h(nh);
            }
            else
            {
                int snappedDy = MathUtils.clamp(this.snap(dy), -this.startElemY, this.startElemH - MIN_SIZE);
                int nh = this.startElemH - snappedDy;

                this.target.y(this.startElemY + snappedDy).h(nh);
            }
        }
        else if (this.mode == MODE_NW)
        {
            if (isAutoLayout)
            {
                int maxAllowedW = Math.max(MIN_SIZE, maxW - this.startElemX);
                int maxAllowedH = Math.max(MIN_SIZE, maxH - this.startElemY);
                int nw = MathUtils.clamp(this.snap(this.startElemW - dx), MIN_SIZE, maxAllowedW);
                int nh = MathUtils.clamp(this.snap(this.startElemH - dy), MIN_SIZE, maxAllowedH);

                this.target.wh(nw, nh);
            }
            else
            {
                int snappedDx = MathUtils.clamp(this.snap(dx), -this.startElemX, this.startElemW - MIN_SIZE);
                int snappedDy = MathUtils.clamp(this.snap(dy), -this.startElemY, this.startElemH - MIN_SIZE);
                int nw = this.startElemW - snappedDx;
                int nh = this.startElemH - snappedDy;

                this.target.xy(this.startElemX + snappedDx, this.startElemY + snappedDy).wh(nw, nh);
            }
        }
        else if (this.mode == MODE_NE)
        {
            if (isAutoLayout)
            {
                int maxAllowedW = Math.max(MIN_SIZE, maxW - this.startElemX);
                int maxAllowedH = Math.max(MIN_SIZE, maxH - this.startElemY);
                int nw = MathUtils.clamp(this.snap(this.startElemW + dx), MIN_SIZE, maxAllowedW);
                int nh = MathUtils.clamp(this.snap(this.startElemH - dy), MIN_SIZE, maxAllowedH);

                this.target.wh(nw, nh);
            }
            else
            {
                int maxAllowedW = Math.max(MIN_SIZE, maxW - this.startElemX);
                int nw = MathUtils.clamp(this.snap(this.startElemW + dx), MIN_SIZE, maxAllowedW);
                int snappedDy = MathUtils.clamp(this.snap(dy), -this.startElemY, this.startElemH - MIN_SIZE);
                int nh = this.startElemH - snappedDy;

                this.target.y(this.startElemY + snappedDy).wh(nw, nh);
            }
        }
        else if (this.mode == MODE_SW)
        {
            if (isAutoLayout)
            {
                int maxAllowedW = Math.max(MIN_SIZE, maxW - this.startElemX);
                int maxAllowedH = Math.max(MIN_SIZE, maxH - this.startElemY);
                int nw = MathUtils.clamp(this.snap(this.startElemW - dx), MIN_SIZE, maxAllowedW);
                int nh = MathUtils.clamp(this.snap(this.startElemH + dy), MIN_SIZE, maxAllowedH);

                this.target.wh(nw, nh);
            }
            else
            {
                int snappedDx = MathUtils.clamp(this.snap(dx), -this.startElemX, this.startElemW - MIN_SIZE);
                int nw = this.startElemW - snappedDx;
                int maxAllowedH = Math.max(MIN_SIZE, maxH - this.startElemY);
                int nh = MathUtils.clamp(this.snap(this.startElemH + dy), MIN_SIZE, maxAllowedH);

                this.target.x(this.startElemX + snappedDx).wh(nw, nh);
            }
        }

        if (this.target.hasParent())
        {
            this.target.getParent().resize();
        }
        else
        {
            this.target.resize();
        }
    }

    private void updateMultiMove(int dx, int dy)
    {
        for (Map.Entry<UIElement, int[]> entry : this.multiStartPositions.entrySet())
        {
            UIElement elem = entry.getKey();
            int[] start = entry.getValue();

            int nx = Math.max(0, this.snap(start[0] + dx));
            int ny = Math.max(0, this.snap(start[1] + dy));

            elem.xy(nx, ny);
            elem.resize();
        }
    }

    private void updateContainerReorder(UIContext context, UICreatorContainer container)
    {
        List<IUIElement> children = container.getChildren();
        int curIdx = children.indexOf(this.target);

        if (curIdx < 0)
        {
            return;
        }

        boolean isRow = container.layoutMode == UICreatorContainer.LAYOUT_ROW;

        for (int i = 0; i < children.size(); i++)
        {
            if (i == curIdx)
            {
                continue;
            }

            IUIElement child = children.get(i);

            if (!(child instanceof UIElement uie))
            {
                continue;
            }

            int boundary = isRow ? uie.area.mx() : uie.area.my();
            int mousePos = isRow ? context.mouseX : context.mouseY;

            if ((curIdx < i && mousePos > boundary) || (curIdx > i && mousePos < boundary))
            {
                children.remove(this.target);
                children.add(i, this.target);
                container.applyLayout();
                break;
            }
        }
    }

    private int calculateSnapX(int x, int w)
    {
        if (this.canvas == null || this.target == null)
        {
            return x;
        }

        UIElement parent = this.target.hasParent() ? this.target.getParent() : this.canvas;
        Area parentArea = parent.area;
        int parentW = parentArea.w;

        int right = x + w;
        int center = x + w / 2;
        int threshold = Math.max(2, (int) Math.round(SNAP_THRESHOLD / this.zoom));

        /* Snap to parent bounds and center */
        if (Math.abs(x) <= threshold)
        {
            this.guideX = parentArea.x;

            return 0;
        }

        if (Math.abs(center - parentW / 2) <= threshold)
        {
            this.guideX = parentArea.x + parentW / 2;

            return parentW / 2 - w / 2;
        }

        if (Math.abs(right - parentW) <= threshold)
        {
            this.guideX = parentArea.ex();

            return parentW - w;
        }

        /* Snap to sibling elements */
        for (IUIElement child : parent.getChildren())
        {
            if (child == this.target || !(child instanceof UIElement uie))
            {
                continue;
            }

            Area a = uie.area;
            int relX = a.x - parentArea.x;
            int relEx = a.ex() - parentArea.x;
            int relMx = relX + a.w / 2;

            if (Math.abs(x - relX) <= threshold) { this.guideX = a.x; return relX; }
            if (Math.abs(x - relEx) <= threshold) { this.guideX = a.ex(); return relEx; }
            if (Math.abs(right - relX) <= threshold) { this.guideX = a.x; return relX - w; }
            if (Math.abs(right - relEx) <= threshold) { this.guideX = a.ex(); return relX - w; }
            if (Math.abs(center - relMx) <= threshold) { this.guideX = a.mx(); return relMx - w / 2; }
        }

        return x;
    }

    private int calculateSnapY(int y, int h)
    {
        if (this.canvas == null || this.target == null)
        {
            return y;
        }

        UIElement parent = this.target.hasParent() ? this.target.getParent() : this.canvas;
        Area parentArea = parent.area;
        int parentH = parentArea.h;

        int bottom = y + h;
        int middle = y + h / 2;

        int threshold = Math.max(2, (int) Math.round(SNAP_THRESHOLD / this.zoom));

        /* Snap to parent bounds and center */
        if (Math.abs(y) <= threshold)
        {
            this.guideY = parentArea.y;

            return 0;
        }

        if (Math.abs(middle - parentH / 2) <= threshold)
        {
            this.guideY = parentArea.y + parentH / 2;

            return parentH / 2 - h / 2;
        }

        if (Math.abs(bottom - parentH) <= threshold)
        {
            this.guideY = parentArea.ey();

            return parentH - h;
        }

        /* Snap to sibling elements */
        for (IUIElement child : parent.getChildren())
        {
            if (child == this.target || !(child instanceof UIElement uie))
            {
                continue;
            }

            Area a = uie.area;
            int relY = a.y - parentArea.y;
            int relEy = a.ey() - parentArea.y;
            int relMy = relY + a.h / 2;

            if (Math.abs(y - relY) <= threshold) { this.guideY = a.y; return relY; }
            if (Math.abs(y - relEy) <= threshold) { this.guideY = a.ey(); return relEy; }
            if (Math.abs(bottom - relY) <= threshold) { this.guideY = a.y; return relY - h; }
            if (Math.abs(bottom - relEy) <= threshold) { this.guideY = a.ey(); return relEy - h; }
            if (Math.abs(middle - relMy) <= threshold) { this.guideY = a.my(); return relMy - h / 2; }
        }

        return y;
    }

    public void render(UIContext context)
    {
        if (this.target == null)
        {
            return;
        }

        /* Render smart magnetic guide lines if snapping */
        if (this.guideX >= 0)
        {
            context.batcher.box(this.guideX, this.canvas.area.y, this.guideX + 1, this.canvas.area.ey(), 0xFF00E5FF);
        }

        if (this.guideY >= 0)
        {
            context.batcher.box(this.canvas.area.x, this.guideY, this.canvas.area.ex(), this.guideY + 1, 0xFF00E5FF);
        }

        /* If multi-selection active, render frames around all selected elements */
        if (this.multiTargets.size() > 1)
        {
            int minX = Integer.MAX_VALUE;
            int minY = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE;
            int maxY = Integer.MIN_VALUE;

            for (UIElement elem : this.multiTargets)
            {
                Area ea = elem.area;
                context.batcher.outline(ea.x, ea.y, ea.ex(), ea.ey(), 0x994488FF, 1);

                minX = Math.min(minX, ea.x);
                minY = Math.min(minY, ea.y);
                maxX = Math.max(maxX, ea.ex());
                maxY = Math.max(maxY, ea.ey());
            }

            /* Draw union bounding box and move handles */
            context.batcher.outline(minX - 1, minY - 1, maxX + 1, maxY + 1, 0xFF4488FF, 1);
            this.renderHandle(context, minX - 1, minY - 1);
            this.renderHandle(context, maxX + 1, minY - 1);
            this.renderHandle(context, maxX + 1, maxY + 1);
            this.renderHandle(context, minX - 1, maxY + 1);

            String tag = this.multiTargets.size() + " items selected (" + (maxX - minX) + " \u00D7 " + (maxY - minY) + ")";
            int tagWidth = context.batcher.getFont().getWidth(tag);
            context.batcher.box(minX, maxY + 4, minX + tagWidth + 4, maxY + 14, 0xCC000000);
            context.batcher.text(tag, minX + 2, maxY + 5, Colors.WHITE);

            return;
        }

        Area a = this.target.area;
        int x1 = a.x;
        int y1 = a.y;
        int x2 = a.x + a.w;
        int y2 = a.y + a.h;
        int mx = (x1 + x2) / 2;
        int my = (y1 + y2) / 2;

        /* Bounding frame outline */
        int outlineColor = this.mode == MODE_NONE ? (Colors.A75 | (Colors.WHITE & Colors.RGB)) : Colors.WHITE;

        context.batcher.outline(x1, y1, x2, y2, outlineColor, 1);

        /* 8 drag handles */
        this.renderHandle(context, x1, y1);
        this.renderHandle(context, mx, y1);
        this.renderHandle(context, x2, y1);
        this.renderHandle(context, x2, my);
        this.renderHandle(context, x2, y2);
        this.renderHandle(context, mx, y2);
        this.renderHandle(context, x1, y2);
        this.renderHandle(context, x1, my);

        /* Dimensions tag */
        String dims = a.w + " \u00D7 " + a.h;

        if (this.target instanceof UICreatorContainer container)
        {
            String modeStr = container.layoutMode == UICreatorContainer.LAYOUT_ROW ? UIKeys.UI_CREATOR_LAYOUT_ROW.get() : (container.layoutMode == UICreatorContainer.LAYOUT_COLUMN ? UIKeys.UI_CREATOR_LAYOUT_COLUMN.get() : UIKeys.UI_CREATOR_LAYOUT_FREEFORM.get());
            dims += " [" + modeStr + "]";
        }

        int strWidth = context.batcher.getFont().getWidth(dims);
        int tagY = y2 + 4;

        if (tagY + 12 > this.canvas.area.y + this.canvas.area.h)
        {
            tagY = y1 - 12;
        }

        context.batcher.box(x1, tagY, x1 + strWidth + 4, tagY + 10, 0xCC000000);
        context.batcher.text(dims, x1 + 2, tagY + 1, Colors.WHITE);
    }

    private void renderHandle(UIContext context, int x, int y)
    {
        int s = Math.max(1, (int) Math.round(HANDLE_SIZE / this.zoom));

        context.batcher.box(x - s, y - s, x + s, y + s, Colors.WHITE);
        context.batcher.outline(x - s, y - s, x + s, y + s, Colors.A100, 1);
    }
}
