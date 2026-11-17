package mchorse.bbs_mod.forms.renderers.outline.geometry;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * The shells of an outline (Geometry) of a form and of the body parts that hang from it, drawn as one: a form with body parts opens a
 * frame, every form of it that draws plain shells (see {@code ModelFormDrawPipeline}) leaves its body and its shells here instead of
 * drawing the shells before its body, and when the frame closes (after the last body part) the bodies of all of them are drawn flat into
 * one silhouette, and then the shells of each form, hidden where that silhouette is set. The contour that is left is the one of the whole
 * (the union of the bodies), not one per form: the shell of the base does not show inside a body part, nor the one of a part inside the
 * base. Render thread only.
 */
public final class OutlineGroupShells
{
    private static Frame active;
    /** The group whose draw is running now, whenever it runs (a replay of the soft queue runs after the frame closed): see {@link #within}. */
    private static Frame entered;
    private static int nextSlot;

    private OutlineGroupShells()
    {}

    /** @return whether a frame is open: the forms drawn now belong to the form that opened it */
    public static boolean isOpen()
    {
        return active != null;
    }

    /** @return the frame that is open, for a draw that will run later (a queue) and has to enter it again, or {@code null} */
    public static Frame current()
    {
        return active;
    }

    /**
     * Leaves the body of a form in the frame without leaving its shells: a form whose shells are drawn later, by a queue (a translucent one), hides them with the silhouette of the whole,
     * and the silhouette needs its body.
     */
    public static void addBody(Runnable body)
    {
        if (active != null)
        {
            active.bodies.add(body);
        }
    }

    /** Runs a draw as part of a frame that may be closed already (the draw of a queue): {@link #unionMask()} gives the silhouette of that frame while it runs. */
    public static void within(Frame frame, Runnable draw)
    {
        Frame previous = entered;

        entered = frame;

        try
        {
            draw.run();
        }
        finally
        {
            entered = previous;
        }
    }

    /**
     * @return the texture of the silhouette of every body of the frame the running draw belongs to, or 0 when it belongs to none, the frame is still open (its bodies are not all
     *         there) or the mask could not be made: the draw then uses the silhouette of its own body
     */
    public static int unionMask()
    {
        return entered == null ? 0 : entered.mask();
    }

    /**
     * Opens a frame for the form being drawn, unless one is open already (the body parts join the frame of the form they hang from).
     *
     * @param enabled whether the form has something to join (it has body parts, and it is not a picking or a shadow draw)
     */
    public static Scope open(boolean enabled)
    {
        if (!enabled || active != null)
        {
            return new Scope(null);
        }

        Frame frame = new Frame();

        active = frame;

        return new Scope(frame);
    }

    /**
     * Opens a frame of its own even when one is open: for the forms that draw their body parts into another target (a framebuffer form), whose shells have to be drawn there, with the matrices of
     * that draw, and not at the end of the frame of the form that holds them. The frame that was open is back when the scope closes.
     */
    public static Scope isolate()
    {
        Frame frame = new Frame();

        frame.outer = active;
        active = frame;

        return new Scope(frame);
    }

    /**
     * Leaves the shells of a form for the end of the frame (its body is left with {@link #addBody}).
     *
     * @param shells draws the color and the depth of the shells of the form, given the texture of the silhouette of the whole (0 for none)
     */
    public static void defer(IntConsumer shells)
    {
        if (active != null)
        {
            active.shells.add(shells);
        }
    }

    public static final class Scope implements AutoCloseable
    {
        private final Frame frame;

        private Scope(Frame frame)
        {
            this.frame = frame;
        }

        @Override
        public void close()
        {
            if (this.frame == null)
            {
                return;
            }

            active = this.frame.outer;
            this.frame.closed = true;
            this.frame.flush();
        }
    }

    public static final class Frame
    {
        private boolean closed;
        private int slot = -1;

        /** The frame that was open when this one was isolated from it, or {@code null}. */
        private Frame outer;
        private final List<Runnable> bodies = new ArrayList<>();
        private final List<IntConsumer> shells = new ArrayList<>();

        /** The silhouette of the bodies of the frame, in a slot of its own that it keeps while the queues draw (see {@link OutlineBodyMask#render(Runnable, int, Object)}). */
        private int mask()
        {
            if (!this.closed || this.bodies.isEmpty())
            {
                return 0;
            }

            if (this.slot < 0)
            {
                this.slot = 1 + nextSlot++ % (OutlineBodyMask.SLOTS - 1);
            }

            return OutlineBodyMask.render(() ->
            {
                for (Runnable body : this.bodies)
                {
                    body.run();
                }
            }, this.slot, this);
        }

        private void flush()
        {
            if (this.shells.isEmpty())
            {
                return;
            }

            int mask = OutlineBodyMask.render(() ->
            {
                for (Runnable body : this.bodies)
                {
                    body.run();
                }
            });

            for (IntConsumer draw : this.shells)
            {
                draw.accept(mask);
            }
        }
    }
}
