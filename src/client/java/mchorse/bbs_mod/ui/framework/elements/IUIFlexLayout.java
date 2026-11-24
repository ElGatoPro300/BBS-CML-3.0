package mchorse.bbs_mod.ui.framework.elements;

import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.resizers.Flex;
import mchorse.bbs_mod.ui.utils.resizers.IResizer;
import mchorse.bbs_mod.ui.utils.resizers.Margin;
import mchorse.bbs_mod.ui.utils.resizers.constraint.BoundsResizer;
import mchorse.bbs_mod.ui.utils.resizers.layout.ColumnResizer;
import mchorse.bbs_mod.ui.utils.resizers.layout.GridResizer;
import mchorse.bbs_mod.ui.utils.resizers.layout.RowResizer;

/**
 * Fluent flex, layout-resizer, and margin builder methods for {@link UIElement}.
 */
public interface IUIFlexLayout
{
    public Flex getFlex();

    public Margin getMargin();

    public UIElement asUIElement();

    public default UIElement resetFlex()
    {
        Flex flex = this.getFlex();

        flex.x.reset();
        flex.y.reset();
        flex.w.reset();
        flex.h.reset();

        flex.relative = flex.post = null;

        return this.asUIElement();
    }

    public default UIElement set(int x, int y, int w, int h)
    {
        Flex flex = this.getFlex();

        flex.x.set(0, x);
        flex.y.set(0, y);
        flex.w.set(0, w);
        flex.h.set(0, h);

        return this.asUIElement();
    }

    /* X */

    public default UIElement x(int offset)
    {
        this.getFlex().x.set(0, offset);

        return this.asUIElement();
    }

    public default UIElement x(float value)
    {
        this.getFlex().x.set(value, 0);

        return this.asUIElement();
    }

    public default UIElement x(float value, int offset)
    {
        this.getFlex().x.set(value, offset);

        return this.asUIElement();
    }

    /* Y */

    public default UIElement y(int offset)
    {
        this.getFlex().y.set(0, offset);

        return this.asUIElement();
    }

    public default UIElement y(float value)
    {
        this.getFlex().y.set(value, 0);

        return this.asUIElement();
    }

    public default UIElement y(float value, int offset)
    {
        this.getFlex().y.set(value, offset);

        return this.asUIElement();
    }

    /* Width */

    public default UIElement w(int offset)
    {
        this.getFlex().w.set(0, offset);

        return this.asUIElement();
    }

    public default UIElement w(float value)
    {
        this.getFlex().w.set(value, 0);

        return this.asUIElement();
    }

    public default UIElement w(float value, int offset)
    {
        this.getFlex().w.set(value, offset);

        return this.asUIElement();
    }

    public default UIElement wTo(IResizer flex)
    {
        this.getFlex().w.target = flex;

        return this.asUIElement();
    }

    public default UIElement wTo(IResizer flex, int offset)
    {
        Flex f = this.getFlex();

        f.w.target = flex;
        f.w.offset = offset;

        return this.asUIElement();
    }

    public default UIElement wTo(IResizer flex, float anchor)
    {
        Flex f = this.getFlex();

        f.w.target = flex;
        f.w.targetAnchor = anchor;

        return this.asUIElement();
    }

    public default UIElement wTo(IResizer flex, float anchor, int offset)
    {
        Flex f = this.getFlex();

        f.w.target = flex;
        f.w.targetAnchor = anchor;
        f.w.offset = offset;

        return this.asUIElement();
    }

    /* Height */

    public default UIElement h(int offset)
    {
        this.getFlex().h.set(0, offset);

        return this.asUIElement();
    }

    public default UIElement h(float value)
    {
        this.getFlex().h.set(value, 0);

        return this.asUIElement();
    }

    public default UIElement h(float value, int offset)
    {
        this.getFlex().h.set(value, offset);

        return this.asUIElement();
    }

    public default UIElement hTo(IResizer target)
    {
        return this.hTo(target, 0);
    }

    public default UIElement hTo(IResizer target, int offset)
    {
        return this.hTo(target, 0F, offset);
    }

    public default UIElement hTo(IResizer target, float anchor)
    {
        return this.hTo(target, anchor, 0);
    }

    public default UIElement hTo(IResizer target, float anchor, int offset)
    {
        Flex f = this.getFlex();

        f.h.target = target;
        f.h.targetAnchor = anchor;
        f.h.offset = offset;

        return this.asUIElement();
    }

    /* Other variations */

    public default UIElement xy(int x, int y)
    {
        Flex f = this.getFlex();

        f.x.set(0, x);
        f.y.set(0, y);

        return this.asUIElement();
    }

    public default UIElement xy(float x, float y)
    {
        Flex f = this.getFlex();

        f.x.set(x);
        f.y.set(y);

        return this.asUIElement();
    }

    public default UIElement wh(int w, int h)
    {
        Flex f = this.getFlex();

        f.w.set(0, w);
        f.h.set(0, h);

        return this.asUIElement();
    }

    public default UIElement full(IResizer relative)
    {
        return this.relative(relative).wh(1F, 1F);
    }

    public default UIElement full(UIElement relative)
    {
        return this.relative(relative).wh(1F, 1F);
    }

    public default UIElement wh(float w, float h)
    {
        Flex f = this.getFlex();

        f.w.set(w);
        f.h.set(h);

        return this.asUIElement();
    }

    public default UIElement minW(int max)
    {
        this.getFlex().w.min = max;

        return this.asUIElement();
    }

    public default UIElement minH(int max)
    {
        this.getFlex().h.min = max;

        return this.asUIElement();
    }

    public default UIElement maxW(int max)
    {
        this.getFlex().w.max = max;

        return this.asUIElement();
    }

    public default UIElement maxH(int max)
    {
        this.getFlex().h.max = max;

        return this.asUIElement();
    }

    public default UIElement anchor(float x)
    {
        return this.anchor(x, x);
    }

    public default UIElement anchor(float x, float y)
    {
        Flex f = this.getFlex();

        f.x.anchor = x;
        f.y.anchor = y;

        return this.asUIElement();
    }

    public default UIElement anchorX(float x)
    {
        this.getFlex().x.anchor = x;

        return this.asUIElement();
    }

    public default UIElement anchorY(float y)
    {
        this.getFlex().y.anchor = y;

        return this.asUIElement();
    }

    /* Post resizers convenience methods */

    public default RowResizer row()
    {
        return this.row(UIConstants.MARGIN);
    }

    public default RowResizer row(int margin)
    {
        Flex f = this.getFlex();

        if (f.post instanceof RowResizer)
        {
            return (RowResizer) f.post;
        }

        return RowResizer.apply(this.asUIElement(), margin);
    }

    public default ColumnResizer column()
    {
        return this.column(UIConstants.MARGIN);
    }

    public default ColumnResizer column(int margin)
    {
        Flex f = this.getFlex();

        if (f.post instanceof ColumnResizer)
        {
            return (ColumnResizer) f.post;
        }

        return ColumnResizer.apply(this.asUIElement(), margin);
    }

    public default GridResizer grid(int margin)
    {
        Flex f = this.getFlex();

        if (f.post instanceof GridResizer)
        {
            return (GridResizer) f.post;
        }

        return GridResizer.apply(this.asUIElement(), margin);
    }

    public default BoundsResizer bounds(UIElement target, int padding)
    {
        Flex f = this.getFlex();

        if (f.post instanceof BoundsResizer boundsResizer)
        {
            boundsResizer.target = target;
            boundsResizer.padding = padding;

            return boundsResizer;
        }

        return BoundsResizer.apply(this.asUIElement(), target, padding);
    }

    /* Hierarchy */

    public default UIElement relative(UIElement element)
    {
        this.getFlex().relative = element.area;

        return this.asUIElement();
    }

    public default UIElement relative(IResizer relative)
    {
        this.getFlex().relative = relative;

        return this.asUIElement();
    }

    public default UIElement post(IResizer post)
    {
        this.getFlex().post = post;

        return this.asUIElement();
    }

    /* Margin */

    public default UIElement margin(int all)
    {
        return this.margin(all, all);
    }

    public default UIElement margin(int horizontal, int vertical)
    {
        return this.margin(horizontal, vertical, horizontal, vertical);
    }

    public default UIElement margin(int left, int top, int right, int bottom)
    {
        this.getMargin().all(left, top, right, bottom);

        return this.asUIElement();
    }

    public default UIElement marginLeft(int left)
    {
        this.getMargin().left(left);

        return this.asUIElement();
    }

    public default UIElement marginTop(int top)
    {
        this.getMargin().top(top);

        return this.asUIElement();
    }

    public default UIElement marginRight(int right)
    {
        this.getMargin().right(right);

        return this.asUIElement();
    }

    public default UIElement marginBottom(int bottom)
    {
        this.getMargin().bottom(bottom);

        return this.asUIElement();
    }
}
