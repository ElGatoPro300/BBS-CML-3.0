package mchorse.bbs_mod.ui.film.toolbar.modes;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.Collection;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Starts the modes of a keyframe timeline. The ones "on the timeline" fix the tick at the playhead and ask only for the
 * track; when the keyframes already say which tracks they go to, there is nothing to ask and they are placed at once.
 */
public final class KeyframeModes
{
    private KeyframeModes()
    {}

    public static void insertSingle(UIKeyframes keyframes, boolean atPlayhead)
    {
        keyframes.getInteractions().enter(new KeyframeInsertInteraction(keyframes, atPlayhead
            ? UIKeys.TIMELINE_INTERACTION_INSERT_SINGLE_TIMELINE
            : UIKeys.TIMELINE_INTERACTION_INSERT_SINGLE_CURSOR,
            atPlayhead ? keyframes.getTick() : null));
    }

    public static void insertColumn(UIKeyframes keyframes, Supplier<Collection<? extends KeyframeChannel<?>>> channels, Consumer<Float> insert)
    {
        keyframes.getInteractions().enter(new KeyframeColumnInteraction(keyframes, UIKeys.TIMELINE_INTERACTION_INSERT_COLUMN_CURSOR, channels, insert));
    }

    public static void duplicate(UIKeyframes keyframes, boolean atPlayhead)
    {
        place(keyframes, keyframes.getActions().getSelection(), atPlayhead, atPlayhead
            ? UIKeys.TIMELINE_INTERACTION_DUPLICATE_TIMELINE
            : UIKeys.TIMELINE_INTERACTION_DUPLICATE_CURSOR);
    }

    public static void paste(UIKeyframes keyframes, boolean atPlayhead)
    {
        place(keyframes, keyframes.getActions().getClipboard(), atPlayhead, atPlayhead
            ? UIKeys.TIMELINE_INTERACTION_PASTE_TIMELINE
            : UIKeys.TIMELINE_INTERACTION_PASTE_CURSOR);
    }

    public static void selectSame(UIKeyframes keyframes, boolean trackOnly)
    {
        keyframes.getInteractions().enter(new KeyframeSelectSameInteraction(keyframes,
            trackOnly ? UIKeys.TIMELINE_INTERACTION_SELECT_SAME_TRACK : UIKeys.TIMELINE_INTERACTION_SELECT_SAME_ALL, trackOnly));
    }

    /** With a selection the neighbor of it is selected right away; without one, a place to look from is asked for. */
    public static void selectNeighbor(UIKeyframes keyframes, int direction)
    {
        if (keyframes.getActions().hasSelection())
        {
            keyframes.getActions().selectNeighbor(direction);

            return;
        }

        keyframes.getInteractions().enter(new KeyframeNeighborInteraction(keyframes,
            direction < 0 ? UIKeys.TIMELINE_INTERACTION_SELECT_PREV : UIKeys.TIMELINE_INTERACTION_SELECT_NEXT, direction));
    }

    public static void pickTrack(UIKeyframes keyframes, Predicate<UIKeyframeSheet> eligible, Consumer<UIKeyframeSheet> action)
    {
        keyframes.getInteractions().enter(new TrackPickInteraction(keyframes, UIKeys.TIMELINE_INTERACTION_PICK_TRACK, eligible, action));
    }

    private static void place(UIKeyframes keyframes, Map<String, UIKeyframes.PastedKeyframes> copy, boolean atPlayhead, IKey hint)
    {
        if (copy.isEmpty())
        {
            return;
        }

        if (atPlayhead && copy.size() > 1)
        {
            keyframes.getInteractions().cancel();
            keyframes.getActions().place(copy, keyframes.getTick(), keyframes.area.my());

            return;
        }

        keyframes.getInteractions().enter(new KeyframePlacementInteraction(keyframes, hint, copy, atPlayhead ? keyframes.getTick() : null));
    }
}
