package mchorse.bbs_mod.api.client.events;

import mchorse.bbs_mod.settings.Settings;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;

/**
 * The options of one category of the settings panel, each time they are built (a category is opened, the filter changes, a
 * value asks for a refresh). An addon can add its own widgets to its own categories: check {@link Options#settings()}'s id,
 * as category ids are only unique within one settings owner.
 */
public class SettingsPanelEvents
{
    /** Before the options are built: for what the widgets of BBS read (the labels of a value's modes). */
    public static final Event<Build> BEFORE_OPTIONS = EventFactory.createArrayBacked(Build.class, (listeners) -> (options) ->
    {
        for (Build listener : listeners)
        {
            listener.onOptions(options);
        }
    });

    /** After the options are built: the header of the category is the first child of {@link Options#options()}. */
    public static final Event<Build> AFTER_OPTIONS = EventFactory.createArrayBacked(Build.class, (listeners) -> (options) ->
    {
        for (Build listener : listeners)
        {
            listener.onOptions(options);
        }
    });

    /**
     * @param settings the owner of the category (BBS's own or an addon's)
     * @param category the category being shown
     * @param options  the list of the widgets of the category
     * @param filter   the search text, in lower case (empty when there is none)
     * @param refresh  builds the options again
     */
    public static record Options(Settings settings, ValueGroup category, UIScrollView options, String filter, Runnable refresh)
    {}

    public static interface Build
    {
        public void onOptions(Options options);
    }
}
