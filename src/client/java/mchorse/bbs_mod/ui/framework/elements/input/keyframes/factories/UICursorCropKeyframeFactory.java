package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.film.replays.pov.PovHudTracks;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.utils.UICropOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import org.joml.Vector4f;

/** Reuses the native image crop overlay and keyframe commit/undo behavior. */
public final class UICursorCropKeyframeFactory extends UIKeyframeFactory<Vector4f>
{
    private final UITrackpad left;
    private final UITrackpad top;
    private final UITrackpad right;
    private final UITrackpad bottom;

    public UICursorCropKeyframeFactory(Keyframe<Vector4f> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);
        this.left = new UITrackpad(value -> this.changed()).limit(0D, Float.MAX_VALUE);
        this.top = new UITrackpad(value -> this.changed()).limit(0D, Float.MAX_VALUE);
        this.right = new UITrackpad(value -> this.changed()).limit(0D, Float.MAX_VALUE);
        this.bottom = new UITrackpad(value -> this.changed()).limit(0D, Float.MAX_VALUE);
        this.fillFields(keyframe.getValue());
        UIButton crop = new UIButton(UIKeys.TEX_CROP, button -> this.openCrop());
        crop.setEnabled(this.texture() != null);
        this.scroll.add(UI.labelRow(UIKeys.FORMS_CROP_LEFT, this.left), UI.labelRow(UIKeys.FORMS_CROP_TOP, this.top),
            UI.labelRow(UIKeys.FORMS_CROP_RIGHT, this.right), UI.labelRow(UIKeys.FORMS_CROP_BOTTOM, this.bottom), crop);
    }

    private void fillFields(Vector4f crop)
    {
        this.left.setValue(crop.x);
        this.top.setValue(crop.y);
        this.right.setValue(crop.z);
        this.bottom.setValue(crop.w);
    }

    private void changed()
    {
        this.setValue(new Vector4f((float) this.left.getValue(), (float) this.top.getValue(),
            (float) this.right.getValue(), (float) this.bottom.getValue()));
    }

    private Link texture()
    {
        UIKeyframeSheet sheet = this.editor == null ? null : this.editor.getGraph().getSheet(this.keyframe);
        return sheet != null && sheet.channel.getParent() instanceof PovHudTracks hud
            ? hud.cursorTexture.interpolate(this.keyframe.getTick(), null) : null;
    }

    private void openCrop()
    {
        Link texture = this.texture();
        if (texture == null)
        {
            return;
        }
        Vector4f crop = new Vector4f(this.keyframe.getValue());
        UICropOverlayPanel overlay = new UICropOverlayPanel(texture, crop);
        overlay.onClose(event ->
        {
            this.setValue(crop);
            this.fillFields(crop);
        });
        UIOverlay.addOverlay(this.getContext(), overlay, 0.5F, 0.5F);
    }
}
