package mchorse.bbs_mod.effects.color.render;

import org.joml.Matrix4d;

/**
 * Where the replays of the film that is being drawn stand in the world, for the masks in the REPLAY space. Only a film knows
 * its replays, so the film controller opens a scope around the draw of each form ({@link #during}) and the mask reads the
 * position of its replay through it; outside a film there is no source and such a mask finds nothing. Like
 * {@link ColorWorldView}, the matrix is built in double precision and the shader only receives the small result.
 */
public final class ColorReplayView
{
    private static Source source;

    private ColorReplayView()
    {}

    /** Where the replays stand while one draw runs. */
    public interface Source
    {
        /**
         * @param from     the uid of the replay the change comes from (see Replay#uid); empty for none
         * @param to       the uid of the replay it goes to
         * @param mix      how far the change has gone, 0 for {@code from} and 1 for {@code to}
         * @param rotation whether the result also turns with the replay, or is only a translation to its position
         * @return the transform from the space of the replay to the world, or {@code null} when there is no such replay
         */
        Matrix4d replayToWorld(String from, String to, float mix, boolean rotation);
    }

    /** Runs a draw with the replays of a film; the previous source is put back after. */
    public static void during(Source replays, Runnable draw)
    {
        Source previous = source;

        source = replays;

        try
        {
            draw.run();
        }
        finally
        {
            source = previous;
        }
    }

    /** The replays of the film being drawn, or {@code null} outside a film. */
    public static Source current()
    {
        return source;
    }

    /**
     * @return the draw wrapped to run with the replays that are in view now: a draw kept for later (a soft form, a draw after the pack
     *         composed the frame) runs outside the scope of the film, so it must bring them along
     */
    public static Runnable keeping(Runnable draw)
    {
        Source captured = source;

        return captured == null || draw == null ? draw : () -> during(captured, draw);
    }

    /** @return the transform from the space of the replay to the world, or {@code null} when no film is being drawn or it has no such replay */
    public static Matrix4d replayToWorld(String from, String to, float mix, boolean rotation)
    {
        boolean none = (to == null || to.isEmpty()) && (from == null || from.isEmpty());

        return source == null || none ? null : source.replayToWorld(from == null ? "" : from, to == null ? "" : to, mix, rotation);
    }
}
