package mchorse.bbs_mod.ui.film.gizmo;

import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.utils.Area;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure 2D snapping math processor for placement gizmo operations.
 * Handles magnetic viewport guides (middle, rule of thirds, safe margins)
 * and smart alignment lines against other placeables on screen.
 */
public class PlacementGizmo2DSnapEngine
{
    public static final int SNAP_DISTANCE = 6;
    public static final int SAFE_PADDING = 10;

    public boolean snapToMiddle = true;
    public boolean snapToThirds = true;
    public boolean snapToEdges = true;
    public boolean smartSnap = true;

    private final List<SnapGuide2D> activeGuides = new ArrayList<>();

    public List<SnapGuide2D> getActiveGuides()
    {
        return this.activeGuides;
    }

    public void clearGuides()
    {
        this.activeGuides.clear();
    }

    public void renderGuides(Batcher2D batcher)
    {
        for (SnapGuide2D guide : this.activeGuides)
        {
            guide.render(batcher);
        }
    }

    /**
     * Compute magnetic snapping for moving a placeable bounding box.
     * Returns [snappedX, snappedY].
     */
    public int[] snapMove(int rawX, int rawY, int w, int h, Area viewport, int filmW, int filmH, IPlaceable2D active, List<IPlaceable2D> others)
    {
        int newX = rawX;
        int newY = rawY;

        /* Middle viewport snapping */
        if (this.snapToMiddle)
        {
            int vmcx = viewport.mx();
            int vmcy = viewport.my();
            int mcx = newX + w / 2;
            int mcy = newY + h / 2;

            if (Math.abs(mcx - vmcx) <= SNAP_DISTANCE)
            {
                newX = vmcx - w / 2;
                this.activeGuides.add(SnapGuide2D.centerVertical(vmcx, viewport.y, viewport.ey()));
            }
            else if (Math.abs(newX - vmcx) <= SNAP_DISTANCE)
            {
                newX = vmcx;
                this.activeGuides.add(SnapGuide2D.centerVertical(vmcx, viewport.y, viewport.ey()));
            }
            else if (Math.abs(newX + w - vmcx) <= SNAP_DISTANCE)
            {
                newX = vmcx - w;
                this.activeGuides.add(SnapGuide2D.centerVertical(vmcx, viewport.y, viewport.ey()));
            }

            if (Math.abs(mcy - vmcy) <= SNAP_DISTANCE)
            {
                newY = vmcy - h / 2;
                this.activeGuides.add(SnapGuide2D.centerHorizontal(vmcy, viewport.x, viewport.ex()));
            }
            else if (Math.abs(newY - vmcy) <= SNAP_DISTANCE)
            {
                newY = vmcy;
                this.activeGuides.add(SnapGuide2D.centerHorizontal(vmcy, viewport.x, viewport.ex()));
            }
            else if (Math.abs(newY + h - vmcy) <= SNAP_DISTANCE)
            {
                newY = vmcy - h;
                this.activeGuides.add(SnapGuide2D.centerHorizontal(vmcy, viewport.x, viewport.ex()));
            }
        }

        /* Rule of Thirds snapping */
        if (this.snapToThirds)
        {
            int t1x = viewport.x + viewport.w / 3;
            int t2x = viewport.x + viewport.w - viewport.w / 3;
            int t1y = viewport.y + viewport.h / 3;
            int t2y = viewport.y + viewport.h - viewport.h / 3;
            int mcx = newX + w / 2;
            int mcy = newY + h / 2;

            int[] txs = new int[] { t1x, t2x };

            for (int tx : txs)
            {
                if (Math.abs(mcx - tx) <= SNAP_DISTANCE)
                {
                    newX = tx - w / 2;
                    this.activeGuides.add(SnapGuide2D.thirdsVertical(tx, viewport.y, viewport.ey()));
                    break;
                }
                else if (Math.abs(newX - tx) <= SNAP_DISTANCE)
                {
                    newX = tx;
                    this.activeGuides.add(SnapGuide2D.thirdsVertical(tx, viewport.y, viewport.ey()));
                    break;
                }
                else if (Math.abs(newX + w - tx) <= SNAP_DISTANCE)
                {
                    newX = tx - w;
                    this.activeGuides.add(SnapGuide2D.thirdsVertical(tx, viewport.y, viewport.ey()));
                    break;
                }
            }

            int[] tys = new int[] { t1y, t2y };

            for (int ty : tys)
            {
                if (Math.abs(mcy - ty) <= SNAP_DISTANCE)
                {
                    newY = ty - h / 2;
                    this.activeGuides.add(SnapGuide2D.thirdsHorizontal(ty, viewport.x, viewport.ex()));
                    break;
                }
                else if (Math.abs(newY - ty) <= SNAP_DISTANCE)
                {
                    newY = ty;
                    this.activeGuides.add(SnapGuide2D.thirdsHorizontal(ty, viewport.x, viewport.ex()));
                    break;
                }
                else if (Math.abs(newY + h - ty) <= SNAP_DISTANCE)
                {
                    newY = ty - h;
                    this.activeGuides.add(SnapGuide2D.thirdsHorizontal(ty, viewport.x, viewport.ex()));
                    break;
                }
            }
        }

        /* Viewport Edges & Corners snapping (flush 0px and safe margin) */
        if (this.snapToEdges)
        {
            int pad = SAFE_PADDING;

            /* Left edge */
            if (Math.abs(newX - viewport.x) <= SNAP_DISTANCE)
            {
                newX = viewport.x;
                this.activeGuides.add(SnapGuide2D.edgeVertical(viewport.x, viewport.y, viewport.ey()));
            }
            else if (Math.abs(newX - (viewport.x + pad)) <= SNAP_DISTANCE)
            {
                newX = viewport.x + pad;
                this.activeGuides.add(SnapGuide2D.edgeVertical(viewport.x + pad, viewport.y, viewport.ey()));
            }
            /* Right edge */
            else if (Math.abs(newX + w - viewport.ex()) <= SNAP_DISTANCE)
            {
                newX = viewport.ex() - w;
                this.activeGuides.add(SnapGuide2D.edgeVertical(viewport.ex(), viewport.y, viewport.ey()));
            }
            else if (Math.abs(newX + w - (viewport.ex() - pad)) <= SNAP_DISTANCE)
            {
                newX = viewport.ex() - w - pad;
                this.activeGuides.add(SnapGuide2D.edgeVertical(viewport.ex() - pad, viewport.y, viewport.ey()));
            }

            /* Top edge */
            if (Math.abs(newY - viewport.y) <= SNAP_DISTANCE)
            {
                newY = viewport.y;
                this.activeGuides.add(SnapGuide2D.edgeHorizontal(viewport.y, viewport.x, viewport.ex()));
            }
            else if (Math.abs(newY - (viewport.y + pad)) <= SNAP_DISTANCE)
            {
                newY = viewport.y + pad;
                this.activeGuides.add(SnapGuide2D.edgeHorizontal(viewport.y + pad, viewport.x, viewport.ex()));
            }
            /* Bottom edge */
            else if (Math.abs(newY + h - viewport.ey()) <= SNAP_DISTANCE)
            {
                newY = viewport.ey() - h;
                this.activeGuides.add(SnapGuide2D.edgeHorizontal(viewport.ey(), viewport.x, viewport.ex()));
            }
            else if (Math.abs(newY + h - (viewport.ey() - pad)) <= SNAP_DISTANCE)
            {
                newY = viewport.ey() - h - pad;
                this.activeGuides.add(SnapGuide2D.edgeHorizontal(viewport.ey() - pad, viewport.x, viewport.ex()));
            }
        }

        /* Smart snap against other active placeables */
        if (this.smartSnap && others != null)
        {
            for (IPlaceable2D other : others)
            {
                Area ob = other.getScreenBounds(viewport, filmW, filmH);

                if (Math.abs((newX + w / 2) - ob.mx()) <= SNAP_DISTANCE)
                {
                    newX = ob.mx() - w / 2;
                    this.activeGuides.add(SnapGuide2D.smartVertical(ob.mx(), Math.min(newY, ob.y), Math.max(newY + h, ob.ey())));
                }
                else if (Math.abs(newX - ob.x) <= SNAP_DISTANCE)
                {
                    newX = ob.x;
                    this.activeGuides.add(SnapGuide2D.smartVertical(ob.x, Math.min(newY, ob.y), Math.max(newY + h, ob.ey())));
                }
                else if (Math.abs(newX + w - ob.ex()) <= SNAP_DISTANCE)
                {
                    newX = ob.ex() - w;
                    this.activeGuides.add(SnapGuide2D.smartVertical(ob.ex(), Math.min(newY, ob.y), Math.max(newY + h, ob.ey())));
                }

                if (Math.abs((newY + h / 2) - ob.my()) <= SNAP_DISTANCE)
                {
                    newY = ob.my() - h / 2;
                    this.activeGuides.add(SnapGuide2D.smartHorizontal(ob.my(), Math.min(newX, ob.x), Math.max(newX + w, ob.ex())));
                }
                else if (Math.abs(newY - ob.y) <= SNAP_DISTANCE)
                {
                    newY = ob.y;
                    this.activeGuides.add(SnapGuide2D.smartHorizontal(ob.y, Math.min(newX, ob.x), Math.max(newX + w, ob.ex())));
                }
                else if (Math.abs(newY + h - ob.ey()) <= SNAP_DISTANCE)
                {
                    newY = ob.ey() - h;
                    this.activeGuides.add(SnapGuide2D.smartHorizontal(ob.ey(), Math.min(newX, ob.x), Math.max(newX + w, ob.ex())));
                }
            }
        }

        return new int[] { newX, newY };
    }

    /**
     * Compute snapping for resizing from the right edge.
     */
    public int snapResizeRight(int newX, int newW, int newY, int newH, Area viewport, int filmW, int filmH, IPlaceable2D active, List<IPlaceable2D> others)
    {
        int rx = newX + newW;

        if (this.snapToEdges)
        {
            int pad = SAFE_PADDING;

            if (Math.abs(rx - viewport.ex()) <= SNAP_DISTANCE)
            {
                this.activeGuides.add(SnapGuide2D.edgeVertical(viewport.ex(), viewport.y, viewport.ey()));
                return viewport.ex() - newX;
            }
            else if (Math.abs(rx - (viewport.ex() - pad)) <= SNAP_DISTANCE)
            {
                this.activeGuides.add(SnapGuide2D.edgeVertical(viewport.ex() - pad, viewport.y, viewport.ey()));
                return (viewport.ex() - pad) - newX;
            }
        }

        if (this.snapToMiddle)
        {
            int vmcx = viewport.mx();

            if (Math.abs(rx - vmcx) <= SNAP_DISTANCE)
            {
                this.activeGuides.add(SnapGuide2D.centerVertical(vmcx, viewport.y, viewport.ey()));
                return vmcx - newX;
            }
        }

        if (this.snapToThirds)
        {
            int t1x = viewport.x + viewport.w / 3;
            int t2x = viewport.x + viewport.w - viewport.w / 3;

            if (Math.abs(rx - t1x) <= SNAP_DISTANCE)
            {
                this.activeGuides.add(SnapGuide2D.thirdsVertical(t1x, viewport.y, viewport.ey()));
                return t1x - newX;
            }
            else if (Math.abs(rx - t2x) <= SNAP_DISTANCE)
            {
                this.activeGuides.add(SnapGuide2D.thirdsVertical(t2x, viewport.y, viewport.ey()));
                return t2x - newX;
            }
        }

        if (this.smartSnap && others != null)
        {
            for (IPlaceable2D other : others)
            {
                Area ob = other.getScreenBounds(viewport, filmW, filmH);

                if (Math.abs(rx - ob.x) <= SNAP_DISTANCE)
                {
                    this.activeGuides.add(SnapGuide2D.smartVertical(ob.x, Math.min(newY, ob.y), Math.max(newY + newH, ob.ey())));
                    return ob.x - newX;
                }
                else if (Math.abs(rx - ob.ex()) <= SNAP_DISTANCE)
                {
                    this.activeGuides.add(SnapGuide2D.smartVertical(ob.ex(), Math.min(newY, ob.y), Math.max(newY + newH, ob.ey())));
                    return ob.ex() - newX;
                }
                else if (Math.abs(rx - ob.mx()) <= SNAP_DISTANCE)
                {
                    this.activeGuides.add(SnapGuide2D.smartVertical(ob.mx(), Math.min(newY, ob.y), Math.max(newY + newH, ob.ey())));
                    return ob.mx() - newX;
                }
            }
        }

        return newW;
    }

    /**
     * Compute snapping for resizing from the left edge.
     * Returns [newX, newW].
     */
    public int[] snapResizeLeft(int newX, int newY, int newH, int initialEx, Area viewport, int filmW, int filmH, IPlaceable2D active, List<IPlaceable2D> others)
    {
        int lx = newX;

        if (this.snapToEdges)
        {
            int pad = SAFE_PADDING;

            if (Math.abs(lx - viewport.x) <= SNAP_DISTANCE)
            {
                this.activeGuides.add(SnapGuide2D.edgeVertical(viewport.x, viewport.y, viewport.ey()));
                return new int[] { viewport.x, initialEx - viewport.x };
            }
            else if (Math.abs(lx - (viewport.x + pad)) <= SNAP_DISTANCE)
            {
                this.activeGuides.add(SnapGuide2D.edgeVertical(viewport.x + pad, viewport.y, viewport.ey()));
                return new int[] { viewport.x + pad, initialEx - (viewport.x + pad) };
            }
        }

        if (this.snapToMiddle)
        {
            int vmcx = viewport.mx();

            if (Math.abs(lx - vmcx) <= SNAP_DISTANCE)
            {
                this.activeGuides.add(SnapGuide2D.centerVertical(vmcx, viewport.y, viewport.ey()));
                return new int[] { vmcx, initialEx - vmcx };
            }
        }

        if (this.snapToThirds)
        {
            int t1x = viewport.x + viewport.w / 3;
            int t2x = viewport.x + viewport.w - viewport.w / 3;

            if (Math.abs(lx - t1x) <= SNAP_DISTANCE)
            {
                this.activeGuides.add(SnapGuide2D.thirdsVertical(t1x, viewport.y, viewport.ey()));
                return new int[] { t1x, initialEx - t1x };
            }
            else if (Math.abs(lx - t2x) <= SNAP_DISTANCE)
            {
                this.activeGuides.add(SnapGuide2D.thirdsVertical(t2x, viewport.y, viewport.ey()));
                return new int[] { t2x, initialEx - t2x };
            }
        }

        if (this.smartSnap && others != null)
        {
            for (IPlaceable2D other : others)
            {
                Area ob = other.getScreenBounds(viewport, filmW, filmH);

                if (Math.abs(lx - ob.x) <= SNAP_DISTANCE)
                {
                    this.activeGuides.add(SnapGuide2D.smartVertical(ob.x, Math.min(newY, ob.y), Math.max(newY + newH, ob.ey())));
                    return new int[] { ob.x, initialEx - ob.x };
                }
                else if (Math.abs(lx - ob.ex()) <= SNAP_DISTANCE)
                {
                    this.activeGuides.add(SnapGuide2D.smartVertical(ob.ex(), Math.min(newY, ob.y), Math.max(newY + newH, ob.ey())));
                    return new int[] { ob.ex(), initialEx - ob.ex() };
                }
                else if (Math.abs(lx - ob.mx()) <= SNAP_DISTANCE)
                {
                    this.activeGuides.add(SnapGuide2D.smartVertical(ob.mx(), Math.min(newY, ob.y), Math.max(newY + newH, ob.ey())));
                    return new int[] { ob.mx(), initialEx - ob.mx() };
                }
            }
        }

        return new int[] { newX, initialEx - newX };
    }

    /**
     * Compute snapping for resizing from the bottom edge.
     */
    public int snapResizeBottom(int newY, int newH, int newX, int newW, Area viewport, int filmW, int filmH, IPlaceable2D active, List<IPlaceable2D> others)
    {
        int by = newY + newH;

        if (this.snapToEdges)
        {
            int pad = SAFE_PADDING;

            if (Math.abs(by - viewport.ey()) <= SNAP_DISTANCE)
            {
                this.activeGuides.add(SnapGuide2D.edgeHorizontal(viewport.ey(), viewport.x, viewport.ex()));
                return viewport.ey() - newY;
            }
            else if (Math.abs(by - (viewport.ey() - pad)) <= SNAP_DISTANCE)
            {
                this.activeGuides.add(SnapGuide2D.edgeHorizontal(viewport.ey() - pad, viewport.x, viewport.ex()));
                return (viewport.ey() - pad) - newY;
            }
        }

        if (this.snapToMiddle)
        {
            int vmcy = viewport.my();

            if (Math.abs(by - vmcy) <= SNAP_DISTANCE)
            {
                this.activeGuides.add(SnapGuide2D.centerHorizontal(vmcy, viewport.x, viewport.ex()));
                return vmcy - newY;
            }
        }

        if (this.snapToThirds)
        {
            int t1y = viewport.y + viewport.h / 3;
            int t2y = viewport.y + viewport.h - viewport.h / 3;

            if (Math.abs(by - t1y) <= SNAP_DISTANCE)
            {
                this.activeGuides.add(SnapGuide2D.thirdsHorizontal(t1y, viewport.x, viewport.ex()));
                return t1y - newY;
            }
            else if (Math.abs(by - t2y) <= SNAP_DISTANCE)
            {
                this.activeGuides.add(SnapGuide2D.thirdsHorizontal(t2y, viewport.x, viewport.ex()));
                return t2y - newY;
            }
        }

        if (this.smartSnap && others != null)
        {
            for (IPlaceable2D other : others)
            {
                Area ob = other.getScreenBounds(viewport, filmW, filmH);

                if (Math.abs(by - ob.y) <= SNAP_DISTANCE)
                {
                    this.activeGuides.add(SnapGuide2D.smartHorizontal(ob.y, Math.min(newX, ob.x), Math.max(newX + newW, ob.ex())));
                    return ob.y - newY;
                }
                else if (Math.abs(by - ob.ey()) <= SNAP_DISTANCE)
                {
                    this.activeGuides.add(SnapGuide2D.smartHorizontal(ob.ey(), Math.min(newX, ob.x), Math.max(newX + newW, ob.ex())));
                    return ob.ey() - newY;
                }
                else if (Math.abs(by - ob.my()) <= SNAP_DISTANCE)
                {
                    this.activeGuides.add(SnapGuide2D.smartHorizontal(ob.my(), Math.min(newX, ob.x), Math.max(newX + newW, ob.ex())));
                    return ob.my() - newY;
                }
            }
        }

        return newH;
    }

    /**
     * Compute snapping for resizing from the top edge.
     * Returns [newY, newH].
     */
    public int[] snapResizeTop(int newX, int newY, int newW, int initialEy, Area viewport, int filmW, int filmH, IPlaceable2D active, List<IPlaceable2D> others)
    {
        int ty = newY;

        if (this.snapToEdges)
        {
            int pad = SAFE_PADDING;

            if (Math.abs(ty - viewport.y) <= SNAP_DISTANCE)
            {
                this.activeGuides.add(SnapGuide2D.edgeHorizontal(viewport.y, viewport.x, viewport.ex()));
                return new int[] { viewport.y, initialEy - viewport.y };
            }
            else if (Math.abs(ty - (viewport.y + pad)) <= SNAP_DISTANCE)
            {
                this.activeGuides.add(SnapGuide2D.edgeHorizontal(viewport.y + pad, viewport.x, viewport.ex()));
                return new int[] { viewport.y + pad, initialEy - (viewport.y + pad) };
            }
        }

        if (this.snapToMiddle)
        {
            int vmcy = viewport.my();

            if (Math.abs(ty - vmcy) <= SNAP_DISTANCE)
            {
                this.activeGuides.add(SnapGuide2D.centerHorizontal(vmcy, viewport.x, viewport.ex()));
                return new int[] { vmcy, initialEy - vmcy };
            }
        }

        if (this.snapToThirds)
        {
            int t1y = viewport.y + viewport.h / 3;
            int t2y = viewport.y + viewport.h - viewport.h / 3;

            if (Math.abs(ty - t1y) <= SNAP_DISTANCE)
            {
                this.activeGuides.add(SnapGuide2D.thirdsHorizontal(t1y, viewport.x, viewport.ex()));
                return new int[] { t1y, initialEy - t1y };
            }
            else if (Math.abs(ty - t2y) <= SNAP_DISTANCE)
            {
                this.activeGuides.add(SnapGuide2D.thirdsHorizontal(t2y, viewport.x, viewport.ex()));
                return new int[] { t2y, initialEy - t2y };
            }
        }

        if (this.smartSnap && others != null)
        {
            for (IPlaceable2D other : others)
            {
                Area ob = other.getScreenBounds(viewport, filmW, filmH);

                if (Math.abs(ty - ob.y) <= SNAP_DISTANCE)
                {
                    this.activeGuides.add(SnapGuide2D.smartHorizontal(ob.y, Math.min(newX, ob.x), Math.max(newX + newW, ob.ex())));
                    return new int[] { ob.y, initialEy - ob.y };
                }
                else if (Math.abs(ty - ob.ey()) <= SNAP_DISTANCE)
                {
                    this.activeGuides.add(SnapGuide2D.smartHorizontal(ob.ey(), Math.min(newX, ob.x), Math.max(newX + newW, ob.ex())));
                    return new int[] { ob.ey(), initialEy - ob.ey() };
                }
                else if (Math.abs(ty - ob.my()) <= SNAP_DISTANCE)
                {
                    this.activeGuides.add(SnapGuide2D.smartHorizontal(ob.my(), Math.min(newX, ob.x), Math.max(newX + newW, ob.ex())));
                    return new int[] { ob.my(), initialEy - ob.my() };
                }
            }
        }

        return new int[] { newY, initialEy - newY };
    }
}
