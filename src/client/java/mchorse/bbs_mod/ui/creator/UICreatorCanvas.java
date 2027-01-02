package mchorse.bbs_mod.ui.creator;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.platform.GuiMatrices;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.MathUtils;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * UICreatorCanvas — Visual viewport for the UI Creator.
 *
 * <p>Handles pan and zoom transforms, pixel rulers, aspect ratio framing,
 * grid alignment, context menus, and event routing to children and gizmo.</p>
 */
public class UICreatorCanvas extends UIElement
{
    public static class ScreenRatioPreset
    {
        public final IKey label;
        public final int width;
        public final int height;

        public ScreenRatioPreset(IKey label, int width, int height)
        {
            this.label = label;
            this.width = width;
            this.height = height;
        }
    }

    public static final ScreenRatioPreset[] RATIO_PRESETS = new ScreenRatioPreset[] {
        new ScreenRatioPreset(UIKeys.UI_CREATOR_FREEFORM_FIT_CANVAS, 0, 0),
        new ScreenRatioPreset(IKey.constant("1920\u00D71080 (16:9 FHD)"), 1920, 1080),
        new ScreenRatioPreset(IKey.constant("1280\u00D7720 (16:9 720p)"), 1280, 720),
        new ScreenRatioPreset(IKey.constant("1024\u00D7768 (4:3)"), 1024, 768),
        new ScreenRatioPreset(UIKeys.UI_CREATOR_ULTRAWIDE.format("2560\u00D71080"), 2560, 1080),
        new ScreenRatioPreset(UIKeys.UI_CREATOR_MOBILE.format("1080\u00D71920"), 1080, 1920)
    };

    public final UIElement content;
    public final UICreatorGizmo gizmo;

    public float zoom = 1F;
    public float panX = 0F;
    public float panY = 0F;
    public boolean panning = false;
    private int lastMouseX;
    private int lastMouseY;

    public boolean panMode = false;
    public int ratioIndex = 0;
    public int gridSize = 5;
    public boolean showGrid = true;
    public boolean showRulers = true;

    private UIElement selectedElement;
    private final Set<UIElement> multiSelection = new LinkedHashSet<>();
    private Consumer<UIElement> onSelectionChanged;
    private Consumer<UIElement> onElementSpawned;
    private Runnable onSceneModified;

    public UICreatorCanvas()
    {
        super();

        this.culled = false;

        this.content = new UIElement();
        this.content.relative(this);
        this.content.culled = false;
        this.add(this.content);

        this.gizmo = new UICreatorGizmo(this.content);
        this.gizmo.setGridSize(this.gridSize);
    }

    public void setOnSelectionChanged(Consumer<UIElement> onSelectionChanged)
    {
        this.onSelectionChanged = onSelectionChanged;
    }

    public void setOnElementSpawned(Consumer<UIElement> onElementSpawned)
    {
        this.onElementSpawned = onElementSpawned;
    }

    public void setOnSceneModified(Runnable onSceneModified)
    {
        this.onSceneModified = onSceneModified;
    }

    public void setPanMode(boolean panMode)
    {
        this.panMode = panMode;
    }

    public boolean isPanMode()
    {
        return this.panMode;
    }

    public UIElement getSelectedElement()
    {
        return this.selectedElement;
    }

    public int getRatioIndex()
    {
        return this.ratioIndex;
    }

    public Set<UIElement> getMultiSelection()
    {
        return this.multiSelection;
    }

    public int toLocalX(int screenX)
    {
        float centerX = this.area.mx();

        return Math.round((screenX - centerX - this.panX) / this.zoom + centerX);
    }

    public int toLocalY(int screenY)
    {
        float centerY = this.area.my();

        return Math.round((screenY - centerY - this.panY) / this.zoom + centerY);
    }

    public int toScreenX(int localX)
    {
        float centerX = this.area.mx();

        return Math.round(centerX + this.panX + (localX - centerX) * this.zoom);
    }

    public int toScreenY(int localY)
    {
        float centerY = this.area.my();

        return Math.round(centerY + this.panY + (localY - centerY) * this.zoom);
    }

    public void select(UIElement element)
    {
        this.select(element, false);
    }

    public void select(UIElement element, boolean multi)
    {
        if (multi && element != null)
        {
            if (this.multiSelection.contains(element))
            {
                this.multiSelection.remove(element);

                if (this.selectedElement == element)
                {
                    this.selectedElement = this.multiSelection.isEmpty() ? null : this.multiSelection.iterator().next();
                }
            }
            else
            {
                this.multiSelection.add(element);
                this.selectedElement = element;
            }
        }
        else
        {
            this.selectedElement = element;
            this.multiSelection.clear();

            if (element != null)
            {
                this.multiSelection.add(element);
            }
        }

        this.gizmo.setTarget(this.selectedElement, this.multiSelection);

        if (this.onSelectionChanged != null)
        {
            this.onSelectionChanged.accept(this.selectedElement);
        }
    }

    public void selectAll()
    {
        this.multiSelection.clear();

        for (IUIElement child : this.content.getChildren())
        {
            if (child instanceof UIElement uie && uie.isVisible())
            {
                this.multiSelection.add(uie);
            }
        }

        this.selectedElement = this.multiSelection.isEmpty() ? null : this.multiSelection.iterator().next();
        this.gizmo.setTarget(this.selectedElement, this.multiSelection);

        if (this.onSelectionChanged != null)
        {
            this.onSelectionChanged.accept(this.selectedElement);
        }
    }

    public UIElement getContent()
    {
        return this.content;
    }

    public int getGridSize()
    {
        return this.gridSize;
    }

    public void setGridSize(int gridSize)
    {
        this.gridSize = Math.max(1, gridSize);
        this.gizmo.setGridSize(this.gridSize);
    }

    public void clearCanvas()
    {
        this.notifyModified();
        this.content.removeAll();
        this.select(null);
        this.notifyChanged();
    }

    public void setRatioIndex(int index)
    {
        this.ratioIndex = Math.max(0, Math.min(index, RATIO_PRESETS.length - 1));
        this.resetView();
    }

    public void resetView()
    {
        this.zoom = 1F;
        this.panX = 0F;
        this.panY = 0F;
        this.gizmo.setZoom(1F);
        this.resize();
    }

    public void zoomIn()
    {
        this.setZoom(this.zoom * 1.25F, this.area.mx(), this.area.my());
    }

    public void zoomOut()
    {
        this.setZoom(this.zoom / 1.25F, this.area.mx(), this.area.my());
    }

    public void fitAll()
    {
        List<IUIElement> children = this.content.getChildren();

        if (children.isEmpty())
        {
            this.resetView();

            return;
        }

        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;

        for (IUIElement child : children)
        {
            if (child instanceof UIElement uie && uie.isVisible())
            {
                minX = Math.min(minX, uie.getFlex().x.offset);
                minY = Math.min(minY, uie.getFlex().y.offset);
                maxX = Math.max(maxX, uie.getFlex().x.offset + uie.area.w);
                maxY = Math.max(maxY, uie.getFlex().y.offset + uie.area.h);
            }
        }

        if (minX == Integer.MAX_VALUE)
        {
            this.resetView();

            return;
        }

        int totalW = Math.max(10, maxX - minX);
        int totalH = Math.max(10, maxY - minY);

        float zoomX = (float) (this.area.w - 80) / totalW;
        float zoomY = (float) (this.area.h - 80) / totalH;
        float targetZoom = MathUtils.clamp(Math.min(zoomX, zoomY), 0.25F, 2.5F);

        this.zoom = targetZoom;
        this.gizmo.setZoom(this.zoom);
        this.panX = 0;
        this.panY = 0;
        this.resize();
    }

    @Override
    public void resize()
    {
        super.resize();

        ScreenRatioPreset preset = RATIO_PRESETS[this.ratioIndex];

        if (preset.width > 0 && preset.height > 0)
        {
            float targetAspect = (float) preset.width / (float) preset.height;
            float maxW = this.area.w - 60;
            float maxH = this.area.h - 60;

            float rw = maxW;
            float rh = rw / targetAspect;

            if (rh > maxH)
            {
                rh = maxH;
                rw = rh * targetAspect;
            }

            int w = Math.round(rw);
            int h = Math.round(rh);
            int x = (this.area.w - w) / 2;
            int y = (this.area.h - h) / 2;

            this.content.relative(this).xy(x, y).wh(w, h);
        }
        else
        {
            int padding = 30;
            int baseW = Math.max(100, this.area.w - padding * 2);
            int baseH = Math.max(100, this.area.h - padding * 2);
            int x = (this.area.w - baseW) / 2;
            int y = (this.area.h - baseH) / 2;

            this.content.relative(this).xy(x, y).wh(baseW, baseH);
        }

        this.content.resize();
    }

    @Override
    protected IUIElement childrenMouseClicked(UIContext context)
    {
        return null;
    }

    @Override
    protected IUIElement childrenMouseScrolled(UIContext context)
    {
        return null;
    }

    @Override
    public boolean subMouseScrolled(UIContext context)
    {
        if (this.area.isInside(context))
        {
            float factor = context.mouseWheel > 0 ? 1.15F : 0.85F;
            this.setZoom(this.zoom * factor, context.mouseX, context.mouseY);

            return true;
        }

        return super.subMouseScrolled(context);
    }

    private void setZoom(float targetZoom, int pivotScreenX, int pivotScreenY)
    {
        targetZoom = MathUtils.clamp(targetZoom, 0.15F, 8.0F);

        float centerX = this.area.mx();
        float centerY = this.area.my();

        float canvasPivotX = (pivotScreenX - centerX - this.panX) / this.zoom;
        float canvasPivotY = (pivotScreenY - centerY - this.panY) / this.zoom;

        this.zoom = targetZoom;
        this.gizmo.setZoom(this.zoom);

        this.panX = pivotScreenX - centerX - (canvasPivotX * this.zoom);
        this.panY = pivotScreenY - centerY - (canvasPivotY * this.zoom);
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.area.isInside(context))
        {
            if (context.mouseButton == 2 || (context.mouseButton == 0 && Window.isKeyPressed(InputCodes.KEY_SPACE)) || (this.panMode && context.mouseButton == 0))
            {
                this.panning = true;
                this.lastMouseX = context.mouseX;
                this.lastMouseY = context.mouseY;

                return true;
            }
        }

        if (this.content.area.isInside(context.mouseX, context.mouseY))
        {
            int origX = context.mouseX;
            int origY = context.mouseY;
            int localX = this.toLocalX(origX);
            int localY = this.toLocalY(origY);

            context.mouseX = localX;
            context.mouseY = localY;

            boolean handled = false;

            try
            {
                if (this.gizmo.mouseClicked(context))
                {
                    handled = true;
                }
                else if (context.mouseButton == 0)
                {
                    UIElement hit = this.hitTestElement(this.content, localX, localY);
                    boolean shift = Window.isKeyPressed(InputCodes.KEY_LEFT_SHIFT) || Window.isKeyPressed(InputCodes.KEY_RIGHT_SHIFT);

                    this.select(hit, shift);
                    handled = true;
                }
                else if (context.mouseButton == 1)
                {
                    UIElement hit = this.hitTestElement(this.content, localX, localY);

                    if (hit != null)
                    {
                        if (!this.multiSelection.contains(hit))
                        {
                            this.select(hit);
                        }

                        this.openElementContextMenu(context, localX, localY, hit);
                    }
                    else
                    {
                        this.openCanvasContextMenu(context, localX, localY);
                    }

                    handled = true;
                }
            }
            finally
            {
                context.mouseX = origX;
                context.mouseY = origY;
            }

            if (handled)
            {
                return true;
            }
        }

        return super.subMouseClicked(context);
    }

    @Override
    protected boolean subMouseReleased(UIContext context)
    {
        if (this.panning)
        {
            this.panning = false;
        }

        int origX = context.mouseX;
        int origY = context.mouseY;

        context.mouseX = this.toLocalX(origX);
        context.mouseY = this.toLocalY(origY);

        try
        {
            if (this.gizmo.mouseReleased(context))
            {
                return true;
            }
        }
        finally
        {
            context.mouseX = origX;
            context.mouseY = origY;
        }

        return super.subMouseReleased(context);
    }

    private UIElement hitTestElement(UIElement parent, int mx, int my)
    {
        List<IUIElement> children = parent.getChildren();

        for (int i = children.size() - 1; i >= 0; i--)
        {
            IUIElement child = children.get(i);

            if (child instanceof UIElement uie && uie.isVisible())
            {
                if (uie instanceof UICreatorContainer container)
                {
                    UIElement inner = this.hitTestElement(container, mx, my);

                    if (inner != null)
                    {
                        return inner;
                    }
                }

                if (uie.area.isInside(mx, my))
                {
                    return uie;
                }
            }
        }

        return parent != this.content && parent.area.isInside(mx, my) ? parent : null;
    }

    /* Context Menus */

    private void openElementContextMenu(UIContext context, int localX, int localY, UIElement hit)
    {
        UICreatorContextMenu.openElement(context, this, hit, localX, localY);
    }

    private void openCanvasContextMenu(UIContext context, int localX, int localY)
    {
        UICreatorContextMenu.openCanvas(context, this, localX, localY);
    }

    public void spawnElementAt(UIElement element, int localX, int localY, UIElement targetContainer)
    {
        if (element == null) return;

        this.notifyModified();

        if (targetContainer == null)
        {
            targetContainer = this.content;
        }

        int ew = element.getFlex().w.offset > 0 ? element.getFlex().w.offset : (element.area.w > 0 ? element.area.w : 80);
        int eh = element.getFlex().h.offset > 0 ? element.getFlex().h.offset : (element.area.h > 0 ? element.area.h : 20);

        int targetOriginX = targetContainer.area.x;
        int targetOriginY = targetContainer.area.y;

        int posX = localX >= 0 ? (localX - targetOriginX) : Math.max(10, (targetContainer.area.w - ew) / 2);
        int posY = localY >= 0 ? (localY - targetOriginY) : Math.max(10, (targetContainer.area.h - eh) / 2);

        element.relative(targetContainer).xy(posX, posY);
        targetContainer.add(element);

        this.select(element);
        this.resize();

        if (this.onElementSpawned != null)
        {
            this.onElementSpawned.accept(element);
        }
    }

    public void deleteSelectedElements()
    {
        this.notifyModified();

        for (UIElement elem : new ArrayList<>(this.multiSelection))
        {
            elem.removeFromParent();
        }

        this.select(null);
        this.notifyChanged();
    }

    public void notifyModified()
    {
        if (this.onSceneModified != null)
        {
            this.onSceneModified.run();
        }
    }

    public void notifyChanged()
    {
        this.resize();

        if (this.onSelectionChanged != null)
        {
            this.onSelectionChanged.accept(this.selectedElement);
        }
    }

    @Override
    public void render(UIContext context)
    {
        context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), 0xFF111114);

        if (this.panning)
        {
            if (Window.isMouseButtonPressed(InputCodes.MOUSE_BUTTON_MIDDLE) || (Window.isMouseButtonPressed(InputCodes.MOUSE_BUTTON_LEFT) && (Window.isKeyPressed(InputCodes.KEY_SPACE) || this.panMode)))
            {
                int dx = context.mouseX - this.lastMouseX;
                int dy = context.mouseY - this.lastMouseY;

                this.lastMouseX = context.mouseX;
                this.lastMouseY = context.mouseY;
                this.panX += dx;
                this.panY += dy;
            }
            else
            {
                this.panning = false;
            }
        }

        if (this.gizmo.isDragging())
        {
            int origX = context.mouseX;
            int origY = context.mouseY;

            context.mouseX = this.toLocalX(origX);
            context.mouseY = this.toLocalY(origY);

            try
            {
                this.gizmo.update(context);
            }
            finally
            {
                context.mouseX = origX;
                context.mouseY = origY;
            }
        }

        context.batcher.clip(this.area, context);

        GuiGraphicsExtractor graphics = context.batcher.getContext();
        float cx = this.area.mx();
        float cy = this.area.my();

        GuiMatrices.push(graphics);
        GuiMatrices.translate(graphics, cx + this.panX, cy + this.panY);
        GuiMatrices.scale(graphics, this.zoom, this.zoom);
        GuiMatrices.translate(graphics, -cx, -cy);

        Area ca = this.content.area;
        context.batcher.dropShadow(ca.x, ca.y, ca.ex(), ca.ey(), 8, 0x66000000, 0x00000000);
        context.batcher.box(ca.x, ca.y, ca.ex(), ca.ey(), 0xFF18181F);
        context.batcher.outline(ca.x, ca.y, ca.ex(), ca.ey(), 0xFF353545, 1);

        if (this.showGrid && this.gridSize > 1)
        {
            int step = this.gridSize;

            while (step * this.zoom < 8F)
            {
                step *= 2;
            }

            for (int gx = ca.x; gx <= ca.ex(); gx += step)
            {
                context.batcher.box(gx, ca.y, gx + 1, ca.ey(), 0x15FFFFFF);
            }

            for (int gy = ca.y; gy <= ca.ey(); gy += step)
            {
                context.batcher.box(ca.x, gy, ca.ex(), gy + 1, 0x15FFFFFF);
            }
        }

        super.render(context);

        this.gizmo.render(context);

        GuiMatrices.pop(graphics);

        context.batcher.unclip(context);

        if (this.showRulers)
        {
            this.renderRulers(context);
        }
    }

    private void renderRulers(UIContext context)
    {
        int rx = this.area.x;
        int ry = this.area.y;
        int rw = this.area.w;
        int rh = this.area.h;
        int rSize = 14;

        context.batcher.box(rx, ry, rx + rSize, ry + rSize, 0xFF18181E);
        context.batcher.text("px", rx + 2, ry + 3, 0xFF666677);

        context.batcher.box(rx + rSize, ry, rx + rw, ry + rSize, 0xEE1E1E26);
        context.batcher.box(rx + rSize, ry + rSize - 1, rx + rw, ry + rSize, 0xFF353545);

        context.batcher.box(rx, ry + rSize, rx + rSize, ry + rh, 0xEE1E1E26);
        context.batcher.box(rx + rSize - 1, ry + rSize, rx + rSize, ry + rh, 0xFF353545);

        Area ca = this.content.area;
        int screenOriginX = this.toScreenX(ca.x);
        int screenOriginY = this.toScreenY(ca.y);
        int step = Math.max(20, Math.round(50 * this.zoom));

        int startX = screenOriginX;

        while (startX > rx + rSize)
        {
            startX -= step;
        }

        for (int x = startX; x < rx + rw; x += step)
        {
            if (x >= rx + rSize)
            {
                context.batcher.box(x, ry + 8, x + 1, ry + rSize, 0xFF555566);
                int rel = Math.round((x - screenOriginX) / this.zoom);

                if (rel % 100 == 0)
                {
                    context.batcher.text(String.valueOf(rel), x + 2, ry + 2, 0xFF888899);
                }
            }
        }

        int startY = screenOriginY;

        while (startY > ry + rSize)
        {
            startY -= step;
        }

        for (int y = startY; y < ry + rh; y += step)
        {
            if (y >= ry + rSize)
            {
                context.batcher.box(rx + 8, y, rx + rSize, y + 1, 0xFF555566);
                int rel = Math.round((y - screenOriginY) / this.zoom);

                if (rel % 100 == 0)
                {
                    context.batcher.text(String.valueOf(rel), rx + 2, y + 2, 0xFF888899);
                }
            }
        }
    }
}
