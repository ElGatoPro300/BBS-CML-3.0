package mchorse.bbs_mod.modifiers.types.outline;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.outline.OutlineModifier;
import mchorse.bbs_mod.modifiers.outline.OutlineStyle;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.Direction;

import java.util.function.BiConsumer;

/**
 * Inspector for {@link OutlineModifier}: color, thickness and the animated rainbow. In a film or an animation state the
 * values are keyed through the animatable sink; in the form editor they are stored on the modifier.
 */
public class UIOutlineModifierPanel extends UIModifierPanel
{
    public final UIColor color;
    public final UITrackpad thickness;
    public final UIToggle rainbow;
    public final UITrackpad rainbowSpeed;
    public final UITrackpad rainbowScale;
    public final UIToggle deterministic;

    private OutlineModifier outline;
    private boolean suppressColorSync;

    public UIOutlineModifierPanel()
    {
        this.color = new UIColor((c) -> this.writeColor(c)).withAlpha();
        this.color.direction(Direction.LEFT);

        this.thickness = this.floatTrackpad("thickness", (m, v) -> m.thickness.set(v));
        this.thickness.limit(0D, OutlineStyle.MAX_THICKNESS);

        this.rainbow = new UIToggle(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_RAINBOW, false, (b) ->
        {
            if (this.outline == null)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeBoolean("rainbow", b.getValue());
            }
            else
            {
                this.outline.rainbow.set(b.getValue());
            }
        });

        this.rainbowSpeed = this.floatTrackpad("rainbow_speed", (m, v) -> m.rainbowSpeed.set(v));
        this.rainbowSpeed.limit(0D, OutlineStyle.MAX_SPEED);

        this.rainbowScale = this.floatTrackpad("rainbow_scale", (m, v) -> m.rainbowScale.set(v));
        this.rainbowScale.limit(OutlineStyle.MIN_SCALE, OutlineStyle.MAX_SCALE);

        /* Keyed like the rainbow: held between keys */
        this.deterministic = new UIToggle(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_DETERMINISTIC, true, (b) ->
        {
            if (this.outline == null)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeBoolean("deterministic", b.getValue());
            }
            else
            {
                this.outline.deterministic.set(b.getValue());
            }
        });

        /* A tip on every option */
        this.color.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_TIP.get("color"));
        this.thickness.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_TIP.get("thickness"));
        this.rainbow.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_TIP.get("rainbow"));
        this.rainbowSpeed.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_TIP.get("rainbow_speed"));
        this.rainbowScale.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_TIP.get("rainbow_scale"));
        this.deterministic.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_TIP.get("deterministic"));

        this.mountLayout();
    }

    private UITrackpad floatTrackpad(String param, BiConsumer<OutlineModifier, Float> write)
    {
        UITrackpad trackpad = new UITrackpad((v) ->
        {
            if (this.outline == null)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeFloat(param, v.floatValue());
            }
            else
            {
                write.accept(this.outline, v.floatValue());
            }
        });

        this.wireAnimatableTrackpad(trackpad, param);

        return trackpad;
    }

    @Override
    protected void addTypeControls()
    {
        this.addTypeControl(UIModifierSections.section(
            "outline.style", UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_SECTION, true,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_COLOR, this.color),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_THICKNESS, this.thickness),
            this.rainbow,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_RAINBOW_SPEED, this.rainbowSpeed),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_OUTLINE_RAINBOW_SCALE, this.rainbowScale),
            this.deterministic
        ));
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.outline = modifier instanceof OutlineModifier ? (OutlineModifier) modifier : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.outline == null)
        {
            return;
        }

        this.suppressColorSync = true;

        try
        {
            this.color.setColor(this.readColor());
        }
        finally
        {
            this.suppressColorSync = false;
        }

        this.thickness.setValue(this.read("thickness", this.outline.thickness.get()));
        this.rainbow.setValue(this.animatableSink != null ? this.animatableSink.readBoolean("rainbow", this.outline.rainbow.get()) : this.outline.rainbow.get());
        this.rainbowSpeed.setValue(this.read("rainbow_speed", this.outline.rainbowSpeed.get()));
        this.rainbowScale.setValue(this.read("rainbow_scale", this.outline.rainbowScale.get()));
        this.deterministic.setValue(this.animatableSink != null ? this.animatableSink.readBoolean("deterministic", this.outline.deterministic.get()) : this.outline.deterministic.get());
    }

    private float read(String param, float stored)
    {
        return this.animatableSink != null ? this.animatableSink.readFloat(param, stored) : stored;
    }

    private int readColor()
    {
        float r = this.read("color_r", this.outline.colorR.get());
        float g = this.read("color_g", this.outline.colorG.get());
        float b = this.read("color_b", this.outline.colorB.get());
        float a = this.read("color_a", this.outline.colorA.get());

        return channel(a) << 24 | channel(r) << 16 | channel(g) << 8 | channel(b);
    }

    private static int channel(float value)
    {
        return Math.round(Math.max(0F, Math.min(1F, value)) * 255F);
    }

    private void writeColor(int argb)
    {
        if (this.suppressColorSync || this.outline == null)
        {
            return;
        }

        float a = (argb >>> 24 & 255) / 255F;
        float r = (argb >> 16 & 255) / 255F;
        float g = (argb >> 8 & 255) / 255F;
        float b = (argb & 255) / 255F;

        if (this.animatableSink != null)
        {
            this.animatableSink.writeFloat("color_r", r);
            this.animatableSink.writeFloat("color_g", g);
            this.animatableSink.writeFloat("color_b", b);
            this.animatableSink.writeFloat("color_a", a);
        }
        else
        {
            this.outline.setColor(argb);
        }
    }
}
