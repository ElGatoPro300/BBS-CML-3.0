package mchorse.bbs_mod.forms.forms.particlegroup;

/**
 * Which emitter of a Particle group lists all its tracks in the timeline: one at a time, the one the panel has picked (the first when none
 * is). The other emitters still give their particles off with their keys; an option lists their tracks that have keys too. It is a state
 * of the interface that the group does not store, and the playback does not read it. Pure Java.
 */
public final class ParticleEmitterTrackView
{
    /** Up to this many emitters the panel has a button for each; with more it has a pager and a strip of this many buttons. */
    public static final int BUTTONS = 6;

    private String picked = "";
    private boolean others;

    /** @return whether {@code count} emitters are few enough for a button each */
    public static boolean fewEmitters(int count)
    {
        return count <= BUTTONS;
    }

    /** @return {@code index} held inside the {@code count} emitters there are; 0 when there are none */
    public static int clamp(int index, int count)
    {
        return Math.max(0, Math.min(index, count - 1));
    }

    /** @return the index of the first button of a strip of {@link #BUTTONS} that has the emitter at {@code index} near its middle */
    public static int stripStart(int index, int count)
    {
        return Math.max(0, Math.min(index - BUTTONS / 2, count - BUTTONS));
    }

    public String picked()
    {
        return this.picked;
    }

    public void pick(String id)
    {
        this.picked = id == null ? "" : id;
    }

    /** @return whether the tracks with keys of the emitters that are not shown are listed too */
    public boolean others()
    {
        return this.others;
    }

    public void setOthers(boolean others)
    {
        this.others = others;
    }

    /**
     * Whether the timeline lists a track of an emitter: all the tracks of the shown one (to add keys to them), and, with the option on, the
     * ones with keys of the rest.
     *
     * @param id the id of the emitter the track belongs to
     * @param shown the id of the shown emitter
     * @param keyed whether the track has keys
     */
    public boolean shows(String id, String shown, boolean keyed)
    {
        return id.equals(shown) || this.others && keyed;
    }
}
