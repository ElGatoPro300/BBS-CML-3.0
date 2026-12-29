package mchorse.bbs_mod.modifiers.types.sound;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UISoundOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.Function;

/** Inspector for {@link SoundModifier}: what it listens to, and how much each axis moves with it. */
public class UISoundModifierPanel extends UIModifierPanel
{
    public final UIButton source;
    public final UICirculate band;
    public final UITrackpad smoothing;
    public final UITrackpad threshold;
    public final UITrackpad strengthX;
    public final UITrackpad strengthY;
    public final UITrackpad strengthZ;

    private SoundModifier sound;

    public UISoundModifierPanel()
    {
        this.source = new UIButton(UIKeys.FORMS_EDITORS_MODIFIERS_SOUND_SOURCE_ALL, (button) -> this.pickSource());
        this.source.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("sound.source"));
        this.band = new UICirculate((button) ->
        {
            if (this.sound != null)
            {
                this.sound.band.set(button.getValue());
            }
        });
        this.band.addLabel(UIKeys.FORMS_EDITORS_MODIFIERS_SOUND_BAND_ALL);
        this.band.addLabel(UIKeys.FORMS_EDITORS_MODIFIERS_SOUND_BAND_LOW);
        this.band.addLabel(UIKeys.FORMS_EDITORS_MODIFIERS_SOUND_BAND_MID);
        this.band.addLabel(UIKeys.FORMS_EDITORS_MODIFIERS_SOUND_BAND_HIGH);
        this.band.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("sound.band"));
        this.smoothing = this.createKeyed("smoothing", "smoothing", (sound) -> sound.smoothing);
        this.smoothing.limit(0D, 1D).values(0.05D, 0.01D, 0.1D);
        this.threshold = this.createKeyed("threshold", "threshold", (sound) -> sound.threshold);
        this.threshold.limit(0D, 1D).values(0.05D, 0.01D, 0.1D);
        this.strengthX = this.createKeyed("strength_x", "strength", (sound) -> sound.strengthX);
        this.strengthX.textbox.setColor(Colors.RED);
        this.strengthY = this.createKeyed("strength_y", "strength", (sound) -> sound.strengthY);
        this.strengthY.textbox.setColor(Colors.GREEN);
        this.strengthZ = this.createKeyed("strength_z", "strength", (sound) -> sound.strengthZ);
        this.strengthZ.textbox.setColor(Colors.BLUE);

        this.mountLayout();
    }

    /** A number that is keyed at the playhead in a film, and stored in the form editor. */
    private UITrackpad createKeyed(String id, String tip, Function<SoundModifier, ValueFloat> value)
    {
        UITrackpad trackpad = new UITrackpad((number) ->
        {
            if (this.sound == null)
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeFloat(id, number.floatValue());
            }
            else
            {
                value.apply(this.sound).set(number.floatValue());
            }
        });

        trackpad.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("sound." + tip));
        this.wireAnimatableTrackpad(trackpad, id);

        return trackpad;
    }

    private void pickSource()
    {
        if (this.sound != null)
        {
            SoundModifier target = this.sound;
            UISoundOverlayPanel panel = new UISoundOverlayPanel((link) ->
            {
                target.source.set(link);
                this.fillSource();
            }, this.getContext());

            UIOverlay.addOverlay(this.getContext(), panel.set(target.source.get()), 0.62F, 0.72F);
        }
    }

    private void fillSource()
    {
        Link link = this.sound == null ? null : this.sound.source.get();

        this.source.label = link == null ? UIKeys.FORMS_EDITORS_MODIFIERS_SOUND_SOURCE_ALL : IKey.constant(StringUtils.fileName(link.path));
    }

    @Override
    protected void addTypeControls()
    {
        this.addTypeControl(UIModifierSections.section(
            "sound.source", UIKeys.FORMS_EDITORS_MODIFIERS_SOUND_SOURCE, true,
            this.source,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_SOUND_BAND, this.band),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_SOUND_SMOOTHING, this.smoothing),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_SOUND_THRESHOLD, this.threshold)
        ));
        this.addTypeControl(UIModifierSections.section(
            "sound.strength", UIKeys.FORMS_EDITORS_MODIFIERS_SOUND_STRENGTH, true,
            UI.row(this.strengthX, this.strengthY, this.strengthZ)
        ));
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.sound = modifier instanceof SoundModifier sound ? sound : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.sound == null)
        {
            return;
        }

        this.fillSource();
        this.band.setValue(this.sound.band.get());
        this.smoothing.setValue(this.read(this.sound.smoothing));
        this.threshold.setValue(this.read(this.sound.threshold));
        this.strengthX.setValue(this.read(this.sound.strengthX));
        this.strengthY.setValue(this.read(this.sound.strengthY));
        this.strengthZ.setValue(this.read(this.sound.strengthZ));
    }

    private float read(ValueFloat value)
    {
        return this.animatableSink == null ? value.get() : this.animatableSink.readFloat(value.getId(), value.get());
    }
}
