package mchorse.bbs_mod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Defers BBS immediate-mode world draws into the level's main pass.
 *
 * <p>Since 26.2 the level collects entity and block entity submits (and prepares
 * custom geometry) before its frame graph runs, so the main pass would clear or
 * overdraw anything BBS draws immediately at that point. Draws requested while
 * the level is collecting are queued with a snapshot of their pose and replayed
 * from inside the main pass by {@link #flush()}.</p>
 */
public final class DeferredWorldDraws
{
    private static final List<Runnable> PENDING = new ArrayList<>();

    private static boolean collecting;

    /** Called when the level starts collecting submits for a new frame. */
    public static void beginCollecting()
    {
        /* Draws a previous frame never flushed (e.g. an aborted frame) must not leak into this one. */
        PENDING.clear();
        collecting = true;
    }

    public static void endCollecting()
    {
        collecting = false;
    }

    /**
     * Runs the draw now, or queues it for the main pass while the level is collecting.
     * The draw receives a stack whose current pose matches {@code stack}'s pose at call time.
     */
    public static void run(PoseStack stack, Consumer<PoseStack> draw)
    {
        if (!collecting)
        {
            draw.accept(stack);

            return;
        }

        PoseStack.Pose pose = stack.last().copy();

        PENDING.add(() ->
        {
            PoseStack replay = new PoseStack();

            replay.last().set(pose);
            draw.accept(replay);
        });
    }

    /** Replays queued draws; called from inside the level's main pass. */
    public static void flush()
    {
        if (PENDING.isEmpty())
        {
            return;
        }

        List<Runnable> draws = new ArrayList<>(PENDING);

        PENDING.clear();

        for (Runnable draw : draws)
        {
            draw.run();
        }
    }

    private DeferredWorldDraws()
    {}
}
