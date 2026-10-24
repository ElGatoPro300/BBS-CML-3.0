package mchorse.bbs_mod.modifiers.types.color;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.color.ColorModifier;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;

import java.util.function.BiConsumer;

/**
 * What the inspectors of the colour modifiers share: trackpads and toggles that write a keyed parameter through the
 * animatable sink in a film or a state, or the stored value in the form editor.
 */
public abstract class UIColorModifierPanel<M extends ColorModifier> extends UIModifierPanel
{
    private final Class<M> type;

    protected M color;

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

        this.wireAnimatableTrackpad(trackpad);

        return trackpad;
    }

    protected UIToggle boolToggle(IKey label, String param, BiConsumer<M, Boolean> write)
    {
        return new UIToggle(label, false, (b) ->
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
        });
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
