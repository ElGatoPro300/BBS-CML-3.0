package mchorse.bbs_mod.film.pov.depth;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.graphics.RenderPassState;

import net.minecraft.client.renderer.GameRenderer;

/** Per-view captures; a complete hand pass owns its preparation and guaranteed restoration. */
public final class PovHandDepth implements AutoCloseable
{
    public interface Host
    {
        PovHandDepth bbs$getPovHandDepth();
    }

    private final PovDepthTarget world = new PovDepthTarget();
    private final PovDepthTarget replays = new PovDepthTarget();
    private final PovDepthTarget scene = new PovDepthTarget();
    private final PovDepthTarget observed = new PovDepthTarget();
    private PovDepthTarget hands = new PovDepthTarget();
    private PovDepthTarget nextHands = new PovDepthTarget();
    private boolean active;
    private boolean worldReady;
    private boolean replaysReady;
    private boolean sceneReady;
    private boolean handsReady;
    private boolean drawing;

    public static PovHandDepth of(GameRenderer renderer)
    {
        return ((Host) renderer).bbs$getPovHandDepth();
    }

    private static int mode(PovPlaybackFrame frame)
    {
        if (frame == null || !frame.hands() || !frame.replay().pov.hand.visible.interpolate(frame.tick(), true))
        {
            return 0;
        }
        return (frame.replay().pov.hand.worldInteraction.interpolate(frame.tick(), false) ? 1 : 0)
            | (frame.replay().pov.hand.replayInteraction.interpolate(frame.tick(), false) ? 2 : 0);
    }

    public boolean isActive()
    {
        return this.active;
    }

    public void beginWorld(PovPlaybackFrame frame)
    {
        this.worldReady = this.replaysReady = this.sceneReady = this.handsReady = false;
        this.active = mode(frame) != 0;
        if (!this.active)
        {
            this.close();
        }
    }

    public void captureWorld()
    {
        if (!this.active || this.worldReady || BBSRendering.isIrisShadowPass() || BBSRendering.isRenderingOffscreen()) return;
        try (RenderPassState state = new RenderPassState())
        {
            this.world.capture(state.draw, state.viewport[0], state.viewport[1], state.viewport[2], state.viewport[3]);
            this.worldReady = true;
        }
    }

    public void captureReplays()
    {
        if (!this.worldReady || BBSRendering.isIrisShadowPass() || BBSRendering.isRenderingOffscreen()) return;
        try (RenderPassState state = new RenderPassState())
        {
            if (state.viewport[2] != this.world.texture().width || state.viewport[3] != this.world.texture().height) return;
            this.replays.capture(state.draw, state.viewport[0], state.viewport[1], state.viewport[2], state.viewport[3]);
            this.replaysReady = true;
        }
    }

    public Scope beginHands(PovPlaybackFrame frame, boolean iris)
    {
        int mode = mode(frame);
        if (mode == 0 || !this.worldReady || !this.replaysReady || this.drawing
            || BBSRendering.isIrisShadowPass() || BBSRendering.isRenderingOffscreen()) return null;
        try (RenderPassState state = new RenderPassState())
        {
            int width = state.viewport[2];
            int height = state.viewport[3];
            if (width != this.world.texture().width || height != this.world.texture().height) return null;
            if (iris || !this.sceneReady)
            {
                this.scene.capture(iris ? state.draw : this.replays.buffer.id, iris ? state.viewport[0] : 0,
                    iris ? state.viewport[1] : 0, width, height);
            }
            this.observed.ensure(width, height);
            this.hands.ensure(width, height);
            this.nextHands.ensure(width, height);
            PovHandDepthPass.draw(state.draw, state.viewport, 0, mode, iris, this.handsReady,
                this.world, this.replays, this.scene, this.hands, this.observed);
            this.drawing = true;
            return new Scope(state.draw, state.viewport.clone(), mode, iris);
        }
    }

    public void captureScene()
    {
        if (!this.replaysReady || BBSRendering.isIrisShadowPass() || BBSRendering.isRenderingOffscreen()) return;
        try (RenderPassState state = new RenderPassState())
        {
            if (state.viewport[2] != this.world.texture().width || state.viewport[3] != this.world.texture().height) return;
            this.scene.capture(state.draw, state.viewport[0], state.viewport[1], state.viewport[2], state.viewport[3]);
            this.sceneReady = true;
        }
    }

    @Override
    public void close()
    {
        this.world.close();
        this.replays.close();
        this.scene.close();
        this.observed.close();
        this.hands.close();
        this.nextHands.close();
        this.active = this.worldReady = this.replaysReady = this.sceneReady = this.handsReady = this.drawing = false;
    }

    public final class Scope implements AutoCloseable
    {
        private final int target;
        private final int[] viewport;
        private final int mode;
        private final boolean iris;
        private boolean closed;

        private Scope(int target, int[] viewport, int mode, boolean iris)
        {
            this.target = target;
            this.viewport = viewport;
            this.mode = mode;
            this.iris = iris;
        }

        @Override
        public void close()
        {
            if (this.closed) return;
            this.closed = true;
            try (RenderPassState state = new RenderPassState())
            {
                PovHandDepth.this.observed.capture(this.target, this.viewport[0], this.viewport[1], this.viewport[2], this.viewport[3]);
                int[] local = {0, 0, this.viewport[2], this.viewport[3]};
                PovHandDepthPass.draw(PovHandDepth.this.nextHands.buffer.id, local, 1, this.mode, this.iris, PovHandDepth.this.handsReady,
                    PovHandDepth.this.world, PovHandDepth.this.replays, PovHandDepth.this.scene, PovHandDepth.this.hands, PovHandDepth.this.observed);
                PovDepthTarget previous = PovHandDepth.this.hands;
                PovHandDepth.this.hands = PovHandDepth.this.nextHands;
                PovHandDepth.this.nextHands = previous;
                PovHandDepth.this.handsReady = true;
                PovHandDepthPass.draw(this.target, this.viewport, 2, this.mode, this.iris, true,
                    PovHandDepth.this.world, PovHandDepth.this.replays, PovHandDepth.this.scene, PovHandDepth.this.hands, PovHandDepth.this.observed);
            }
            finally
            {
                PovHandDepth.this.drawing = false;
            }
        }
    }
}
