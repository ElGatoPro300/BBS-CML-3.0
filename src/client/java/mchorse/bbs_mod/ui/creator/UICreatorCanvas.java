package mchorse.bbs_mod.ui.creator;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.Area;

import net.minecraft.client.util.math.MatrixStack;

import org.lwjgl.glfw.GLFW;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * UICreatorCanvas — Visual viewport for the UI Creator.
 *
 * <p>Handles pan and zoom transforms, pixel rulers, aspect ratio framing,
 * grid alignment, and event routing to children and the 2D transform gizmo.</p>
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

    public int ratioIndex = 0;
    public int gridSize = 5;
    public boolean showGrid = true;
    public boolean showRulers = true;

    private UIElement selectedElement;
    private final Set<UIElement> multiSelection = new LinkedHashSet<>();
    private Consumer<UIElement> onSelectionChanged;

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

    public void setGridSize(int gridSize)
    {
        this.gridSize = Math.max(1, gridSize);
        this.gizmo.setGridSize(this.gridSize);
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

    @Override
    public void resize()
    {
        super.resize();

        ScreenRatioPreset preset = RATIO_PRESETS[this.ratioIndex];

        if (preset.width > 0 && preset.height > 0)
        {
            /* Fit preset aspect ratio into canvas viewport */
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
            /* Freeform: occupy available area with padding */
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
    protected IUIElement childrenMouseReleased(UIContext context)
    {
        return null;
    }

    @Override
    protected boolean subMouseScrolled(UIContext context)
    {
        if (this.area.isInside(context))
        {
            float factor = context.mouseWheel > 0 ? 1.15F : 0.85F;
            float newZoom = Math.max(0.25F, Math.min(4F, this.zoom * factor));

            if (newZoom != this.zoom)
            {
                float centerX = this.area.mx();
                float centerY = this.area.my();
                float zoomRatio = newZoom / this.zoom;

                this.panX = context.mouseX - centerX - (context.mouseX - centerX - this.panX) * zoomRatio;
                this.panY = context.mouseY - centerY - (context.mouseY - centerY - this.panY) * zoomRatio;
                this.zoom = newZoom;
                this.gizmo.setZoom(this.zoom);
            }

            return true;
        }

        return super.subMouseScrolled(context);
    }

    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        /* Middle-click or Space + Left-click initiates viewport pan */
        if (context.mouseButton == 2 || (context.mouseButton == 0 && Window.isKeyPressed(GLFW.GLFW_KEY_SPACE)))
        {
            this.panning = true;
            this.lastMouseX = context.mouseX;
            this.lastMouseY = context.mouseY;

            return true;
        }

        if (this.area.isInside(context))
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
                /* Forward click to gizmo first */
                if (this.gizmo.mouseClicked(context))
                {
                    handled = true;
                }
                else if (context.mouseButton == 0)
                {
                    /* Check for direct selection on child elements */
                    UIElement hit = this.hitTestElement(this.content, localX, localY);
                    boolean shift = Window.isKeyPressed(GLFW.GLFW_KEY_LEFT_SHIFT) || Window.isKeyPressed(GLFW.GLFW_KEY_RIGHT_SHIFT);

                    this.select(hit, shift);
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

        /* Search top-to-bottom (newest drawn first) */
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

    @Override
    public void render(UIContext context)
    {
        /* Dark backdrop for workspace */
        context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), 0xFF111114);

        /* Handle active panning updates */
        if (this.panning)
        {
            if (Window.isMouseButtonPressed(GLFW.GLFW_MOUSE_BUTTON_MIDDLE) || (Window.isMouseButtonPressed(GLFW.GLFW_MOUSE_BUTTON_LEFT) && Window.isKeyPressed(GLFW.GLFW_KEY_SPACE)))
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

        /* Update active gizmo drag */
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

        /* Clip workspace to prevent elements from bleeding outside the canvas viewport */
        context.batcher.clip(this.area, context);

        MatrixStack matrices = context.batcher.getContext().getMatrices();
        float cx = this.area.mx();
        float cy = this.area.my();

        matrices.push();
        matrices.translate(cx + this.panX, cy + this.panY, 0F);
        matrices.scale(this.zoom, this.zoom, 1F);
        matrices.translate(-cx, -cy, 0F);

        /* Draw content frame backdrop */
        Area ca = this.content.area;
        context.batcher.dropShadow(ca.x, ca.y, ca.ex(), ca.ey(), 8, 0x66000000, 0x00000000);
        context.batcher.box(ca.x, ca.y, ca.ex(), ca.ey(), 0xFF18181F);
        context.batcher.outline(ca.x, ca.y, ca.ex(), ca.ey(), 0xFF353545, 1);

        /* Draw grid lines */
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

        /* Render content children (user elements) */
        super.render(context);

        /* Render gizmo handles and guides on top of everything */
        this.gizmo.render(context);

        matrices.pop();

        context.batcher.unclip(context);

        /* Rulers */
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

        /* Corner origin */
        context.batcher.box(rx, ry, rx + rSize, ry + rSize, 0xFF18181E);
        context.batcher.text("px", rx + 2, ry + 3, 0xFF666677);

        /* Top horizontal ruler bar */
        context.batcher.box(rx + rSize, ry, rx + rw, ry + rSize, 0xEE1E1E26);
        context.batcher.box(rx + rSize, ry + rSize - 1, rx + rw, ry + rSize, 0xFF353545);

        /* Left vertical ruler bar */
        context.batcher.box(rx, ry + rSize, rx + rSize, ry + rh, 0xEE1E1E26);
        context.batcher.box(rx + rSize - 1, ry + rSize, rx + rSize, ry + rh, 0xFF353545);

        Area ca = this.content.area;
        int screenOriginX = this.toScreenX(ca.x);
        int screenOriginY = this.toScreenY(ca.y);
        int step = Math.max(20, Math.round(50 * this.zoom));

        /* Top ruler tick marks */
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

        /* Left ruler tick marks */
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
