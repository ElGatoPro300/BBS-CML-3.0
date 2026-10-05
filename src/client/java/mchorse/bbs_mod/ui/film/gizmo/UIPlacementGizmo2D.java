package mchorse.bbs_mod.ui.film.gizmo;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.clips.misc.IImageOverlayClip;
import mchorse.bbs_mod.camera.clips.misc.SubtitleClip;
import mchorse.bbs_mod.graphics.window.Cursors;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.UISubtitleRenderer;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIDropdown;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.context.ContextAction;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.gizmo2d.Gizmo2DHandle;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 2D Placement Gizmo controller and overlay renderer for Film Preview.
 * Supports 8 sizing handles, auto-snap to middle, smart snap against other active
 * placeables, and right-click context menu with cascading submenus.
 */
public class UIPlacementGizmo2D
{
    public static final int SNAP_DISTANCE = 6;
    public static final int HANDLE_SIZE = 6;
    public static final int HANDLE_PAD = 3;

    private final UIFilmPanel panel;

    private Gizmo2DHandle activeHandle = Gizmo2DHandle.NONE;
    private boolean dragging;
    private int initialMouseX;
    private int initialMouseY;
    private final Area initialBounds = new Area();
    private final List<SnapGuide2D> activeGuides = new ArrayList<>();

    private float initialScale;
    private float initialScaleX;
    private float initialScaleY;
    private float initialAnchorScreenX;
    private float initialAnchorScreenY;
    private float initialDistance;
    private float initialDistX;
    private float initialDistY;

    public boolean snapToMiddle = true;
    public boolean snapToThirds = true;
    public boolean snapToEdges = true;
    public boolean smartSnap = true;

    public UIPlacementGizmo2D(UIFilmPanel panel)
    {
        this.panel = panel;
    }

    /**
     * Resolves currently active placeable element (SubtitleClip, ImageClip, VideoClip).
     */
    public IPlaceable2D getActivePlaceable()
    {
        if (this.panel == null || this.panel.cameraEditor == null)
        {
            return null;
        }

        Clip clip = this.panel.cameraEditor.getClip();

        if (clip instanceof SubtitleClip subtitleClip)
        {
            return new SubtitlePlaceable(subtitleClip, this.panel);
        }
        else if (clip instanceof IImageOverlayClip overlayClip)
        {
            return new ImageOverlayPlaceable(overlayClip, this.panel);
        }

        return null;
    }

    /**
     * Returns other active placeables on the current tick for smart snapping and click picking.
     */
    public List<IPlaceable2D> getOtherPlaceables(IPlaceable2D active)
    {
        List<IPlaceable2D> others = new ArrayList<>();

        if (this.panel == null || this.panel.getData() == null)
        {
            return others;
        }

        int cursor = this.panel.getCursor();
        Object activeSource = active == null ? null : active.getSource();

        for (Clip clip : this.panel.getData().camera.get())
        {
            if (clip != activeSource && clip.isInside(cursor))
            {
                if (clip instanceof SubtitleClip subtitleClip)
                {
                    others.add(new SubtitlePlaceable(subtitleClip, this.panel));
                }
                else if (clip instanceof IImageOverlayClip overlayClip)
                {
                    others.add(new ImageOverlayPlaceable(overlayClip, this.panel));
                }
            }
        }

        return others;
    }

    /**
     * Returns all active placeables on the current tick (including active placeable).
     */
    public List<IPlaceable2D> getAllPlaceables()
    {
        List<IPlaceable2D> placeables = new ArrayList<>();

        if (this.panel == null || this.panel.getData() == null)
        {
            return placeables;
        }

        int cursor = this.panel.getCursor();
        IPlaceable2D active = this.getActivePlaceable();
        boolean activeFound = false;

        for (Clip clip : this.panel.getData().camera.get())
        {
            if (active != null && clip == active.getSource())
            {
                placeables.add(active);
                activeFound = true;
            }
            else if (clip.isInside(cursor))
            {
                if (clip instanceof SubtitleClip subtitleClip)
                {
                    placeables.add(new SubtitlePlaceable(subtitleClip, this.panel));
                }
                else if (clip instanceof IImageOverlayClip overlayClip)
                {
                    placeables.add(new ImageOverlayPlaceable(overlayClip, this.panel));
                }
            }
        }

        if (active != null && !activeFound)
        {
            placeables.add(active);
        }

        return placeables;
    }

    private void selectPlaceableClip(IPlaceable2D placeable)
    {
        if (this.panel == null || placeable == null)
        {
            return;
        }

        Object source = placeable.getSource();

        if (source instanceof Clip clip && this.panel.cameraEditor != null)
        {
            this.panel.showPanel(this.panel.cameraEditor);
            this.panel.cameraEditor.clips.pickClip(clip);
        }
    }

    /**
     * Sorts placeables in descending render order (top-most layer on top).
     */
    public void sortTopMostFirst(List<IPlaceable2D> placeables)
    {
        placeables.sort((a, b) ->
        {
            int layerCompare = Integer.compare(b.getLayer(), a.getLayer());

            if (layerCompare != 0)
            {
                return layerCompare;
            }

            return Integer.compare(b.getRenderOrder(), a.getRenderOrder());
        });
    }

    /**
     * Calculate screen-space bounding area for a specific sizing handle.
     */
    public Area getHandleArea(Gizmo2DHandle handle, Area bounds)
    {
        int hx = bounds.x;
        int hy = bounds.y;

        switch (handle)
        {
            case NORTH_WEST:
                hx = bounds.x;
                hy = bounds.y;
                break;
            case NORTH:
                hx = bounds.mx();
                hy = bounds.y;
                break;
            case NORTH_EAST:
                hx = bounds.ex();
                hy = bounds.y;
                break;
            case EAST:
                hx = bounds.ex();
                hy = bounds.my();
                break;
            case SOUTH_EAST:
                hx = bounds.ex();
                hy = bounds.ey();
                break;
            case SOUTH:
                hx = bounds.mx();
                hy = bounds.ey();
                break;
            case SOUTH_WEST:
                hx = bounds.x;
                hy = bounds.ey();
                break;
            case WEST:
                hx = bounds.x;
                hy = bounds.my();
                break;
            default:
                break;
        }

        int size = HANDLE_SIZE + HANDLE_PAD * 2;

        return new Area(hx - size / 2, hy - size / 2, size, size);
    }

    /**
     * Handle mouse click event inside the film preview viewport.
     */
    public boolean mouseClicked(UIContext context, Area viewport)
    {
        int filmW = UISubtitleRenderer.getCanvasWidth();
        int filmH = UISubtitleRenderer.getCanvasHeight();
        IPlaceable2D active = this.getActivePlaceable();

        if (context.mouseButton == 0)
        {
            /* Left click: check active handles or bounds */
            if (active != null)
            {
                Area bounds = active.getScreenBounds(viewport, filmW, filmH);

                if (bounds.w > 0 && bounds.h > 0)
                {
                    /* Check 8 resize handles first */
                    Gizmo2DHandle[] handles = new Gizmo2DHandle[] {
                        Gizmo2DHandle.NORTH_WEST, Gizmo2DHandle.NORTH, Gizmo2DHandle.NORTH_EAST,
                        Gizmo2DHandle.EAST, Gizmo2DHandle.SOUTH_EAST, Gizmo2DHandle.SOUTH,
                        Gizmo2DHandle.SOUTH_WEST, Gizmo2DHandle.WEST
                    };

                    for (Gizmo2DHandle h : handles)
                    {
                        if (this.getHandleArea(h, bounds).isInside(context))
                        {
                            this.activeHandle = h;
                            this.dragging = true;
                            this.initialMouseX = context.mouseX;
                            this.initialMouseY = context.mouseY;
                            this.initialBounds.copy(bounds);
                            this.initialScale = active.getScale();
                            this.initialScaleX = active.getScaleX();
                            this.initialScaleY = active.getScaleY();

                            float ax = active.getAnchorX();
                            float ay = active.getAnchorY();
                            this.initialAnchorScreenX = bounds.x + bounds.w * ax;
                            this.initialAnchorScreenY = bounds.y + bounds.h * ay;
                            this.initialDistance = (float) Math.hypot(context.mouseX - this.initialAnchorScreenX, context.mouseY - this.initialAnchorScreenY);

                            if (this.initialDistance < 4F)
                            {
                                this.initialDistance = 4F;
                            }

                            this.initialDistX = Math.max(4F, Math.abs(context.mouseX - this.initialAnchorScreenX));
                            this.initialDistY = Math.max(4F, Math.abs(context.mouseY - this.initialAnchorScreenY));

                            return true;
                        }
                    }

                }
            }

            /* Collect all placeables under the cursor and sort top-most layer first */
            List<IPlaceable2D> all = this.getAllPlaceables();
            List<IPlaceable2D> candidates = new ArrayList<>();

            for (IPlaceable2D p : all)
            {
                Area pb = p.getScreenBounds(viewport, filmW, filmH);

                if (pb.isInside(context))
                {
                    candidates.add(p);
                }
            }

            this.sortTopMostFirst(candidates);

            if (!candidates.isEmpty())
            {
                IPlaceable2D target = candidates.get(0);
                Object activeSource = active == null ? null : active.getSource();

                /* Alt+click cycles to the next overlapping clip underneath */
                if (candidates.size() > 1 && activeSource != null && activeSource == target.getSource() && Window.isAltPressed())
                {
                    target = candidates.get(1);
                }

                if (activeSource == null || activeSource != target.getSource())
                {
                    this.selectPlaceableClip(target);
                }

                Area bounds = target.getScreenBounds(viewport, filmW, filmH);

                this.activeHandle = Gizmo2DHandle.MOVE;
                this.dragging = true;
                this.initialMouseX = context.mouseX;
                this.initialMouseY = context.mouseY;
                this.initialBounds.copy(bounds);

                return true;
            }
        }
        else if (context.mouseButton == 1)
        {
            /* Right click: open cascading context menu on top-most candidate */
            List<IPlaceable2D> all = this.getAllPlaceables();
            List<IPlaceable2D> candidates = new ArrayList<>();

            for (IPlaceable2D p : all)
            {
                Area pb = p.getScreenBounds(viewport, filmW, filmH);

                if (pb.isInside(context))
                {
                    candidates.add(p);
                }
            }

            this.sortTopMostFirst(candidates);

            if (!candidates.isEmpty())
            {
                IPlaceable2D target = candidates.get(0);
                Object activeSource = active == null ? null : active.getSource();

                if (activeSource == null || activeSource != target.getSource())
                {
                    this.selectPlaceableClip(target);
                }

                this.openContextMenu(context, target, candidates);

                return true;
            }
        }

        return false;
    }

    /**
     * Handle mouse release event.
     */
    public boolean mouseReleased(UIContext context)
    {
        if (this.dragging)
        {
            this.dragging = false;
            this.activeHandle = Gizmo2DHandle.NONE;
            this.activeGuides.clear();

            if (this.panel != null && this.panel.cameraEditor != null)
            {
                this.panel.cameraEditor.markLastUndoNoMerging();
            }

            return true;
        }

        return false;
    }

    /**
     * Render gizmo box, handles, snap guides, and handle cursor hovering.
     */
    public void render(UIContext context, Area viewport)
    {
        int filmW = UISubtitleRenderer.getCanvasWidth();
        int filmH = UISubtitleRenderer.getCanvasHeight();
        IPlaceable2D active = this.getActivePlaceable();

        if (this.dragging && active != null)
        {
            this.handleDrag(context, active, viewport, filmW, filmH);
        }

        if (active != null)
        {
            Area bounds = active.getScreenBounds(viewport, filmW, filmH);

            if (bounds.w > 0 && bounds.h > 0)
            {
                this.renderActiveGizmo(context, active, bounds, viewport);
            }
        }

        /* Render subtle outline on hovered other placeables */
        if (!this.dragging && context.contextMenu == null && viewport.isInside(context))
        {
            List<IPlaceable2D> others = this.getOtherPlaceables(active);

            for (IPlaceable2D other : others)
            {
                Area otherBounds = other.getScreenBounds(viewport, filmW, filmH);

                if (otherBounds.isInside(context))
                {
                    context.batcher.outline(otherBounds.x, otherBounds.y, otherBounds.ex(), otherBounds.ey(), Colors.A50 | 0x888888);
                    context.setCursor(Cursors.Cursor.HAND);

                    String otherId = other.getIdentifier();

                    if (otherId != null && !otherId.isEmpty())
                    {
                        String tagText = otherId;
                        int otherLayer = other.getLayer();

                        if (otherLayer > 0)
                        {
                            tagText += " (L" + otherLayer + ")";
                        }

                        int tagW = context.batcher.getFont().getWidth(tagText) + 6;
                        int tagH = 12;
                        int tagX = otherBounds.x;
                        int tagY = otherBounds.y - tagH - 1;

                        if (tagY < 2)
                        {
                            tagY = otherBounds.y + 1;
                        }

                        context.batcher.box(tagX, tagY, tagX + tagW, tagY + tagH, Colors.A75);
                        context.batcher.outline(tagX, tagY, tagX + tagW, tagY + tagH, Colors.A75 | 0x888888);
                        context.batcher.text(tagText, tagX + 3, tagY + 2, Colors.WHITE);
                    }
                }
            }
        }

        /* Render snap guide lines */
        if (this.dragging)
        {
            for (SnapGuide2D guide : this.activeGuides)
            {
                guide.render(context.batcher);
            }
        }
    }

    private void renderActiveGizmo(UIContext context, IPlaceable2D active, Area bounds, Area viewport)
    {
        int primaryColor = BBSSettings.primaryColor.get();
        int outlineColor = Colors.A100 | primaryColor;
        int fillColor = Colors.setA(primaryColor, 0.08F);

        /* Selection box */
        context.batcher.box(bounds.x, bounds.y, bounds.ex(), bounds.ey(), fillColor);
        context.batcher.outline(bounds.x, bounds.y, bounds.ex(), bounds.ey(), outlineColor);

        /* ID Badge above selection box */
        String identifier = active.getIdentifier();

        if (identifier != null && !identifier.isEmpty())
        {
            String badgeText = "ID: " + identifier;
            int layer = active.getLayer();

            if (layer > 0)
            {
                badgeText += " (L" + layer + ")";
            }

            int textW = context.batcher.getFont().getWidth(badgeText);
            int badgeW = textW + 8;
            int badgeH = 14;
            int badgeX = bounds.x;
            int badgeY = bounds.y - badgeH - 2;

            if (badgeY < 2)
            {
                badgeY = bounds.y + 2;
            }

            context.batcher.box(badgeX, badgeY, badgeX + badgeW, badgeY + badgeH, Colors.A75);
            context.batcher.outline(badgeX, badgeY, badgeX + badgeW, badgeY + badgeH, outlineColor);
            context.batcher.text(badgeText, badgeX + 4, badgeY + 3, Colors.WHITE);
        }

        /* Anchor crosshair indicator */
        float ax = active.getAnchorX();
        float ay = active.getAnchorY();
        int anchorX = (int) (bounds.x + bounds.w * ax);
        int anchorY = (int) (bounds.y + bounds.h * ay);

        context.batcher.box(anchorX - 3, anchorY, anchorX + 4, anchorY + 1, Colors.WHITE);
        context.batcher.box(anchorX, anchorY - 3, anchorX + 1, anchorY + 4, Colors.WHITE);

        /* 8 handles */
        Gizmo2DHandle[] handles = new Gizmo2DHandle[] {
            Gizmo2DHandle.NORTH_WEST, Gizmo2DHandle.NORTH, Gizmo2DHandle.NORTH_EAST,
            Gizmo2DHandle.EAST, Gizmo2DHandle.SOUTH_EAST, Gizmo2DHandle.SOUTH,
            Gizmo2DHandle.SOUTH_WEST, Gizmo2DHandle.WEST
        };

        boolean handleHovered = false;

        for (Gizmo2DHandle h : handles)
        {
            Area hArea = this.getHandleArea(h, bounds);
            int hx = hArea.mx();
            int hy = hArea.my();

            context.batcher.box(hx - 3, hy - 3, hx + 3, hy + 3, Colors.WHITE);
            context.batcher.box(hx - 2, hy - 2, hx + 2, hy + 2, outlineColor);

            if (!this.dragging && context.contextMenu == null && viewport.isInside(context) && hArea.isInside(context))
            {
                context.setCursor(h.cursor);
                handleHovered = true;
            }
        }

        if (!this.dragging && !handleHovered && context.contextMenu == null && viewport.isInside(context) && bounds.isInside(context))
        {
            context.setCursor(Cursors.Cursor.HAND);
        }
    }

    private void handleDrag(UIContext context, IPlaceable2D active, Area viewport, int filmW, int filmH)
    {
        int rawDeltaX = context.mouseX - this.initialMouseX;
        int rawDeltaY = context.mouseY - this.initialMouseY;

        this.activeGuides.clear();

        if (this.activeHandle == Gizmo2DHandle.MOVE)
        {
            int newX = this.initialBounds.x + rawDeltaX;
            int newY = this.initialBounds.y + rawDeltaY;
            int w = this.initialBounds.w;
            int h = this.initialBounds.h;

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

            /* Viewport Edges & Corners snapping (flush 0px and 10px safe margin) */
            if (this.snapToEdges)
            {
                int pad = 10;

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
            if (this.smartSnap)
            {
                List<IPlaceable2D> others = this.getOtherPlaceables(active);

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

            active.setScreenPos(newX, newY, viewport, filmW, filmH);
        }
        else if (this.activeHandle.isResize())
        {
            int newX = this.initialBounds.x;
            int newY = this.initialBounds.y;
            int newW = this.initialBounds.w;
            int newH = this.initialBounds.h;

            boolean fromRight = false;
            boolean fromLeft = false;
            boolean fromBottom = false;
            boolean fromTop = false;

            switch (this.activeHandle)
            {
                case EAST:
                    fromRight = true;
                    newW = Math.max(10, this.initialBounds.w + rawDeltaX);
                    break;
                case WEST:
                    fromLeft = true;
                    newW = Math.max(10, this.initialBounds.w - rawDeltaX);
                    newX = this.initialBounds.ex() - newW;
                    break;
                case SOUTH:
                    fromBottom = true;
                    newH = Math.max(10, this.initialBounds.h + rawDeltaY);
                    break;
                case NORTH:
                    fromTop = true;
                    newH = Math.max(10, this.initialBounds.h - rawDeltaY);
                    newY = this.initialBounds.ey() - newH;
                    break;
                case SOUTH_EAST:
                    fromRight = true;
                    fromBottom = true;
                    newW = Math.max(10, this.initialBounds.w + rawDeltaX);
                    newH = Math.max(10, this.initialBounds.h + rawDeltaY);
                    break;
                case SOUTH_WEST:
                    fromLeft = true;
                    fromBottom = true;
                    newW = Math.max(10, this.initialBounds.w - rawDeltaX);
                    newX = this.initialBounds.ex() - newW;
                    newH = Math.max(10, this.initialBounds.h + rawDeltaY);
                    break;
                case NORTH_EAST:
                    fromRight = true;
                    fromTop = true;
                    newW = Math.max(10, this.initialBounds.w + rawDeltaX);
                    newH = Math.max(10, this.initialBounds.h - rawDeltaY);
                    newY = this.initialBounds.ey() - newH;
                    break;
                case NORTH_WEST:
                    fromLeft = true;
                    fromTop = true;
                    newW = Math.max(10, this.initialBounds.w - rawDeltaX);
                    newX = this.initialBounds.ex() - newW;
                    newH = Math.max(10, this.initialBounds.h - rawDeltaY);
                    newY = this.initialBounds.ey() - newH;
                    break;
                default:
                    break;
            }

            if (fromRight)
            {
                newW = this.snapResizeRight(newX, newW, newY, newH, viewport, filmW, filmH, active);
            }
            else if (fromLeft)
            {
                int[] snapped = this.snapResizeLeft(newX, newY, newH, viewport, filmW, filmH, active);
                newX = snapped[0];
                newW = snapped[1];
            }

            if (fromBottom)
            {
                newH = this.snapResizeBottom(newY, newH, newX, newW, viewport, filmW, filmH, active);
            }
            else if (fromTop)
            {
                int[] snapped = this.snapResizeTop(newX, newY, newW, viewport, filmW, filmH, active);
                newY = snapped[0];
                newH = snapped[1];
            }

            boolean ctrlDown = Window.isCtrlPressed();

            if (ctrlDown)
            {
                double origRatio = active.getOriginalAspectRatio();

                if (origRatio <= 0D)
                {
                    origRatio = (double) this.initialBounds.w / (double) this.initialBounds.h;
                }

                if (origRatio > 0D)
                {
                    if ((fromRight || fromLeft) && !(fromTop || fromBottom))
                    {
                        newH = Math.max(10, (int) Math.round(newW / origRatio));
                        newY = this.initialBounds.y + (this.initialBounds.h - newH) / 2;
                    }
                    else if ((fromTop || fromBottom) && !(fromRight || fromLeft))
                    {
                        newW = Math.max(10, (int) Math.round(newH * origRatio));
                        newX = this.initialBounds.x + (this.initialBounds.w - newW) / 2;
                    }
                    else
                    {
                        if (Math.abs(newW - this.initialBounds.w) >= Math.abs((newH - this.initialBounds.h) * origRatio))
                        {
                            newH = Math.max(10, (int) Math.round(newW / origRatio));
                        }
                        else
                        {
                            newW = Math.max(10, (int) Math.round(newH * origRatio));
                        }

                        if (fromLeft)
                        {
                            newX = this.initialBounds.ex() - newW;
                        }

                        if (fromTop)
                        {
                            newY = this.initialBounds.ey() - newH;
                        }
                    }
                }
            }

            active.setScreenBounds(newX, newY, newW, newH, viewport, filmW, filmH);
        }
    }

    private int snapResizeRight(int newX, int newW, int newY, int newH, Area viewport, int filmW, int filmH, IPlaceable2D active)
    {
        int rx = newX + newW;

        if (this.snapToEdges)
        {
            int pad = 10;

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

        if (this.smartSnap)
        {
            List<IPlaceable2D> others = this.getOtherPlaceables(active);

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

    private int[] snapResizeLeft(int newX, int newY, int newH, Area viewport, int filmW, int filmH, IPlaceable2D active)
    {
        int initialEx = this.initialBounds.ex();
        int lx = newX;

        if (this.snapToEdges)
        {
            int pad = 10;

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

        if (this.smartSnap)
        {
            List<IPlaceable2D> others = this.getOtherPlaceables(active);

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

    private int snapResizeBottom(int newY, int newH, int newX, int newW, Area viewport, int filmW, int filmH, IPlaceable2D active)
    {
        int by = newY + newH;

        if (this.snapToEdges)
        {
            int pad = 10;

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

        if (this.smartSnap)
        {
            List<IPlaceable2D> others = this.getOtherPlaceables(active);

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

    private int[] snapResizeTop(int newX, int newY, int newW, Area viewport, int filmW, int filmH, IPlaceable2D active)
    {
        int initialEy = this.initialBounds.ey();
        int ty = newY;

        if (this.snapToEdges)
        {
            int pad = 10;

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

        if (this.smartSnap)
        {
            List<IPlaceable2D> others = this.getOtherPlaceables(active);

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

    /**
     * Opens right-click context menu organized with cascading submenus.
     */
    public void openContextMenu(UIContext context, IPlaceable2D placeable)
    {
        this.openContextMenu(context, placeable, null);
    }

    public void openContextMenu(UIContext context, IPlaceable2D placeable, List<IPlaceable2D> overlapping)
    {
        Area mouseArea = new Area(context.mouseX, context.mouseY, 0, 0);
        UIDropdown.UIDropdownList rootList = new UIDropdown.UIDropdownList(mouseArea, true);
        ContextMenuManager manager = new ContextMenuManager().custom(rootList);

        /* Submenu 0: Select Layer / Clip (when overlapping) */
        if (overlapping != null && overlapping.size() > 1)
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

                    sub.action(icon, IKey.raw(finalLabel), () -> this.selectPlaceableClip(item));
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
            Icon midIcon = this.snapToMiddle ? Icons.CHECKMARK : Icons.NONE;
            sub.action(midIcon, UIKeys.GIZMO_SNAP_MIDDLE, () -> this.snapToMiddle = !this.snapToMiddle);

            Icon thirdsIcon = this.snapToThirds ? Icons.CHECKMARK : Icons.NONE;
            sub.action(thirdsIcon, UIKeys.GIZMO_SNAP_THIRDS, () -> this.snapToThirds = !this.snapToThirds);

            Icon edgeIcon = this.snapToEdges ? Icons.CHECKMARK : Icons.NONE;
            sub.action(edgeIcon, UIKeys.GIZMO_SNAP_EDGES, () -> this.snapToEdges = !this.snapToEdges);

            Icon smartIcon = this.smartSnap ? Icons.CHECKMARK : Icons.NONE;
            sub.action(smartIcon, UIKeys.GIZMO_SNAP_SMART, () -> this.smartSnap = !this.smartSnap);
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
