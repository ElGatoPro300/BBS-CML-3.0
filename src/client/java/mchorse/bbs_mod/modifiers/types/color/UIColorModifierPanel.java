package mchorse.bbs_mod.modifiers.types.color;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.color.ColorModifier;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.utils.Direction;

import java.util.function.BiConsumer;

/**
 * What the inspectors of the colour modifiers share: trackpads and toggles that write a keyed parameter through the
 * animatable sink in a film or a state, or the stored value in the form editor.
 */
public abstract class UIColorModifierPanel<M extends ColorModifier> extends UIModifierPanel
{
    private final Class<M> type;

    protected M color;

    private boolean suppressColorSync;

    protected UIColorModifierPanel(Class<M> type)
    {
        super();

        this.type = type;
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.color = this.type.isInstance(modifier) ? this.type.cast(modifier) : null;

        super.fill(modifier);
    }

    protected UITrackpad floatTrackpad(String param, BiConsumer<M, Float> write)
    {
        UITrackpad trackpad = new UITrackpad((v) ->
        {
            if (this.color == null)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeFloat(param, v.floatValue());
            }
            else
            {
                write.accept(this.color, v.floatValue());
            }
        });

        this.wireAnimatableTrackpad(trackpad, param);

        return trackpad;
    }

    protected UIToggle boolToggle(IKey label, String param, BiConsumer<M, Boolean> write)
    {
        return this.keyedParams(new UIToggle(label, false, (b) ->
        {
            if (this.color == null)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeBoolean(param, b.getValue());
            }
            else
            {
                write.accept(this.color, b.getValue());
            }
        }), param);
    }

    /** A picker for the colour of a modifier that has {@code color_r}, {@code color_g} and {@code color_b}. */
    protected UIColor rgbPicker()
    {
        UIColor picker = new UIColor((rgb) -> this.writeRgb(rgb));

        picker.picker.gesture(this::beginGesture, this::endGesture);

        picker.direction(Direction.LEFT);
        this.keyedParams(picker, "color_r", "color_g", "color_b");

        return picker;
    }

    /** Shows the colour of the modifier in the picker, without writing it back. */
    protected void fillRgb(UIColor picker, float red, float green, float blue)
    {
        this.suppressColorSync = true;

        try
        {
            picker.setColor(
                channel(this.read("color_r", red)) << 16 | channel(this.read("color_g", green)) << 8 | channel(this.read("color_b", blue))
            );
        }
        finally
        {
            this.suppressColorSync = false;
        }
    }

    /** Stores the colour on the modifier (the form editor). */
    protected void storeRgb(M modifier, float red, float green, float blue)
    {
        /* Only the panels with a colour picker override it */
    }

    private void writeRgb(int rgb)
    {
        if (this.suppressColorSync || this.color == null)
        {
            return;
        }

        float r = (rgb >> 16 & 255) / 255F;
        float g = (rgb >> 8 & 255) / 255F;
        float b = (rgb & 255) / 255F;

        if (this.animatableSink != null)
        {
            this.oneStep(() ->
            {
                this.animatableSink.writeFloat("color_r", r);
                this.animatableSink.writeFloat("color_g", g);
                this.animatableSink.writeFloat("color_b", b);
            });
        }
        else
        {
            this.storeRgb(this.color, r, g, b);
        }
    }

    private static int channel(float value)
    {
        return Math.round(Math.max(0F, Math.min(1F, value)) * 255F);
    }

    protected float read(String param, float stored)
    {
        return this.animatableSink != null ? this.animatableSink.readFloat(param, stored) : stored;
    }

    protected boolean readFlag(String param, boolean stored)
    {
        return this.animatableSink != null ? this.animatableSink.readBoolean(param, stored) : stored;
    }
}
