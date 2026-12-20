package mchorse.bbs_mod.forms.forms.particlegroup;

/**
 * Which emitter of a Particle group lists all its tracks in the timeline: one at a time, the one the panel has picked (the first when none
 * is). The other emitters still give their particles off with their keys. It is a state of the interface that the group does not store, and the playback does not read it. Pure Java.
 */
public final class ParticleEmitterTrackView
{
    /** Up to this many emitters the panel has a button for each; with more it has a pager and a strip of this many buttons. */
    public static final int BUTTONS = 6;

    /** What Move to and Copy to take: the shown emitter. */
    public static final int SCOPE_SHOWN = 0;
    /** What Move to and Copy to take: all the emitters. */
    public static final int SCOPE_ALL = 1;
    /** What Move to and Copy to take: the emitters of the particle of the shown one. */
    public static final int SCOPE_TYPE = 2;

    private String picked = "";
    private int scope = SCOPE_SHOWN;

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

    /** @return what Move to and Copy to take, one of the {@code SCOPE_} values */
    public int scope()
    {
        return this.scope;
    }

    /** Sets what Move to and Copy to take, held to the {@code SCOPE_} values. */
    public void setScope(int scope)
    {
        this.scope = clamp(scope, 3);
    }
}
