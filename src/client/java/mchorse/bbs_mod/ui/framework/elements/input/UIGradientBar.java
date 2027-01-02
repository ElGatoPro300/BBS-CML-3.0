package mchorse.bbs_mod.ui.framework.elements.input;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;

/**
 * A bar that shows a gradient and its colors as handles that can be picked and dragged, with the menu that adds a color where the mouse is
 * and removes the picked one. It knows nothing of what a color is made of: the subclass says how many colors there are, the color and the
 * position of each one (a position runs from 0 to {@link #range()}), and what to do when one moves, is added or is removed. The colors
 * need not be sorted: the bar draws them by position. With {@link #cyclic()} the colors repeat, so the bar blends the last one into the
 * first across the ends (a position past an end comes back at the other, as the subclass gives it). Shared by the gradients of the
 * particles and of the outline of a form.
 */
public abstract class UIGradientBar extends UIElement
{
    private static final int HANDLE_W = 6;
    private static final int HANDLE_H = 10;
    private static final int DRAG_THRESHOLD = 3;

    private final Area inner = new Area();
    private final Area handle = new Area();

    private int selected = -1;
    private int dragging = -1;
    private int lastX;

    public UIGradientBar()
    {
        super();

        this.context((menu) ->
        {
            /* The color under the mouse is the one the menu is about: it is picked first, so Remove takes that one */
            UIContext context = this.getContext();
            int under = context == null ? -1 : this.handleAt(context);

            if (under >= 0)
            {
                this.select(under);
            }

            menu.action(Icons.ADD, UIKeys.SNOWSTORM_LIGHTING_CONTEXT_ADD_STOP, this::addAtMouse);

            if (this.canRemove() && this.selected >= 0)
            {
                menu.action(Icons.REMOVE, UIKeys.SNOWSTORM_LIGHTING_CONTEXT_REMOVE_STOP, this::removeSelected);
            }
        });

        this.h(UIConstants.CONTROL_HEIGHT);
    }

    /* What the subclass gives */

    /** How many colors the gradient has. */
    protected abstract int stopCount();

    /** The color of a stop, as it is to be drawn (ARGB). */
    protected abstract int stopColor(int index);

    /** The position of a stop, from 0 to {@link #range()}. */
    protected abstract float stopPosition(int index);

    /** The position the right end of the bar stands for. */
    protected abstract float range();

    /**
     * A stop is dragged to a position.
     *
     * @return the place the stop has after the move (it may change if the stops are kept sorted)
     */
    protected abstract int moveStop(int index, float position);

    /** A stop is added at a position (from the menu); the subclass picks it with {@link #select}. */
    protected abstract void addStop(float position);

    /** The picked stop is removed (from the menu); the subclass picks another one with {@link #select}. */
    protected abstract void removeStop(int index);

    /** Whether a stop can be removed (a gradient keeps at least one, or its own minimum). */
    protected abstract boolean canRemove();

    /** A stop was picked (by the user or with {@link #select}); the subclass shows its color. */
    protected void stopPicked(int index)
    {}

    /** A stop starts to move (the mouse went past the threshold): what follows, up to {@link #dragEnded}, is one drag. */
    protected void dragStarted()
    {}

    /** A drag of a stop ended. */
    protected void dragEnded()
    {}

    /** Whether the colors repeat: the bar then blends the last color into the first across the ends. */
    protected boolean cyclic()
    {
        return false;
    }

    /* Selection */

    public int selected()
    {
        return this.selected;
    }

    public void select(int index)
    {
        this.selected = index;

        if (index >= 0 && index < this.stopCount())
        {
            this.stopPicked(index);
        }
    }

    public void removeSelected()
    {
        if (this.selected >= 0 && this.selected < this.stopCount() && this.canRemove())
        {
            this.removeStop(this.selected);
        }
    }

    private void addAtMouse()
    {
        float x = (this.getContext().mouseX - this.area.x) / (float) this.area.w * this.range();

        this.addStop(MathUtils.clamp(x, 0, this.range()));
    }

    /** The color the gradient has at a position (0 to {@link #range()}), 0 when there are no stops. */
    public int colorAt(float position)
    {
        List<Integer> order = this.sortedStops();

        if (order.isEmpty())
        {
            return 0;
        }

        if (this.cyclic() && order.size() > 1)
        {
            return this.sample(order, position);
        }

        int first = order.get(0);
        int last = order.get(order.size() - 1);

        if (position <= this.stopPosition(first))
        {
            return this.stopColor(first);
        }

        for (int i = 1; i < order.size(); i++)
        {
            int previous = order.get(i - 1);
            int next = order.get(i);

            if (position <= this.stopPosition(next))
            {
                return blend(this.stopColor(previous), this.stopColor(next), span(this.stopPosition(previous), this.stopPosition(next), position));
            }
        }

        return this.stopColor(last);
    }

    /* Input */

    @Override
    public void resize()
    {
        super.resize();

        this.inner.copy(this.area);
        this.inner.offset(-1);
    }

    private Area handleOf(int index)
    {
        int x = this.inner.x(this.stopPosition(index) / this.range());

        this.handle.set(x - HANDLE_W / 2, this.inner.ey() - 7, HANDLE_W, HANDLE_H);

        return this.handle;
    }

    /** The color whose handle is under the mouse, or -1. */
    private int handleAt(UIContext context)
    {
        for (int i = 0; i < this.stopCount(); i++)
        {
            if (this.handleOf(i).isInside(context))
            {
                return i;
            }
        }

        return -1;
    }

    /** Delete takes out the picked color while the mouse is over the bar. */
    @Override
    protected boolean subKeyPressed(UIContext context)
    {
        if (context.isPressed(InputCodes.KEY_DELETE) && this.area.isInside(context) && this.canRemove() && this.selected >= 0)
        {
            this.removeSelected();

            return true;
        }

        return super.subKeyPressed(context);
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        Area outside = new Area();

        outside.copy(this.area);
        outside.offset(5);

        if (outside.isInside(context) && context.mouseButton == 0)
        {
            for (int i = 0; i < this.stopCount(); i++)
            {
                if (this.handleOf(i).isInside(context))
                {
                    this.dragging = 0;
                    this.lastX = context.mouseX;

                    this.select(i);

                    return true;
                }
            }

            return true;
        }

        return super.subMouseClicked(context);
    }

    @Override
    public boolean subMouseReleased(UIContext context)
    {
        if (this.dragging != -1)
        {
            this.dragEnded();
        }

        this.dragging = -1;

        return super.subMouseReleased(context);
    }

    /* Drawing */

    @Override
    public void render(UIContext context)
    {
        if (this.dragging == 0 && Math.abs(context.mouseX - this.lastX) > DRAG_THRESHOLD)
        {
            this.dragging = 1;
            this.dragStarted();
        }
        else if (this.dragging == 1 && this.selected >= 0 && this.selected < this.stopCount())
        {
            float x = (context.mouseX - this.area.x) / (float) this.area.w * this.range();

            this.selected = this.moveStop(this.selected, MathUtils.clamp(x, 0, this.range()));
        }

        this.area.render(context.batcher, Colors.A100);
        context.batcher.iconArea(Icons.CHECKBOARD, this.inner.x, this.inner.y, this.inner.w, this.inner.h);

        List<Integer> order = this.sortedStops();

        if (!order.isEmpty())
        {
            if (this.cyclic() && order.size() > 1)
            {
                this.renderCyclic(context, order);
            }
            else
            {
                this.renderSegments(context, order);
            }

            this.renderHandles(context, order);
        }

        super.render(context);
    }

    /** The stops by position, first to last. */
    private List<Integer> sortedStops()
    {
        List<Integer> order = new ArrayList<>();

        for (int i = 0; i < this.stopCount(); i++)
        {
            order.add(i);
        }

        order.sort((a, b) -> Float.compare(this.stopPosition(a), this.stopPosition(b)));

        return order;
    }

    /** Solid before the first stop, a gradient between stops, solid after the last. */
    private void renderSegments(UIContext context, List<Integer> order)
    {
        int first = order.get(0);

        if (this.stopPosition(first) > 0)
        {
            context.batcher.box(this.inner.x, this.inner.y, this.inner.x(this.stopPosition(first) / this.range()), this.inner.ey(), this.stopColor(first));
        }

        for (int i = 0; i < order.size(); i++)
        {
            int stop = order.get(i);
            int next = i + 1 < order.size() ? order.get(i + 1) : stop;
            int x1 = this.inner.x(this.stopPosition(stop) / this.range());
            int x2 = this.inner.x((next == stop ? this.range() : this.stopPosition(next)) / this.range());

            context.batcher.gradientHBox(x1, this.inner.y, x2, this.inner.ey(), this.stopColor(stop), this.stopColor(next));
        }
    }

    /** The colors repeat: past the last stop the color goes on to the first one, and before the first it comes from the last. */
    private void renderCyclic(UIContext context, List<Integer> order)
    {
        for (int x = 0; x < this.inner.w; x++)
        {
            float t = (x + 0.5F) / this.inner.w * this.range();

            context.batcher.box(this.inner.x + x, this.inner.y, this.inner.x + x + 1, this.inner.ey(), this.sample(order, t));
        }
    }

    private int sample(List<Integer> order, float t)
    {
        int first = order.get(0);
        int last = order.get(order.size() - 1);
        float firstPosition = this.stopPosition(first);
        float lastPosition = this.stopPosition(last);
        float range = this.range();

        if (t <= firstPosition)
        {
            return blend(this.stopColor(last), this.stopColor(first), span(lastPosition - range, firstPosition, t));
        }

        if (t >= lastPosition)
        {
            return blend(this.stopColor(last), this.stopColor(first), span(lastPosition, firstPosition + range, t));
        }

        for (int i = 1; i < order.size(); i++)
        {
            int previous = order.get(i - 1);
            int next = order.get(i);

            if (t <= this.stopPosition(next))
            {
                return blend(this.stopColor(previous), this.stopColor(next), span(this.stopPosition(previous), this.stopPosition(next), t));
            }
        }

        return this.stopColor(last);
    }

    private static float span(float from, float to, float t)
    {
        return to - from <= 1.0E-6F ? 0F : MathUtils.clamp((t - from) / (to - from), 0F, 1F);
    }

    private static int blend(int a, int b, float t)
    {
        int result = 0;

        for (int shift = 0; shift <= 24; shift += 8)
        {
            int from = (a >>> shift) & 0xFF;
            int to = (b >>> shift) & 0xFF;

            result |= (Math.round(from + (to - from) * t) & 0xFF) << shift;
        }

        return result;
    }

    private void renderHandles(UIContext context, List<Integer> order)
    {
        for (int index : order)
        {
            Area area = this.handleOf(index);

            context.batcher.box(area.x, area.y, area.ex(), area.ey(), this.selected == index ? Colors.WHITE : Colors.A100);
            context.batcher.box(area.x + 1, area.y + 1, area.ex() - 1, area.ey() - 1, this.stopColor(index));
        }
    }
}
