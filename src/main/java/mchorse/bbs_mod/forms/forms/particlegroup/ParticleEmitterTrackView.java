package mchorse.bbs_mod.forms.forms.particlegroup;

/**
 * Which emitters of a Particle group show their tracks in the timeline: a page of {@link #PAGE_SIZE} emitters at a time, and the emitter
 * the panel has picked. It is a state of the interface that the group does not store, and the playback does not read it: an emitter that
 * is not shown still gives its particles off with its keys. Pure Java.
 */
public final class ParticleEmitterTrackView
{
    /** How many emitters show their keyed tracks at a time. */
    public static final int PAGE_SIZE = 16;

    private int page;
    private String picked = "";

    /** @return how many pages {@code count} emitters take; at least one */
    public static int pageCount(int count)
    {
        return Math.max(1, (count + PAGE_SIZE - 1) / PAGE_SIZE);
    }

    /** @return the page that shows the emitter at {@code index} */
    public static int pageOf(int index)
    {
        return Math.max(0, index) / PAGE_SIZE;
    }

    /** @return the page that is on, held inside the pages {@code count} emitters take */
    public int page(int count)
    {
        this.page = Math.max(0, Math.min(this.page, pageCount(count) - 1));

        return this.page;
    }

    public void setPage(int page)
    {
        this.page = Math.max(0, page);
    }

    public String picked()
    {
        return this.picked;
    }

    public void pick(String id)
    {
        this.picked = id == null ? "" : id;
    }

    /**
     * Whether the timeline lists a track of an emitter: all the tracks of the picked one (to add keys to them), and the ones with keys of
     * the emitters on the page that is on.
     *
     * @param index the position of the emitter in the group
     * @param count how many emitters the group has
     * @param keyed whether the track has keys
     */
    public boolean shows(String id, int index, int count, boolean keyed)
    {
        return id.equals(this.picked) || keyed && pageOf(index) == this.page(count);
    }
}
