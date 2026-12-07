package mchorse.bbs_mod.api.client.events;

import mchorse.bbs_mod.rendering.soft.SoftDrawSpec;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;

/**
 * The soft transparency of forms: the translucent draws BBS holds back and sorts until the end of the frame (and, under a
 * shader pack, the No shading draws it holds until the pack composed the frame).
 *
 * <p>Plain Fabric events rather than the addon bus for per-frame performance.</p>
 */
public class SoftTransparencyEvents
{
    /**
     * Whether a draw may be held back right now. Any listener that answers {@code false} makes BBS draw at once: a pass of
     * an addon that is not the frame of the world (a shadow map it bakes) must get its draws while it runs.
     */
    public static final Event<Defer> DEFER = EventFactory.createArrayBacked(Defer.class, (listeners) -> () ->
    {
        for (Defer listener : listeners)
        {
            if (!listener.mayDefer())
            {
                return false;
            }
        }

        return true;
    });

    /**
     * A draw being held back: a listener can wrap it, to carry the state of the moment it was submitted (the replay it
     * belongs to) to the moment it runs. Each listener wraps what the one before it returned.
     */
    public static final Event<Submit> SUBMIT = EventFactory.createArrayBacked(Submit.class, (listeners) -> (draw) ->
    {
        Runnable wrapped = draw;

        for (Submit listener : listeners)
        {
            wrapped = listener.wrap(wrapped);
        }

        return wrapped;
    });

    /** A held draw about to run, after BBS set its matrices, fog, depth and blending. */
    public static final Event<EntryDraw> ENTRY_DRAW = EventFactory.createArrayBacked(EntryDraw.class, (listeners) -> (spec) ->
    {
        for (EntryDraw listener : listeners)
        {
            listener.beforeEntryDraw(spec);
        }
    });

    public static interface Defer
    {
        public boolean mayDefer();
    }

    public static interface Submit
    {
        /** @return the draw to hold: the one given, or one that wraps it (never {@code null}) */
        public Runnable wrap(Runnable draw);
    }

    public static interface EntryDraw
    {
        public void beforeEntryDraw(SoftDrawSpec spec);
    }
}
