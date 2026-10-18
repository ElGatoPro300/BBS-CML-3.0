package mchorse.bbs_mod.ui.dock;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.utils.EventPropagation;
import mchorse.bbs_mod.ui.framework.elements.utils.UIDraggable;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.colors.Colors;

import org.joml.Vector2i;
import org.joml.Vector4f;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Shared nonmodal window chrome; content and persistence belong to the caller. */
public final class UIFloatingDockWindow extends UIElement
{
    public static final int HEADER = 24;
    private final IKey title;
    private final UIElement content;
    private final Supplier<Vector4f> bounds;
    private final Consumer<Vector4f> save;
    private final Supplier<Boolean> collapsed;
    private final UIIcon collapse;
    private final UIDraggable move;
    private final UIDraggable resizeHandle;
    private Vector4f dragBounds;

    public UIFloatingDockWindow(IKey title, UIElement content, Supplier<Vector4f> bounds,
        Consumer<Vector4f> save, Supplier<Boolean> collapsed, Runnable toggleCollapsed, Runnable dock, Runnable close)
    {
        this.title = title;
        this.content = content;
        this.bounds = bounds;
        this.save = save;
        this.collapsed = collapsed;
        this.mouseEventPropagataion(EventPropagation.BLOCK_INSIDE);
        this.content.relative(this).xy(1, HEADER).w(1F, -2).h(1F, -HEADER - 1);
        this.move = new UIDraggable(context -> this.place(context.mouseX, context.mouseY, false));
        this.move.reference(() -> new Vector2i(this.area.x - this.getParent().area.x, this.area.y - this.getParent().area.y));
        this.move.relative(this).xy(0, 0).w(1F, -72).h(HEADER);
        this.move.rendering(context -> {}).dragEnd(this::saveBounds);
        this.resizeHandle = new UIDraggable(context -> this.place(context.mouseX, context.mouseY, true));
        this.resizeHandle.reference(() -> new Vector2i(this.area.w, this.area.h));
        this.resizeHandle.relative(this).x(1F, -12).y(1F, -12).wh(12, 12);
        this.resizeHandle.cursor(InputCodes.RESIZE_NWSE_CURSOR).dragCursor(InputCodes.RESIZE_NWSE_CURSOR);
        this.resizeHandle.rendering(context -> {}).dragEnd(this::saveBounds);
        this.collapse = new UIIcon(Icons.ARROW_DOWN, button -> toggleCollapsed.run());
        this.collapse.tooltip(UIKeys.DOCK_COLLAPSE);
        this.collapse.relative(this).x(1F, -72).y(0).wh(24, HEADER);
        UIIcon dockButton = new UIIcon(Icons.EDITOR, button -> this.getContext().defer(dock));
        dockButton.tooltip(UIKeys.DOCK_ATTACH);
        dockButton.relative(this).x(1F, -48).y(0).wh(24, HEADER);
        UIIcon closeButton = new UIIcon(Icons.CLOSE, button -> this.getContext().defer(close));
        closeButton.tooltip(UIKeys.GENERAL_CLOSE);
        closeButton.relative(this).x(1F, -24).y(0).wh(24, HEADER);
        this.add(this.content, this.move, this.resizeHandle, this.collapse, dockButton, closeButton);
    }

    private void place(int x, int y, boolean resizing)
    {
        Vector4f current = this.dragBounds == null ? new Vector4f(this.bounds.get()) : this.dragBounds;
        this.dragBounds = resizing ? new Vector4f(current.x, current.y, x, y)
            : new Vector4f(x, y, current.z, current.w);
        this.applyBounds();
    }

    private void saveBounds()
    {
        if (this.dragBounds != null)
        {
            this.save.accept(new Vector4f(this.dragBounds));
            this.dragBounds = null;
        }
    }

    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);
        this.resize();
    }

    @Override
    public void resize()
    {
        /* Establish the window rectangle before the parent's visibility/culling check. */
        this.applyBounds();
    }

    private void applyBounds()
    {
        if (this.getParent() == null)
        {
            return;
        }

        Vector4f value = this.dragBounds == null ? this.bounds.get() : this.dragBounds;
        int availableW = Math.max(1, this.getParent().area.w);
        int availableH = Math.max(HEADER, this.getParent().area.h);
        int width = Math.min(availableW, Math.max(180, Math.round(value.z)));
        int height = this.collapsed.get() ? HEADER : Math.min(availableH, Math.max(100, Math.round(value.w)));
        int x = Math.max(0, Math.min(availableW - width, Math.round(value.x)));
        int y = Math.max(0, Math.min(availableH - height, Math.round(value.y)));
        this.relative(this.getParent()).xy(x, y).wh(width, height);
        super.resize();
        this.content.setVisible(!this.collapsed.get());
        this.resizeHandle.setVisible(!this.collapsed.get());
    }

    @Override
    public void render(UIContext context)
    {
        this.applyBounds();
        int x = this.area.x;
        int y = this.area.y;
        context.batcher.box(x + 3, y + 3, this.area.ex() + 3, this.area.ey() + 3, Colors.A50);
        this.area.render(context.batcher, BBSSettings.surfaceDark());
        context.batcher.box(x, y, this.area.ex(), y + HEADER, BBSSettings.surfaceLight());
        context.batcher.box(x, y, x + 2, y + HEADER, BBSSettings.primaryColor(Colors.A100));
        String text = context.batcher.getFont().limitToWidth(this.title.get(), Math.max(0, this.area.w - 100));
        context.batcher.icon(Icons.FILM, Colors.WHITE, x + 13, y + HEADER / 2, 0.5F, 0.5F);
        context.batcher.text(text, x + 26, y + 8, Colors.WHITE);
        super.render(context);
        context.batcher.outline(x, y, this.area.ex(), this.area.ey(), BBSSettings.outlineFor(BBSSettings.surfaceDark()));
        if (!this.collapsed.get())
        {
            context.batcher.icon(Icons.SCALE, Colors.setA(Colors.WHITE, 0.5F), this.area.ex() - 7, this.area.ey() - 7, 0.5F, 0.5F);
        }
    }
}
