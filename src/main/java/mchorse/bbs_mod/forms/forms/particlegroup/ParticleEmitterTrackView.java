package mchorse.bbs_mod.forms.forms.particlegroup;

/**
 * Which emitter of a Particle group lists all its tracks in the timeline: one at a time, the one the panel has picked (the first when none
 * is). The other emitters still give their particles off with their keys. It is a state of the interface that the group does not store, and the playback does not read it. Pure Java.
 */
public final class ParticleEmitterTrackView
{
    /** Up to this many emitters the panel has a button for each; with more it has a pager. */
    public static final int BUTTONS = 6;

    private String picked = "";
    private String removed = "";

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

    public String picked()
    {
        return this.picked;
    }

    public void pick(String id)
    {
        this.picked = id == null ? "" : id;
        this.removed = "";
    }

    /**
     * Remembers the emitter that was just removed: if it is there again (an undo) it is the shown one, as it was, and not the one that took
     * its place. Picking an emitter forgets it.
     */
    public void removed(String id)
    {
        this.removed = id == null ? "" : id;
    }

    /** @return the id of the emitter that was removed and not replaced by another pick, or an empty text */
    public String removed()
    {
        return this.removed;
    }
}
