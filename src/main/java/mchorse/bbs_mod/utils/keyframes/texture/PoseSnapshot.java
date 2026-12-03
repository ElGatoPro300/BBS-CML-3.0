package mchorse.bbs_mod.utils.keyframes.texture;

import mchorse.bbs_mod.film.replays.Replay;

/**
 * The moment of a film a shared wave takes the layout of its forms from.
 *
 * @param replay the replay that plays the forms
 * @param tick   the tick of the key of the snapshot
 */
public record PoseSnapshot(Replay replay, float tick)
{
}
