package mchorse.bbs_mod.api.client.events;

import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;

/**
 * The rows of the keyframe editors. A listener can restyle a row (its color, its icon) from its channel and its property,
 * for the tracks of an addon's forms.
 */
public class KeyframeSheetEvents
{
    /** A row was made, with its id, channel, property and bone flag already set. */
    public static final Event<Created> CREATED = EventFactory.createArrayBacked(Created.class, (listeners) -> (sheet) ->
    {
        for (Created listener : listeners)
        {
            listener.onSheetCreated(sheet);
        }
    });

    public static interface Created
    {
        public void onSheetCreated(UIKeyframeSheet sheet);
    }
}
