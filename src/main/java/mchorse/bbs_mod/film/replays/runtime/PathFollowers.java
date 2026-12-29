package mchorse.bbs_mod.film.replays.runtime;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.Replays;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;

/** Which actors go along a path: the ones that are anchored to it. */
public final class PathFollowers
{
    public static final String ANCHOR = "anchor";
    public static final String PROGRESS = "path_progress";

    private PathFollowers()
    {}

    /** The path an anchor is to, or null when it is to something else. */
    public static PathForm getPath(List<Replay> replays, Anchor anchor)
    {
        if (anchor == null || anchor.world || anchor.replay < 0 || anchor.replay >= replays.size())
        {
            return null;
        }

        Form root = replays.get(anchor.replay).form.get();

        if (root == null)
        {
            return null;
        }

        Form form = anchor.attachment.isEmpty() ? root : FormUtils.getForm(root, anchor.attachment);

        return form instanceof PathForm path && FormUtils.getPath(form).equals(anchor.attachment) ? path : null;
    }

    /** Whether a replay is anchored to a path at some moment. */
    public static boolean isFollower(Replay replay)
    {
        Form form = replay.form.get();

        if (form == null || !(replay.getParent() instanceof Replays owner))
        {
            return false;
        }

        List<Replay> replays = owner.getList();
        KeyframeChannel<?> channel = replay.properties.properties.get(ANCHOR);

        if (channel != null)
        {
            for (Keyframe<?> keyframe : channel.getKeyframes())
            {
                if (keyframe.getValue() instanceof Anchor anchor && getPath(replays, anchor) != null)
                {
                    return true;
                }
            }
        }

        return getPath(replays, form.anchor.getOriginalValue()) != null;
    }
}
