package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.forms.VideoForm;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIVideoOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;

public class UIVideoFormPanel extends UIBillboardFormPanel<VideoForm>
{
    private final UITextbox file;
    private final UIToggle playing;
    private final UIToggle loop;
    private final UITrackpad speed;
    private final UITrackpad offset;
    private final UITrackpad[] crop = new UITrackpad[4];

    public UIVideoFormPanel(UIForm editor)
    {
        super(editor);
        this.file = new UITextbox(1000, (text) -> this.form.texture.set(text.isBlank() ? null : Link.create(text)));
        this.pick.label = UIKeys.CAMERA_PANELS_VIDEO_PICK;
        this.pick.callback = (button) ->
        {
            UIVideoOverlayPanel panel = new UIVideoOverlayPanel(UIKeys.CAMERA_PANELS_VIDEO_PICK, (link) ->
            {
                this.form.texture.set(link);
                this.file.setText(link == null ? "" : link.toString());
            });

            UIOverlay.addOverlay(this.getContext(), panel.set(this.form.texture.get()), 0.65F, 0.72F);
        };
        this.file.tooltip(UIKeys.CAMERA_PANELS_VIDEO_PICK);
        this.playing = new UIToggle(UIKeys.CAMERA_PANELS_ENABLED, true, (button) -> this.form.playing.set(button.getValue()));
        this.loop = new UIToggle(UIKeys.CAMERA_PANELS_VIDEO_LOOP, true, (button) -> this.form.loop.set(button.getValue()));
        this.speed = new UITrackpad((value) -> this.form.playbackSpeed.set(value.floatValue()));
        this.speed.tooltip(UIKeys.FORMS_EDITORS_ACTIONS_SPEED);
        this.offset = new UITrackpad((value) -> this.form.videoOffset.set(value.floatValue()));
        this.offset.tooltip(UIKeys.CAMERA_PANELS_OFFSET);
        this.options.prepend(new UISection(UIKeys.C_CLIP.get("bbs:video"), UI.column(5, 0,
            this.file, this.playing, this.loop,
            UI.label(UIKeys.FORMS_EDITORS_ACTIONS_SPEED), this.speed,
            UI.label(UIKeys.CAMERA_PANELS_OFFSET), this.offset)));
        this.openCrop.removeFromParent();

        for (int i = 0; i < this.crop.length; i++)
        {
            final int index = i;
            this.crop[i] = new UITrackpad((value) -> this.form.crop.get().setComponent(index, Math.max(0F, value.floatValue()))).limit(0D);
        }

        this.crop[0].tooltip(UIKeys.FORMS_CROP_LEFT);
        this.crop[1].tooltip(UIKeys.FORMS_CROP_TOP);
        this.crop[2].tooltip(UIKeys.FORMS_CROP_RIGHT);
        this.crop[3].tooltip(UIKeys.FORMS_CROP_BOTTOM);
        this.cropSection.fields.add(UI.row(this.crop[0], this.crop[1], this.crop[2], this.crop[3]));
    }

    @Override
    public void startEdit(VideoForm form)
    {
        super.startEdit(form);
        this.file.setText(form.texture.get() == null ? "" : form.texture.get().toString());
        this.playing.setValue(this.form.playing.get());
        this.loop.setValue(this.form.loop.get());
        this.speed.setValue(this.form.playbackSpeed.get());
        this.offset.setValue(this.form.videoOffset.get());

        for (int i = 0; i < this.crop.length; i++)
        {
            this.crop[i].setValue(form.crop.get().get(i));
        }
    }
}
