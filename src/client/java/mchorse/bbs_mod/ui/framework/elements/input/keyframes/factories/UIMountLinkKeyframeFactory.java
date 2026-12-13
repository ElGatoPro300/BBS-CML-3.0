package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.film.replays.MountLink;
import mchorse.bbs_mod.film.replays.MountTracks;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

/** Edits a link of the ridden track: whether the replay carries somebody from this keyframe on, and who. */
public class UIMountLinkKeyframeFactory extends UIKeyframeFactory<MountLink>
{
    private final UIToggle active;
    private final UIButton rider;

    public UIMountLinkKeyframeFactory(Keyframe<MountLink> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        UIKeyframeSheet sheet = editor.getGraph().getSheet(keyframe);
        boolean onRider = sheet != null && MountTracks.MOUNT.equals(sheet.id);

        /* On the track of a rider the link is what it rides; on the track of a mount, whom it carries */
        this.active = new UIToggle(onRider ? UIKeys.GENERIC_KEYFRAMES_MOUNT_RIDING : UIKeys.GENERIC_KEYFRAMES_MOUNT_HAS_RIDER, (b) -> this.setActive(b.getValue()));
        this.active.setValue(keyframe.getValue().active);
        this.rider = new UIButton(onRider ? UIKeys.GENERIC_KEYFRAMES_MOUNT_PICK_MOUNT : UIKeys.GENERIC_KEYFRAMES_MOUNT_PICK_RIDER, (b) -> this.displayActors());

        this.scroll.add(this.active, this.rider);
    }

    private void displayActors()
    {
        UIFilmPanel panel = this.getParent(UIFilmPanel.class);

        if (panel != null)
        {
            UIAnchorKeyframeFactory.displayActors(this.getContext(), panel.getController().getEntities(), this.keyframe.getValue().replay, this::setReplay);
        }
    }

    private void setActive(boolean active)
    {
        BaseValue.edit(this.keyframe, (value) ->
        {
            value.getValue().active = active;
            value.getValue().replay = MountLink.NO_REPLAY;
        });
    }

    private void setReplay(int replay)
    {
        BaseValue.edit(this.keyframe, (value) ->
        {
            value.getValue().replay = replay;
            value.getValue().active = replay >= 0;
        });

        this.active.setValue(this.keyframe.getValue().active);
    }
}
