package mchorse.bbs_mod.api.client.events;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;

/**
 * Around the drawing of one form — every form BBS draws, anywhere it draws one.
 */
public class FormRenderEvents
{
    /**
     * Before the renderer of the form runs. The depth state and the culling a listener changes here (a flush of a vertex
     * consumer ends its render layers with the depth test off) are put back before the form is drawn.
     */
    public static final Event<Render> BEFORE = EventFactory.createArrayBacked(Render.class, (listeners) ->
    {
        beforeListened = listeners.length > 0;

        return (form, context) ->
        {
            for (Render listener : listeners)
            {
                listener.onFormRender(form, context);
            }
        };
    });

    /**
     * After the renderer of the form ran, even when it threw. Like {@link #BEFORE}, the depth state and the culling a
     * listener changes here are put back before the next form is drawn.
     */
    public static final Event<Render> AFTER = EventFactory.createArrayBacked(Render.class, (listeners) ->
    {
        afterListened = listeners.length > 0;

        return (form, context) ->
        {
            for (Render listener : listeners)
            {
                listener.onFormRender(form, context);
            }
        };
    });

    /* Updated by the invoker factories each time the listeners change, so the draw only pays for its state guard when someone listens */
    private static volatile boolean beforeListened;
    private static volatile boolean afterListened;

    /** Whether {@link #BEFORE} has any listener. */
    public static boolean hasBeforeListeners()
    {
        return beforeListened;
    }

    /** Whether {@link #AFTER} has any listener. */
    public static boolean hasAfterListeners()
    {
        return afterListened;
    }

    public static interface Render
    {
        public void onFormRender(Form form, FormRenderingContext context);
    }
}
