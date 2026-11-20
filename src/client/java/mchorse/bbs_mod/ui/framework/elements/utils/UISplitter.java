package mchorse.bbs_mod.ui.framework.elements.utils;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.utils.colors.Colors;

import mchorse.bbs_mod.ui.utils.keys.InputCodes;

/**
 * Draggable splitter dividing two sibling {@link UIElement} panes horizontally or
 * vertically, with optional persistent ratio storage via {@link BBSSettings#editorLayoutSettings}.
 */
public class UISplitter extends UIDraggable
{
    public final UIElement first;
    public final UIElement second;
    public final boolean horizontal;

    private final float defaultRatio;
    private float ratio;
    private int minFirst = 60;
    private int minSecond = 60;
    private int thickness = 4;
    private String persistKey;
    private UIElement layoutRoot;
    private int lastX;
    private int lastY;
    private int lastW;
    private int lastH;

    public UISplitter(UIElement first, UIElement second, boolean horizontal, float defaultRatio)
    {
        super(null);

        this.first = first;
        this.second = second;
        this.horizontal = horizontal;
        this.defaultRatio = Math.max(0.05F, Math.min(0.95F, defaultRatio));
        this.ratio = this.defaultRatio;

        int cursor = horizontal ? InputCodes.VRESIZE_CURSOR : InputCodes.HRESIZE_CURSOR;

        this.cursors(cursor, cursor);
        this.callback(this::onDrag);
        this.dragEnd(this::saveRatio);
        this.rendering(this::renderDivider);
    }

    public UISplitter minFirst(int min)
    {
        this.minFirst = Math.max(0, min);

        return this;
    }

    public UISplitter minSecond(int min)
    {
        this.minSecond = Math.max(0, min);

        return this;
    }

    public UISplitter thickness(int thickness)
    {
        this.thickness = Math.max(2, thickness);

        return this;
    }

    public UISplitter key(String persistKey, UIElement layoutRoot)
    {
        this.persistKey = persistKey;
        this.layoutRoot = layoutRoot;

        if (persistKey != null && !persistKey.isEmpty() && BBSSettings.editorLayoutSettings != null)
        {
            this.ratio = BBSSettings.editorLayoutSettings.getSplitSize(persistKey, this.defaultRatio);
        }

        return this;
    }

    public void layout(int x, int y, int w, int h)
    {
        this.lastX = x;
        this.lastY = y;
        this.lastW = w;
        this.lastH = h;

        int total = this.horizontal ? h : w;

        if (total <= 0)
        {
            return;
        }

        int split = Math.round(total * this.ratio);
        int maxFirst = Math.max(this.minFirst, total - this.minSecond - this.thickness);

        split = Math.max(this.minFirst, Math.min(maxFirst, split));

        int secondStart = split + this.thickness;
        int secondSize = Math.max(0, total - secondStart);

        if (this.horizontal)
        {
            if (this.first != null)
            {
                this.bindRoot(this.first).xy(x, y).wh(w, split);
            }

            this.bindRoot(this).xy(x, y + split).wh(w, this.thickness);

            if (this.second != null)
            {
                this.bindRoot(this.second).xy(x, y + secondStart).wh(w, secondSize);
            }
        }
        else
        {
            if (this.first != null)
            {
                this.bindRoot(this.first).xy(x, y).wh(split, h);
            }

            this.bindRoot(this).xy(x + split, y).wh(this.thickness, h);

            if (this.second != null)
            {
                this.bindRoot(this.second).xy(x + secondStart, y).wh(secondSize, h);
            }
        }
    }

    private UIElement bindRoot(UIElement element)
    {
        if (this.layoutRoot != null)
        {
            element.relative(this.layoutRoot);
        }

        return element;
    }

    private void onDrag(UIContext context)
    {
        int total = this.horizontal ? this.lastH : this.lastW;

        if (total <= 0)
        {
            return;
        }

        int rootOffset = this.layoutRoot == null ? 0 : (this.horizontal ? this.layoutRoot.area.y : this.layoutRoot.area.x);
        int origin = rootOffset + (this.horizontal ? this.lastY : this.lastX);
        int mouse = this.horizontal ? context.mouseY : context.mouseX;
        int offset = mouse - origin;
        int maxFirst = Math.max(this.minFirst, total - this.minSecond - this.thickness);

        offset = Math.max(this.minFirst, Math.min(maxFirst, offset));
        this.ratio = (float) offset / (float) total;
        this.layout(this.lastX, this.lastY, this.lastW, this.lastH);

        if (this.layoutRoot != null)
        {
            this.layoutRoot.resize();
        }
        else
        {
            if (this.first != null)
            {
                this.first.resize();
            }

            if (this.second != null)
            {
                this.second.resize();
            }
        }
    }

    private void saveRatio()
    {
        if (this.persistKey != null && !this.persistKey.isEmpty() && BBSSettings.editorLayoutSettings != null)
        {
            BBSSettings.editorLayoutSettings.setSplitSize(this.persistKey, this.ratio);
        }
    }

    private void renderDivider(UIContext context)
    {
        boolean hover = this.area.isInside(context) || this.isDragging();
        int lineColor = hover ? Colors.A50 : Colors.A12;

        if (this.horizontal)
        {
            int cy = this.area.y + this.area.h / 2;

            context.batcher.box(this.area.x, cy, this.area.ex(), cy + 1, lineColor);
        }
        else
        {
            int cx = this.area.x + this.area.w / 2;

            context.batcher.box(cx, this.area.y, cx + 1, this.area.ey(), lineColor);
        }
    }
}
