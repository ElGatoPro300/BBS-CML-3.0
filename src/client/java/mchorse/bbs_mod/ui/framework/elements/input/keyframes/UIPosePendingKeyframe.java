package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.PendingKeyframe;

import java.util.function.Consumer;
import java.util.function.IntSupplier;

/** Owns transient pose editing and its timeline marker, without registering serialized channels. */
public final class UIPosePendingKeyframe
{
    private final UIKeyframes view;
    private PendingKeyframe pending;
    private UIKeyframeSheet sheet;
    private IntSupplier cursor;
    private int timelineTick;
    private boolean requirePreference;
    private UIKeyframeFactory controls;

    public UIPosePendingKeyframe(UIKeyframes view)
    {
        this.view = view;
    }

    public Keyframe prepare(UIKeyframeSheet sheet, int timelineTick, float localTick, IntSupplier cursor)
    {
        return this.prepare(sheet, timelineTick, localTick, cursor, true);
    }

    public Keyframe prepare(UIKeyframeSheet sheet, int timelineTick, float localTick, IntSupplier cursor, boolean requirePreference)
    {
        KeyframeChannel sample = new KeyframeChannel(sheet.id, sheet.channel.getFactory());

        sample.fromData(sheet.channel.toData());
        Object value = sample.interpolate(localTick);

        if (value == null)
        {
            value = sheet.property == null || sheet.isBoneTrack ? sheet.channel.getFactory().createEmpty() : sheet.property.get();
        }

        this.pending = new PendingKeyframe(sheet.channel, localTick, value);
        this.sheet = sheet;
        this.timelineTick = timelineTick;
        this.cursor = cursor;
        this.requirePreference = requirePreference;

        return this.pending.frame();
    }

    public void resetBaseline()
    {
        if (this.pending != null)
        {
            this.pending.resetBaseline();
        }
    }

    public void clear()
    {
        this.pending = null;
        this.sheet = null;
        this.cursor = null;
        this.controls = null;
    }

    public void picked(Keyframe frame)
    {
        if (this.pending != null && frame != this.pending.frame())
        {
            this.clear();
        }
    }

    public void validate()
    {
        if (this.pending != null && (this.requirePreference && !BBSSettings.posePreKeyframes.get() || this.cursor.getAsInt() != this.timelineTick))
        {
            this.clear();
            this.view.pickKeyframe(null);
        }
    }

    public boolean edit(Keyframe frame, Consumer mutation)
    {
        this.validate();

        if (this.pending == null || this.pending.frame() != frame)
        {
            return false;
        }

        this.pending.edit(mutation);
        this.sheet.selection.clear();
        this.configure(this.controls);

        if (this.pending.committed())
        {
            this.sheet.selection.add(frame);
        }

        return true;
    }

    public boolean shows(UIKeyframeSheet sheet)
    {
        return this.pending != null && !this.pending.committed() && this.sheet == sheet;
    }

    public float tick()
    {
        return this.pending.frame().getTick();
    }

    public void configure(UIKeyframeFactory factory)
    {
        if (this.pending != null && factory != null && factory.getKeyframe() == this.pending.frame())
        {
            this.controls = factory;
            boolean enabled = this.pending.committed();

            factory.tick.setEnabled(enabled);
            factory.duration.setEnabled(enabled);
            factory.interp.setEnabled(enabled);
            factory.shape.setEnabled(enabled);
            factory.color.setEnabled(enabled);
        }
    }

    public void applyPreview(FormProperties properties, Form form)
    {
        if (this.pending != null && !this.pending.committed())
        {
            KeyframeChannel preview = new KeyframeChannel(this.sheet.id, this.sheet.channel.getFactory());

            preview.insert(this.pending.frame().getTick(), this.pending.frame().getValue());
            properties.applyPreviewProperty(form, preview, this.pending.frame().getTick());
        }
    }
}
