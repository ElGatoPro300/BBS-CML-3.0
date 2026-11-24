package mchorse.bbs_mod.ui.particles.utils;

import mchorse.bbs_mod.math.Constant;
import mchorse.bbs_mod.math.molang.expressions.MolangValue;
import mchorse.bbs_mod.particles.components.appearance.colors.Gradient;
import mchorse.bbs_mod.particles.components.appearance.colors.Solid;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UIGradientBar;
import mchorse.bbs_mod.ui.particles.sections.UIParticleSchemeSection;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;

/**
 * The gradient of the tint of a particle: the bar of {@link UIGradientBar} over a {@link Gradient}, whose stops are kept sorted by position,
 * with the color field that edits the picked stop.
 */
public class UIGradientEditor extends UIGradientBar
{
    private UIParticleSchemeSection section;
    private UIColor color;

    private Gradient gradient;

    private Color c = new Color();

    public UIGradientEditor(UIParticleSchemeSection section, UIColor color)
    {
        super();

        this.section = section;
        this.color = color;
    }

    private Color fillColor(Solid solid)
    {
        this.c.r = (float) solid.r.get();
        this.c.g = (float) solid.g.get();
        this.c.b = (float) solid.b.get();
        this.c.a = (float) solid.a.get();

        return this.c;
    }

    private Gradient.ColorStop current()
    {
        return this.gradient == null || this.selected() < 0 || this.selected() >= this.gradient.stops.size() ? null : this.gradient.stops.get(this.selected());
    }

    public void setColor(int color)
    {
        Gradient.ColorStop current = this.current();

        if (current == null)
        {
            return;
        }

        this.c.set(color);

        ((MolangValue) current.color.r).expression.set(this.c.r);
        ((MolangValue) current.color.g).expression.set(this.c.g);
        ((MolangValue) current.color.b).expression.set(this.c.b);
        ((MolangValue) current.color.a).expression.set(this.c.a);
    }

    public void setGradient(Gradient gradient)
    {
        this.gradient = gradient;

        if (this.gradient.stops.isEmpty())
        {
            this.gradient.stops.add(new Gradient.ColorStop(0, new Solid()));
        }

        this.select(0);
    }

    @Override
    protected int stopCount()
    {
        return this.gradient == null ? 0 : this.gradient.stops.size();
    }

    @Override
    protected int stopColor(int index)
    {
        return this.fillColor(this.gradient.stops.get(index).color).getARGBColor();
    }

    @Override
    protected float stopPosition(int index)
    {
        return this.gradient.stops.get(index).stop;
    }

    @Override
    protected float range()
    {
        return this.gradient.range;
    }

    @Override
    protected int moveStop(int index, float position)
    {
        Gradient.ColorStop stop = this.gradient.stops.get(index);

        stop.stop = position;
        this.gradient.sort();

        return this.gradient.stops.indexOf(stop);
    }

    @Override
    protected void addStop(float position)
    {
        Solid color = new Solid();
        Gradient.ColorStop stop = new Gradient.ColorStop(position, color);

        color.r = new MolangValue(null, new Constant(1F));
        color.g = new MolangValue(null, new Constant(1F));
        color.b = new MolangValue(null, new Constant(1F));
        color.a = new MolangValue(null, new Constant(1F));

        this.gradient.stops.add(stop);
        this.gradient.sort();

        this.select(this.gradient.stops.indexOf(stop));
    }

    @Override
    protected void removeStop(int index)
    {
        this.gradient.stops.remove(index);

        this.select(MathUtils.clamp(index, 0, this.gradient.stops.size() - 1));
    }

    @Override
    protected boolean canRemove()
    {
        return this.gradient != null && this.gradient.stops.size() > 1;
    }

    @Override
    protected void stopPicked(int index)
    {
        this.color.setColor(this.fillColor(this.gradient.stops.get(index).color).getARGBColor());
    }

    @Override
    protected void dragEnded()
    {
        this.section.dirty();
    }
}
