package mchorse.bbs_mod.utils.window;

/**
 * Engine-independent refresh budget. Visibility is represented by recent requests.
 */
public final class SceneViewBudget
{
    private long lastFrame;

    public boolean isDue(long now, long requestedAt, int fps)
    {
        return requestedAt != 0L && now - requestedAt < 250_000_000L
            && (this.lastFrame == 0L || now - this.lastFrame >= 1_000_000_000L / Math.max(1, fps));
    }

    public void completed(long now)
    {
        this.lastFrame = now;
    }
}
