package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.utils.keys.KeyCombo;
import mchorse.bbs_mod.ui.utils.keys.Keybind;
import mchorse.bbs_mod.ui.utils.keys.KeybindManager;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** The keys that turn a view, which are the same ones in every view. */
public final class ViewKeybinds
{
    private static final Map<KeyCombo, ViewNavigator.Side> SIDES = new LinkedHashMap<>();

    static
    {
        SIDES.put(Keys.VIEW_FRONT, ViewNavigator.Side.FRONT);
        SIDES.put(Keys.VIEW_BACK, ViewNavigator.Side.BACK);
        SIDES.put(Keys.VIEW_RIGHT, ViewNavigator.Side.RIGHT);
        SIDES.put(Keys.VIEW_LEFT, ViewNavigator.Side.LEFT);
        SIDES.put(Keys.VIEW_TOP, ViewNavigator.Side.TOP);
        SIDES.put(Keys.VIEW_BOTTOM, ViewNavigator.Side.BOTTOM);
    }

    private ViewKeybinds()
    {}

    /** @param inside whether the mouse has to be over the element */
    public static void register(KeybindManager keys, IKey category, boolean inside, Supplier<Boolean> active, Consumer<ViewNavigator.Side> look, Runnable frame)
    {
        for (Map.Entry<KeyCombo, ViewNavigator.Side> entry : SIDES.entrySet())
        {
            setup(keys.register(entry.getKey(), () -> look.accept(entry.getValue())), category, inside, active);
        }

        setup(keys.register(Keys.VIEW_FRAME, frame), category, inside, active);
    }

    /* Strict, as the same keys do something else with other modifiers */
    static void setup(Keybind keybind, IKey category, boolean inside, Supplier<Boolean> active)
    {
        keybind.strict().active(active).category(category);

        if (inside)
        {
            keybind.inside();
        }
    }
}
