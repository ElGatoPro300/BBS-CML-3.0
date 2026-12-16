package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.film.capture.nbt.NbtTrackValue;
import mchorse.bbs_mod.film.capture.nbt.NbtValueKind;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

/**
 * Edits a keyframe of the track of an NBT key: whether the key is in the NBT from that tick, and its value. The value is
 * edited as the kind of the key says (a number or a text); the kind is the one the key was recorded with.
 */
public class UINbtTrackValueKeyframeFactory extends UIKeyframeFactory<NbtTrackValue>
{
    private final UIToggle present;
    private UITrackpad number;
    private UITextbox text;

    public UINbtTrackValueKeyframeFactory(Keyframe<NbtTrackValue> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        NbtTrackValue value = keyframe.getValue();

        this.present = new UIToggle(UIKeys.KEYFRAMES_NBT_PRESENT, (b) -> this.setValue(this.current().with(b.getValue())));
        this.present.setValue(value.enabled());
        this.scroll.add(this.present);

        if (value.kind() == NbtValueKind.STRING || value.kind() == NbtValueKind.COMPLEX)
        {
            this.text = new UITextbox(100000, (t) -> this.setValue(new NbtTrackValue(this.current().enabled(), this.current().kind(), t)));
            this.text.setText(value.payload().toString());
            this.scroll.add(this.text);

            return;
        }

        this.number = new UITrackpad((v) -> this.setValue(this.withNumber(v)));
        this.number.setValue(((Number) value.payload()).doubleValue());

        if (value.isCount())
        {
            this.number.integer();
        }

        this.scroll.add(this.number);
    }

    /** The value of the keyframe now: the others were set from it. */
    private NbtTrackValue current()
    {
        return this.keyframe.getValue();
    }

    private NbtTrackValue withNumber(double number)
    {
        NbtTrackValue value = this.current();
        Object payload;

        switch (value.kind())
        {
            case LONG:
                payload = (long) number;
                break;
            case FLOAT:
                payload = (float) number;
                break;
            case DOUBLE:
                payload = number;
                break;
            default:
                payload = (int) number;
        }

        return new NbtTrackValue(value.enabled(), value.kind(), payload);
    }
}
