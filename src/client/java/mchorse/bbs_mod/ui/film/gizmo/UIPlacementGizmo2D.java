package mchorse.bbs_mod.ui.film.gizmo;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.clips.misc.IImageOverlayClip;
import mchorse.bbs_mod.camera.clips.misc.VideoClip;
import mchorse.bbs_mod.graphics.window.Cursors;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.UISubtitleRenderer;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.gizmo2d.Gizmo2DHandle;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;

/**
 * 2D Placement Gizmo controller and overlay renderer for Film Preview.
 * Orchestrates selection / hit-test, 8 sizing handles, and dragging; snapping and
 * context menus live in dedicated collaborators.
 */
public class UIPlacementGizmo2D
{
    public static final int HANDLE_SIZE = 6;
    public static final int HANDLE_PAD = 3;

    private final UIFilmPanel panel;
    public final PlacementGizmo2DSnapEngine snapEngine = new PlacementGizmo2DSnapEngine();

    private Gizmo2DHandle activeHandle = Gizmo2DHandle.NONE;
    private boolean dragging;
    private int initialMouseX;
    private int initialMouseY;
    private final Area initialBounds = new Area();

    private float initialScale;
    private float initialScaleX;
    private float initialScaleY;
    private float initialAnchorScreenX;
    private float initialAnchorScreenY;
    private float initialDistance;
    private float initialDistX;
    private float initialDistY;

    public UIPlacementGizmo2D(UIFilmPanel panel)
    {
        this.panel = panel;
    }

    public PlacementGizmo2DSnapEngine getSnapEngine()
    {
        return this.snapEngine;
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

        if (clip != null && clip.locked.get())
        {
            return null;
        }

        if (clip instanceof IImageOverlayClip overlayClip && !VideoClip.isEditorReference(clip))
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
            if (clip != activeSource && !clip.locked.get() && clip.isInside(cursor))
            {
                if (clip instanceof IImageOverlayClip overlayClip && !VideoClip.isEditorReference(clip))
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
            if (clip.locked.get())
            {
                continue;
            }

            if (active != null && clip == active.getSource())
            {
                placeables.add(active);
                activeFound = true;
            }
            else if (clip.isInside(cursor))
            {
                if (clip instanceof IImageOverlayClip overlayClip && !VideoClip.isEditorReference(clip))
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
        if (this.panel.isFlying() || this.panel.getPanelIndex() == 1 || !BBSSettings.editorScreenClipGizmo.get())
        {
            return false;
        }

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
            this.snapEngine.clearGuides();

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
        if (this.panel.isFlying() || this.panel.getPanelIndex() == 1 || !BBSSettings.editorScreenClipGizmo.get())
        {
            this.mouseReleased(context);

            return;
        }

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
            this.snapEngine.renderGuides(context.batcher);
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

        this.snapEngine.clearGuides();

        if (this.activeHandle == Gizmo2DHandle.MOVE)
        {
            int newX = this.initialBounds.x + rawDeltaX;
            int newY = this.initialBounds.y + rawDeltaY;
            int w = this.initialBounds.w;
            int h = this.initialBounds.h;

            List<IPlaceable2D> others = this.getOtherPlaceables(active);
            int[] snapped = this.snapEngine.snapMove(newX, newY, w, h, viewport, filmW, filmH, active, others);

            active.setScreenPos(snapped[0], snapped[1], viewport, filmW, filmH);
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

            List<IPlaceable2D> others = this.getOtherPlaceables(active);

            if (fromRight)
            {
                newW = this.snapEngine.snapResizeRight(newX, newW, newY, newH, viewport, filmW, filmH, active, others);
            }
            else if (fromLeft)
            {
                int[] snapped = this.snapEngine.snapResizeLeft(newX, newY, newH, this.initialBounds.ex(), viewport, filmW, filmH, active, others);
                newX = snapped[0];
                newW = snapped[1];
            }

            if (fromBottom)
            {
                newH = this.snapEngine.snapResizeBottom(newY, newH, newX, newW, viewport, filmW, filmH, active, others);
            }
            else if (fromTop)
            {
                int[] snapped = this.snapEngine.snapResizeTop(newX, newY, newW, this.initialBounds.ey(), viewport, filmW, filmH, active, others);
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

    /**
     * Opens right-click context menu organized with cascading submenus.
     */
    public void openContextMenu(UIContext context, IPlaceable2D placeable)
    {
        this.openContextMenu(context, placeable, null);
    }

    public void openContextMenu(UIContext context, IPlaceable2D placeable, List<IPlaceable2D> overlapping)
    {
        UIPlacementGizmo2DContextMenu.open(context, placeable, this.snapEngine, overlapping, this::selectPlaceableClip);
    }
}
