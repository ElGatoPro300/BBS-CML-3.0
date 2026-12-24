package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.render.PackBodyMask;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;

import net.minecraft.client.gl.ShaderProgramKeys;

import org.joml.Matrix4f;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;

/**
 * The group of forms that an outline treats as one: a form and the body parts that hang from it. The form that owns the group opens a frame with the silhouette of the whole tree, drawn once
 * more, flat, with the picking pass before any of its forms draws (see {@code FormRenderer}). Every form of the group then draws exactly as it does alone, and the places that cut an outline by
 * a silhouette (the own program of the shells, the program of a shader pack that was patched for it, the depth of the shells, the glint) take {@link #premask()} instead of the silhouette of
 * their own body, so what is left is the contour of the whole. The frame also keeps the box and the matrix of the owner, which the gradients of its body parts are laid along (see
 * {@link OutlineGradientAnchor}). Render thread only.
 */
public final class OutlineGroupShells
{
    private static Frame active;
    /** The group whose draw is running now, whenever it runs (a replay of the soft queue runs after the frame closed): see {@link #within}. */
    private static Frame entered;
    private static int nextSlot;
    /** The group each form was drawn in this frame, so a draw of the form that a queue replays after the frame closed finds the box and the matrix of the owner (see {@link #anchorFor}). */
    private static final Map<Form, Frame> FRAMES = new WeakHashMap<>();

    private OutlineGroupShells()
    {}

    /** Starts a frame of the world: the groups of it take the slots of the masks from the first again, so a scene with few groups never makes the textures of the others. */
    public static void beginFrame()
    {
        nextSlot = 0;
    }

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

    /** @return whether the group the running draw belongs to has the silhouette of its whole (see {@link #premask()}) */
    public static boolean usesPremask()
    {
        Frame frame = entered != null ? entered : active;

        return frame != null && frame.preBody != null;
    }

    /**
     * The silhouette of the whole group, made before any of its forms draws: the owner drew its tree once more, flat, with the picking pass, into a mask of its own (not the shared one).
     * It is made when it is first asked for, and again if another group took its slot.
     *
     * @return the texture of the mask of the frame that is open (or the one a draw that runs later entered), or 0 when the group has none or it could not be made: the draw then uses the
     *         silhouette of its own body, as a form alone does
     */
    /**
     * @return whether the shells of the group may be drawn with the program of the shader pack: there is no silhouette to cut them by, or the pack was patched to read it. A pack that was not
     *         patched cannot cut them (they would be hidden by the depth only, and what stands after the pack composed the frame has none), so they are drawn with the program of the outline
     */
    public static boolean packReadsMask()
    {
        return !usesPremask() || PackBodyMask.supports(BBSShaders.program(ShaderProgramKeys.RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL));
    }

    public static int premask()
    {
        return premask(false);
    }

    /** @param withDepth whether the depth of the bodies of the group is needed too (see {@link OutlineBodyMask#depthOf}) */
    public static int premask(boolean withDepth)
    {
        Frame frame = entered != null ? entered : active;

        return frame == null ? 0 : frame.premask(withDepth);
    }

    /** Wraps a draw that a queue replays after the frame closed, so it runs inside the group it was submitted from: it gets the silhouette of the whole group and its anchor, as a live draw does. */
    public static Runnable bind(Runnable draw)
    {
        Frame frame = active != null ? active : entered;

        return frame == null || draw == null ? draw : () -> within(frame, draw);
    }

    /** Runs a draw as part of a frame that may be closed already (the draw of a queue): {@link #premask()} gives the silhouette of that frame while it runs. */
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
     * The anchor of the gradients that a form gets from the modifier of its owner (see {@link OutlineGradientAnchor}). The owner calls it too, to leave its box and its matrix in the frame
     * for the parts that draw after it, and gets none.
     *
     * @param bounds the box of the model of the form being drawn (asked only when it is needed)
     * @param base   the matrix of the form, what its stack holds before the transform of any group
     * @return the anchor of a body part of the owner, or {@code null} for the owner itself and for a form of no frame
     */
    public static OutlineGradientAnchor anchorFor(Form form, Supplier<ColorBounds> bounds, Matrix4f base)
    {
        /* A draw that a queue replays (a translucent form) runs after the frame closed: the group the form was drawn in is the one it noted then */
        Frame frame = active != null ? active : entered != null ? entered : FRAMES.get(form);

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

    /** Notes that a form is being drawn in the frame that is open (not in a picking or shadow draw), for the draws of it that a queue replays later. */
    public static void note(Form form)
    {
        if (active != null)
        {
            FRAMES.put(form, active);
        }
        else
        {
            FRAMES.remove(form);
        }
    }

    /**
     * Opens a frame for the form being drawn, unless one is open already (the body parts join the frame of the form they hang from).
     *
     * @param enabled whether the form has something to join (it has body parts, and it is not a picking or a shadow draw)
     * @param preBody what draws the whole tree of the form flat, for the silhouette of the group
     */
    public static Scope open(boolean enabled, Form owner, Runnable preBody)
    {
        if (!enabled || active != null)
        {
            return new Scope(null);
        }

        Frame frame = new Frame();

        /* Outside of the world (a preview) nothing is queued for later, so the slots of the masks start from the first with every group */
        if (!BBSRendering.isRenderingWorld())
        {
            nextSlot = 0;
        }

        frame.owner = owner;
        frame.preBody = preBody;

        active = frame;

        return new Scope(frame);
    }

    /**
     * Opens a frame of its own even when one is open: for the forms that draw their body parts into another target (a framebuffer form), which are not part of the group of the form that holds
     * them (their silhouette is not on its screen). The frame that was open is back when the scope closes.
     */
    public static Scope isolate()
    {
        Frame frame = new Frame();

        frame.outer = active;
        active = frame;

        return new Scope(frame);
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
            if (this.frame != null)
            {
                active = this.frame.outer;
            }
        }
    }

    public static final class Frame
    {
        /** What draws the whole tree of the owner flat, or {@code null}: the mask of {@link #premask()} is made from it. */
        private Runnable preBody;
        private int preSlot = -1;
        private final Object preHolder = new Object();
        /** The form that opened the frame, and its box and matrix once it drew (see {@link #anchorFor}). */
        private Form owner;
        private ColorBounds ownerBounds;
        private Matrix4f ownerBase;
        /** The frame that was open when this one was isolated from it, or {@code null}. */
        private Frame outer;

        private int premask(boolean withDepth)
        {
            if (this.preBody == null)
            {
                return 0;
            }

            if (this.preSlot < 0)
            {
                this.preSlot = 1 + nextSlot++ % (OutlineBodyMask.SLOTS - 1);
            }

            return OutlineBodyMask.render(this.preBody, this.preSlot, this.preHolder, withDepth);
        }
    }
}
