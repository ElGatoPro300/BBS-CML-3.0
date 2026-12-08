package mchorse.bbs_mod.ui.film.toolbar.modes;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.ClipTimelineActions;
import mchorse.bbs_mod.ui.film.UIClips;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.audio.UIAudioRecorder;

/** Starts the modes of a clip timeline. */
public final class ClipModes
{
    private ClipModes()
    {}

    /** Picks where, then opens the list of clip types for that place; with a tick, only the layer is picked. */
    public static void add(UIClips clips, Integer tick)
    {
        place(clips, new ClipPlacementInteraction(clips, tick == null ? UIKeys.TIMELINE_INTERACTION_ADD_AT_CURSOR : UIKeys.TIMELINE_INTERACTION_ADD_AT_TICK,
            BBSSettings.getDefaultDuration(), tick, clips.getActions()::openPicker));
    }

    public static void add(UIClips clips, Link type)
    {
        ClipTimelineActions actions = clips.getActions();

        place(clips, new ClipPlacementInteraction(clips, UIKeys.TIMELINE_INTERACTION_PLACE_CLIP,
            BBSSettings.getDefaultDuration(), null, (at) -> actions.add(type, at)));
    }

    public static void addFromReplay(UIClips clips, Replay replay)
    {
        ClipTimelineActions actions = clips.getActions();

        place(clips, new ClipPlacementInteraction(clips, UIKeys.TIMELINE_INTERACTION_PLACE_REPLAY,
            actions.getReplayDuration(replay), null, (at) -> actions.addFromReplay(replay, at)));
    }

    /** Asks for the name of the file, then for the place the recording will land on. */
    public static void record(UIFilmPanel film, UIClips clips)
    {
        UIAudioRecorder.prompt(film, (recording) -> place(clips, new ClipPlacementInteraction(clips,
            UIKeys.TIMELINE_INTERACTION_PLACE_MICROPHONE, BBSSettings.getDefaultDuration(), null, (at) -> recording.start(at.x, at.y))));
    }

    public static void loopStart(UIClips clips)
    {
        clips.getInteractions().enter(new LoopMarkerInteraction(clips, UIKeys.TIMELINE_INTERACTION_LOOP_SET_MIN, clips::setLoopMin));
    }

    public static void loopEnd(UIClips clips)
    {
        clips.getInteractions().enter(new LoopMarkerInteraction(clips, UIKeys.TIMELINE_INTERACTION_LOOP_SET_MAX, clips::setLoopMax));
    }

    private static void place(UIClips clips, ClipPlacementInteraction interaction)
    {
        clips.getInteractions().enter(interaction);
    }
}
