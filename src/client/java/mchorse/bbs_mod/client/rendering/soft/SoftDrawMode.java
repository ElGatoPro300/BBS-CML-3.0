package mchorse.bbs_mod.client.rendering.soft;

/** How a form draw is being made: live, replayed from the soft queue, or replayed from the post-composite queue. */
public enum SoftDrawMode
{
    LIVE,
    /** A translucent draw replayed back to front: its state must not leak to the next entry. */
    SOFT,
    /** A draw with No shading, replayed after the shader pack composed the frame with the BBS model shader. */
    NOSHADING;

    public boolean queued()
    {
        return this != LIVE;
    }
}
