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

    private OutlineGroupShells()
    {}

    /** @return whether a frame is open: the forms drawn now belong to the form that opened it */
    public static boolean isOpen()
    {
        return active != null;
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
     * Leaves the draw of a form for the end of the frame.
     *
     * @param body   draws the body of the form flat into the silhouette (it runs inside {@link OutlineBodyMask#render})
     * @param shells draws the color and the depth of the shells of the form, given the texture of the silhouette of the whole (0 for none)
     */
    public static void defer(Runnable body, IntConsumer shells)
    {
        if (active != null)
        {
            active.bodies.add(body);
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

            active = null;
            this.frame.flush();
        }
    }

    private static final class Frame
    {
        private final List<Runnable> bodies = new ArrayList<>();
        private final List<IntConsumer> shells = new ArrayList<>();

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
