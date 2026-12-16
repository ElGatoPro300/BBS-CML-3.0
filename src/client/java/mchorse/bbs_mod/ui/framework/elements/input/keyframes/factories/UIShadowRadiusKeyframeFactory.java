package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import org.joml.Vector2f;

/** The two radii of a shadow keyframe, which change together while they are linked. */
public class UIShadowRadiusKeyframeFactory extends UIKeyframeFactory<Vector2f>
{
    private final UITrackpad x;
    private final UITrackpad z;
    private final UIIcon link;
    private boolean linked;

    public UIShadowRadiusKeyframeFactory(Keyframe<Vector2f> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        Vector2f value = keyframe.getValue();

        this.linked = value.x == value.y;
        this.x = new UITrackpad((v) -> this.change(v.floatValue(), true));
        this.x.limit(0D).tooltip(UIKeys.FILM_REPLAY_SHADOW_SIZE);
        this.x.textbox.setColor(Colors.RED);
        this.x.setValue(value.x);
        this.z = new UITrackpad((v) -> this.change(v.floatValue(), false));
        this.z.limit(0D).tooltip(UIKeys.FILM_REPLAY_SHADOW_SIZE_Z);
        this.z.textbox.setColor(Colors.BLUE);
        this.z.setValue(value.y);
        this.link = new UIIcon(Icons.LINK, (b) -> this.toggleLink());
        this.link.tooltip(UIKeys.FILM_REPLAY_SHADOW_SIZE_LINK);
        this.link.iconColor(Colors.GRAY).activeColor(Colors.A100 + Colors.ACTIVE);
        this.link.active(this.linked);

        this.scroll.add(UI.row(this.x, this.link, this.z));
    }

    private void change(float value, boolean alongX)
    {
        if (this.linked)
        {
            this.x.setValue(value);
            this.z.setValue(value);
        }

        this.setValue(new Vector2f((float) this.x.getValue(), (float) this.z.getValue()));
    }

    private void toggleLink()
    {
        this.linked = !this.linked;
        this.link.active(this.linked);

        if (this.linked)
        {
            this.change((float) this.x.getValue(), true);
        }
    }
}
