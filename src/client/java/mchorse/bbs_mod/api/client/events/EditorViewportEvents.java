package mchorse.bbs_mod.api.client.events;

import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.ui.forms.editors.utils.UIPickableFormRenderer;
import mchorse.bbs_mod.ui.framework.UIContext;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;

/**
 * The mouse and the frames of the 3D viewports of the editors: the film editor ({@link UIFilmController}) and the form
 * editor ({@link UIPickableFormRenderer}). A click or a release a listener consumes (returns {@code true}) does not reach
 * BBS's own gizmo and picking, nor the listeners after it.
 *
 * <p>Plain Fabric events rather than the addon bus for per-frame performance.</p>
 */
public class EditorViewportEvents
{
    /** A mouse button pressed over the film viewport, before the picking of the replays and the gizmo. */
    public static final Event<Mouse<UIFilmController>> FILM_MOUSE_CLICKED = mouse();

    /** A mouse button released over the film viewport, before the picking and the gizmo let go. */
    public static final Event<Mouse<UIFilmController>> FILM_MOUSE_RELEASED = mouse();

    /** Once a frame, when the film viewport draws its HUD. */
    public static final Event<Frame<UIFilmController>> FILM_FRAME = frame();

    /** A mouse button pressed over the form editor's viewport, before its bone picking and the gizmo. */
    public static final Event<Mouse<UIPickableFormRenderer>> FORM_MOUSE_CLICKED = mouse();

    /** A mouse button released over the form editor's viewport, before the gizmo lets go. */
    public static final Event<Mouse<UIPickableFormRenderer>> FORM_MOUSE_RELEASED = mouse();

    /** Once a frame, after the form editor's viewport drew the form it edits. */
    public static final Event<Frame<UIPickableFormRenderer>> FORM_FRAME = frame();

    @SuppressWarnings("unchecked")
    private static <T> Event<Mouse<T>> mouse()
    {
        return EventFactory.createArrayBacked((Class<Mouse<T>>) (Class<?>) Mouse.class, (listeners) -> (viewport, context) ->
        {
            for (Mouse<T> listener : listeners)
            {
                if (listener.onMouse(viewport, context))
                {
                    return true;
                }
            }

            return false;
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> Event<Frame<T>> frame()
    {
        return EventFactory.createArrayBacked((Class<Frame<T>>) (Class<?>) Frame.class, (listeners) -> (viewport, context) ->
        {
            for (Frame<T> listener : listeners)
            {
                listener.onFrame(viewport, context);
            }
        });
    }

    public static interface Mouse<T>
    {
        /** @return {@code true} to consume the click or the release */
        public boolean onMouse(T viewport, UIContext context);
    }

    public static interface Frame<T>
    {
        public void onFrame(T viewport, UIContext context);
    }
}
