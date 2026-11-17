package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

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
    /** The silhouette a deferred draw of the group runs with (see {@link #withMask}), or 0. */
    private static int forced;
    private static int nextSlot;

    private OutlineGroupShells()
    {}

    /** @return whether a frame is open: the forms drawn now belong to the form that opened it */
    public static boolean isOpen()
    {
        return active != null;
    }

    /**
     * The silhouette of the whole group made before any of its forms draws: the owner drew its tree once more, flat, with the picking pass (see {@code FormRenderer}), into a mask of its own
     * (not the shared one). Meant to replace what the forms leave for the end of the group: every form can draw as it does alone and be given this mask where it takes one. Not read by any draw yet.
     *
     * @return the texture of the mask of the frame that is open (or the one a draw that runs later entered), or 0 when the group has none (the setting is off, or it could not be made)
     */
    public static int premask()
    {
        Frame frame = entered != null ? entered : active;

        return frame == null ? 0 : frame.premask();
    }

    /** @return whether the group the running draw belongs to has the silhouette of its whole made before it (see {@link #premask()}): its forms draw as they do alone and are given that mask */
    public static boolean usesPremask()
    {
        Frame frame = entered != null ? entered : active;

        return frame != null && frame.preBody != null;
    }

    /** @return the frame that is open, for a draw that will run later (a queue) and has to enter it again, or {@code null} */
    public static Frame current()
    {
        return active;
    }

    /**
     * The anchor of the gradients that a form gets from the modifier of its owner (see {@link OutlineGradientAnchor}). The owner calls it too, to leave its box and its matrix in the frame
     * for the parts that draw after it, and gets none.
     *
     * @param bounds the box of the model of the form being drawn (asked only when it is needed)
     * @param base   the matrix of the form, what its stack holds before the transform of any group
     * @return the anchor of a body part of the owner, or {@code null} for the owner itself and for a form of no frame
     */
    public static OutlineGradientAnchor anchorFor(Form form, Supplier<ColorBounds> bounds, Matrix4f base)
    {
        Frame frame = active;

        if (frame == null || frame.owner == null)
        {
            return null;
        }

        if (frame.owner == form)
        {
            frame.ownerBounds = bounds.get();
            frame.ownerBase = new Matrix4f(base);

            return null;
        }

        if (frame.ownerBounds == null)
        {
            return null;
        }

        return new OutlineGradientAnchor(frame.ownerBounds, bounds.get(), new Matrix4f(frame.ownerBase).invert().mul(base));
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
        /* With the silhouette of the whole made before, a draw that runs live (not deferred) reads it too */
        return forced != 0 ? forced : usesPremask() ? premask() : entered == null ? 0 : entered.mask();
    }

    /** Runs a draw that was left for the end of the frame with the silhouette of the whole: {@link #unionMask()} gives it while it runs. */
    public static void withMask(int mask, Runnable draw)
    {
        int previous = forced;

        forced = mask;

        try
        {
            draw.run();
        }
        finally
        {
            forced = previous;
        }
    }

    /** The same as {@link #addBody}, once for a key (the stack of a draw that asks for its shells several times). */
    public static void addBodyOnce(Object key, Runnable body)
    {
        if (active != null && active.keys.add(key))
        {
            active.bodies.add(body);
        }
    }

    /**
     * Opens a frame for the form being drawn, unless one is open already (the body parts join the frame of the form they hang from).
     *
     * @param enabled whether the form has something to join (it has body parts, and it is not a picking or a shadow draw)
     */
    public static Scope open(boolean enabled, Form owner, Runnable preBody)
    {
        if (!enabled || active != null)
        {
            return new Scope(null);
        }

        Frame frame = new Frame();

        frame.owner = owner;
        frame.preBody = preBody;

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
        /** What draws the whole tree of the owner flat, or {@code null}: the mask of {@link #premask()} is made from it. */
        private Runnable preBody;
        private int preSlot = -1;
        private final Object preHolder = new Object();
        /** The form that opened the frame, and its box and matrix once it drew (see {@link #anchorFor}). */
        private Form owner;
        private ColorBounds ownerBounds;
        private Matrix4f ownerBase;
        private int slot = -1;

        /** The frame that was open when this one was isolated from it, or {@code null}. */
        private Frame outer;
        private final Set<Object> keys = Collections.newSetFromMap(new IdentityHashMap<>());
        private final List<Runnable> bodies = new ArrayList<>();
        private final List<IntConsumer> shells = new ArrayList<>();

        /** The silhouette of the bodies of the frame, in a slot of its own that it keeps while the queues draw (see {@link OutlineBodyMask#render(Runnable, int, Object)}). */
        private int premask()
        {
            if (this.preBody == null)
            {
                return 0;
            }

            if (this.preSlot < 0)
            {
                this.preSlot = 1 + nextSlot++ % (OutlineBodyMask.SLOTS - 1);
            }

            return OutlineBodyMask.render(this.preBody, this.preSlot, this.preHolder);
        }

        private int mask()
        {
            /* With the silhouette of the whole made before, the bodies the forms registered are not needed */
            if (this.preBody != null)
            {
                return this.premask();
            }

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

            int mask = this.preBody != null ? this.premask() : OutlineBodyMask.render(() ->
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
