package mchorse.bbs_mod.modifiers.types.particleeffects;

import mchorse.bbs_mod.modifiers.particleeffects.AgeGradient;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsModifier;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UIGradientBar;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.utils.Direction;

import java.util.ArrayList;
import java.util.List;

/**
 * The gradient by age of a Particle effects modifier in its inspector: a switch, and when it is on a bar that shows the gradient with its
 * colours as handles (drag one to move it; right click adds a colour at the mouse or removes the picked one) with the colour and the
 * position of the picked one. The stops are stored with the modifier, not keyed. The position is the part of the life of a particle, from
 * 0 at its birth to 1 at its end.
 */
final class UIAgeGradientEditor
{
    /** What the editor needs of the panel it is in. */
    interface Host
    {
        /** The switch was changed or the editor bound: the rows of the bar are to be shown or left out of their section. */
        void switched();

        /** A change that takes several writes (a drag, a colour picker) is one step of undo between these two. */
        void beginGesture();

        void endGesture();
    }

    private final Host host;
    private final UIToggle enabled;
    private final Bar bar = new Bar();
    private final UIColor color;
    private final UITrackpad position;
    private final UIElement pickerRow;

    private ParticleEffectsModifier modifier;
    private List<AgeGradient.Stop> stops = new ArrayList<>();
    private boolean filling;

    /** The bar of the gradient: the stops the modifier stores. */
    private final class Bar extends UIGradientBar
    {
        @Override
        protected int stopCount()
        {
            return UIAgeGradientEditor.this.stops.size();
        }

        @Override
        protected int stopColor(int index)
        {
            return UIAgeGradientEditor.this.stops.get(index).argb();
        }

        @Override
        protected float stopPosition(int index)
        {
            return UIAgeGradientEditor.this.stops.get(index).position();
        }

        @Override
        protected float range()
        {
            return 1F;
        }

        @Override
        protected int moveStop(int index, float position)
        {
            UIAgeGradientEditor.this.set(index, position, UIAgeGradientEditor.this.stops.get(index).argb());
            UIAgeGradientEditor.this.position.setValue(position);

            return index;
        }

        @Override
        protected void addStop(float position)
        {
            if (UIAgeGradientEditor.this.stops.size() < AgeGradient.MAX_STOPS)
            {
                UIAgeGradientEditor.this.stops.add(new AgeGradient.Stop(position, this.colorAt(position)));
                UIAgeGradientEditor.this.write();
                this.select(UIAgeGradientEditor.this.stops.size() - 1);
            }
        }

        @Override
        protected void removeStop(int index)
        {
            UIAgeGradientEditor.this.stops.remove(index);
            UIAgeGradientEditor.this.write();
            this.select(Math.min(index, UIAgeGradientEditor.this.stops.size() - 1));
        }

        @Override
        protected boolean canRemove()
        {
            return UIAgeGradientEditor.this.stops.size() > AgeGradient.MIN_STOPS;
        }

        @Override
        protected void stopPicked(int index)
        {
            UIAgeGradientEditor.this.show(index);
        }

        @Override
        protected void dragStarted()
        {
            UIAgeGradientEditor.this.host.beginGesture();
        }

        @Override
        protected void dragEnded()
        {
            UIAgeGradientEditor.this.host.endGesture();
        }
    }

    UIAgeGradientEditor(Host host)
    {
        this.host = host;
        this.enabled = new UIToggle(ParticleEffectsLabels.own("age_gradient"), false, (b) ->
        {
            if (this.modifier != null && !this.filling)
            {
                this.modifier.ageGradient.set(b.getValue());
                this.host.switched();
            }
        });
        this.enabled.tooltip(ParticleEffectsLabels.tip("age_gradient"));

        this.color = new UIColor((argb) ->
        {
            int picked = this.bar.selected();

            if (!this.filling && picked >= 0 && picked < this.stops.size())
            {
                this.set(picked, this.stops.get(picked).position(), argb);
            }
        }).withAlpha();
        this.color.picker.gesture(this.host::beginGesture, this.host::endGesture);
        this.color.direction(Direction.LEFT);
        this.color.tooltip(ParticleEffectsLabels.tip("age_gradient_color"));

        this.position = new UITrackpad((v) ->
        {
            int picked = this.bar.selected();

            if (!this.filling && picked >= 0 && picked < this.stops.size())
            {
                this.set(picked, v.floatValue(), this.stops.get(picked).argb());
            }
        });
        this.position.limit(0D, 1D);
        /* The positions run from 0 to 1: a drag of the field moves a colour in small steps */
        this.position.values(0.05D, 0.01D, 0.25D);
        this.position.tooltip(ParticleEffectsLabels.tip("age_gradient_position"));
        this.position.w(64);

        this.pickerRow = UI.row(2, 0, UIConstants.CONTROL_HEIGHT, this.color, this.position);
    }

    /** The switch: always a row of the section it is in. */
    UIElement switchRow()
    {
        return this.enabled;
    }

    /** The bar and the row of the picked colour: rows of the same section, only while the gradient is on. */
    UIElement[] gradientRows()
    {
        return new UIElement[] {this.bar, this.pickerRow};
    }

    boolean isGradientRow(UIElement row)
    {
        return row == this.bar || row == this.pickerRow;
    }

    boolean isOn()
    {
        return this.modifier != null && this.modifier.ageGradient.get();
    }

    void bind(ParticleEffectsModifier modifier)
    {
        this.modifier = modifier;
        this.stops = new ArrayList<>(AgeGradient.parseStops(modifier.ageGradientStops.get()));

        if (this.stops.size() < AgeGradient.MIN_STOPS)
        {
            this.stops = new ArrayList<>(AgeGradient.parseStops(AgeGradient.DEFAULT));
        }

        this.filling = true;
        this.enabled.setValue(modifier.ageGradient.get());
        this.filling = false;
        this.host.switched();
        this.bar.select(Math.min(Math.max(0, this.bar.selected()), this.stops.size() - 1));
    }

    private void show(int index)
    {
        this.filling = true;
        this.color.setColor(this.stops.get(index).argb());
        this.position.setValue(this.stops.get(index).position());
        this.filling = false;
    }

    private void set(int index, float position, int argb)
    {
        this.stops.set(index, new AgeGradient.Stop(position, argb));
        this.write();
    }

    private void write()
    {
        if (this.modifier != null)
        {
            this.modifier.ageGradientStops.set(AgeGradient.format(this.stops));
        }
    }
}
