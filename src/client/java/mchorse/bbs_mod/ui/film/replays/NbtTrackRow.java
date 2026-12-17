package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.film.replays.MobNbtConversion;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeTrackLayout;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The NBT group of the timeline of a mob replay: it is there before any NBT track exists, says where its options are
 * while it is empty, and has a button that opens them.
 */
final class NbtTrackRow
{
    private NbtTrackRow()
    {}

    /**
     * The folds to arrange the tracks of a replay with: the NBT group is as the user left it, and until then it is open,
     * except in a replay that keys the single NBT track, where its own tracks are not the ones in use.
     */
    static Map<String, Boolean> folds(Map<String, Boolean> remembered, Map<String, Boolean> chosen, Replay replay)
    {
        Map<String, Boolean> folds = new HashMap<>(remembered);
        Boolean choice = chosen.get(UIKeyframeTrackLayout.NBT_GROUP);

        folds.put(UIKeyframeTrackLayout.NBT_GROUP, choice != null ? choice : MobNbtConversion.hasSingleTrack(replay));

        return folds;
    }

    static void add(List<UIKeyframeElement> elements, Map<String, Boolean> collapsed, UIReplaysEditor editor, UIFilmPanel filmPanel, Replay replay, UIReplaysEditor.ReplayCategory category)
    {
        boolean shown = category == UIReplaysEditor.ReplayCategory.ALL || category == UIReplaysEditor.ReplayCategory.MODEL;

        if (!shown || replay == null || replay.isGroup.get() || !(replay.form.get() instanceof MobForm))
        {
            return;
        }

        UIKeyframeGroup group = UIKeyframeTrackLayout.nbtGroup(elements, collapsed);

        group.emptyHint = UIKeys.KEYFRAMES_NBT_HINT;
        group.actionIcon = Icons.MORE;
        group.actionTooltip = UIKeys.KEYFRAMES_NBT_OPTIONS;
        group.action = () -> editor.getContext().replaceContextMenu((menu) -> NbtTrackMenus.add(menu, editor, filmPanel, replay, null, true));
    }
}
