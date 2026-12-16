package mchorse.bbs_mod.graphics;

import com.mojang.renderpearl.util.ScissorState;

/**
 * Thread-local scissor for immediate {@code RenderType} draws.
 * Replaces the removed {@code RenderSystem.*ScissorForRenderTypeDraws*} API (26.4).
 */
public final class RenderTypeDrawScissor
{
    private static final ThreadLocal<ScissorState> STATE = ThreadLocal.withInitial(ScissorState::new);

    private RenderTypeDrawScissor()
    {}

    public static ScissorState get()
    {
        return STATE.get();
    }

    public static void enable(int x, int y, int width, int height)
    {
        STATE.get().enable(x, y, width, height);
    }

    public static void disable()
    {
        STATE.get().disable();
    }
}
