package mchorse.bbs_mod.modifiers.types.overlay;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.overlay.TransitionTextureMode;
import mchorse.bbs_mod.modifiers.overlay.TransitionTextureModifier;
import mchorse.bbs_mod.modifiers.overlay.TransitionTextureVariables;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.Direction;

import java.util.function.BiConsumer;
import java.util.function.Function;

/** Inspector of {@link TransitionTextureModifier}: how the transition goes, and what a Texture Overlay has. */
public class UITransitionTextureModifierPanel extends UIOverlayTextureModifierPanel
{
    private final UICirculate mode;
    private final UIToggle reverse;
    private final UITrackpad blockSize;
    private final UIToggle flash;
    private final UIColor flashColor;
    private final UIToggle pbrGlow;
    private final UITrackpad pbrGlowStrength;
    private final UICirculate pbrFormat;

    /* The picker reports the color it is shown too, which is not a change */
    private boolean showingColor;

    public UITransitionTextureModifierPanel()
    {
        super(false);

        this.mode = this.choice("mode", TransitionTextureMode.OPTIONS.toArray(String[]::new), (m) -> m.mode);
        this.reverse = this.toggle("reverse", (m, v) -> m.reverse.set(v));
        this.blockSize = this.trackpad("block_size", (m) -> m.blockSize);
        this.blockSize.integer().limit(1D, 64D).values(1D, 1D, 4D);
        this.flash = this.toggle("flash", (m, v) -> m.flash.set(v));
        this.flashColor = new UIColor(this::writeColor);
        this.flashColor.direction(Direction.LEFT);
        this.flashColor.tooltip(description("flash_color"));
        this.pbrGlow = this.toggle("pbr_glow", (m, v) -> m.pbrGlow.set(v));
        this.pbrGlowStrength = this.trackpad("pbr_glow_strength", (m) -> m.pbrGlowStrength);
        this.pbrGlowStrength.limit(0D, 2D).values(0.05D, 0.01D, 0.1D);
        this.pbrFormat = this.choice("pbr_format", TransitionTextureVariables.PBR_FORMATS.toArray(String[]::new), (m) -> m.pbrFormat);

        this.mountLayout();
    }

    @Override
    protected void addTypeControls()
    {
        this.addTypeControl(UI.labelRow(label("mode"), this.mode));
        this.addTypeControl(this.reverse);
        this.addTypeControl(UI.labelRow(label("block_size"), this.blockSize));
        this.addTypeControl(this.flash);
        this.addTypeControl(UI.labelRow(label("flash_color"), this.flashColor));
        this.addTypeControl(this.pbrGlow);
        this.addTypeControl(UI.labelRow(label("pbr_glow_strength"), this.pbrGlowStrength));
        this.addTypeControl(UI.labelRow(label("pbr_format"), this.pbrFormat));

        super.addTypeControls();
    }

    @Override
    protected void fillTypeFields()
    {
        super.fillTypeFields();

        if (!(this.modifier instanceof TransitionTextureModifier transition))
        {
            return;
        }

        this.mode.setValue(this.readChoice("mode", transition.mode.get()));
        this.reverse.setValue(this.readFlag("reverse", transition.reverse.get()));
        this.blockSize.setValue(Math.round(this.read("block_size", transition.blockSize.get())));
        this.flash.setValue(this.readFlag("flash", transition.flash.get()));
        this.pbrGlow.setValue(this.readFlag("pbr_glow", transition.pbrGlow.get()));
        this.pbrGlowStrength.setValue(this.read("pbr_glow_strength", transition.pbrGlowStrength.get()));
        this.pbrFormat.setValue(this.readChoice("pbr_format", transition.pbrFormat.get()));

        this.showingColor = true;

        try
        {
            this.flashColor.setColor(
                channel(this.read("flash_r", transition.flashR.get())) << 16
                    | channel(this.read("flash_g", transition.flashG.get())) << 8
                    | channel(this.read("flash_b", transition.flashB.get()))
            );
        }
        finally
        {
            this.showingColor = false;
        }
    }

    /** A choice among options, kept as the index of the option. */
    private UICirculate choice(String param, String[] options, Function<TransitionTextureModifier, ValueFloat> value)
    {
        UICirculate button = new UICirculate((b) -> this.writeFloat(param, b.getValue(), value));

        for (String option : options)
        {
            button.addLabel(label(param + "." + option));
        }

        button.tooltip(description(param));

        return button;
    }

    private UITrackpad trackpad(String param, Function<TransitionTextureModifier, ValueFloat> value)
    {
        UITrackpad trackpad = new UITrackpad((v) -> this.writeFloat(param, v.floatValue(), value));

        this.wireAnimatableTrackpad(trackpad, param);
        trackpad.tooltip(description(param));

        return trackpad;
    }

    private UIToggle toggle(String param, BiConsumer<TransitionTextureModifier, Boolean> write)
    {
        UIToggle toggle = new UIToggle(label(param), false, (b) ->
        {
            if (!(this.modifier instanceof TransitionTextureModifier transition))
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeBoolean(param, b.getValue());
            }
            else
            {
                write.accept(transition, b.getValue());
            }
        });

        toggle.tooltip(description(param));

        return toggle;
    }

    private void writeFloat(String param, float number, Function<TransitionTextureModifier, ValueFloat> value)
    {
        if (!(this.modifier instanceof TransitionTextureModifier transition))
        {
            return;
        }

        if (this.animatableSink != null)
        {
            this.animatableSink.writeFloat(param, number);
        }
        else
        {
            value.apply(transition).set(number);
        }
    }

    private void writeColor(int rgb)
    {
        if (this.showingColor)
        {
            return;
        }

        this.writeFloat("flash_r", (rgb >> 16 & 255) / 255F, (m) -> m.flashR);
        this.writeFloat("flash_g", (rgb >> 8 & 255) / 255F, (m) -> m.flashG);
        this.writeFloat("flash_b", (rgb & 255) / 255F, (m) -> m.flashB);
    }

    private float read(String param, float stored)
    {
        return this.animatableSink == null ? stored : this.animatableSink.readFloat(param, stored);
    }

    private int readChoice(String param, float stored)
    {
        return this.animatableSink == null ? Math.round(stored) : this.animatableSink.readChoice(param, Math.round(stored));
    }

    private boolean readFlag(String param, boolean stored)
    {
        return this.animatableSink == null ? stored : this.animatableSink.readBoolean(param, stored);
    }

    private static int channel(float value)
    {
        return Math.round(Math.max(0F, Math.min(1F, value)) * 255F);
    }

    private static IKey label(String id)
    {
        return UIKeys.FORMS_EDITORS_MODIFIERS_TRANSITION_TEXTURE.get(id);
    }

    private static IKey description(String param)
    {
        return L10n.lang("bbs.ui.forms.editors.modifiers.var.transition_texture." + param + ".description");
    }
}
