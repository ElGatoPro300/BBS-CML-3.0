package mchorse.bbs_mod.ui.utils.keys;

import mchorse.bbs_mod.collab.coop.CoopKeys;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.settings.value.ValueKeyCombo;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.framework.input.GamepadSettings;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class KeybindSettings
{
    private static final List<Class> classes = new ArrayList<>();
    private static final Map<String, KeyCombo> shortcuts = new LinkedHashMap<>();

    public static void registerClasses()
    {
        classes.add(Keys.class);
        classes.add(CoopKeys.class);
    }

    public static void registerClass(Class clazz)
    {
        if (clazz != null && !classes.contains(clazz))
        {
            classes.add(clazz);
        }
    }

    /** @return every shortcut there is, by its category and id ({@code camera/flight}) */
    public static Map<String, KeyCombo> getCombos()
    {
        return Collections.unmodifiableMap(shortcuts);
    }

    /** @return the shortcut with that category and id, or {@code null} if there is none */
    public static KeyCombo getCombo(String shortcut)
    {
        return shortcuts.get(shortcut);
    }

    public static void register(SettingsBuilder builder)
    {
        Map<String, List<KeyCombo>> combos = new HashMap<>();

        for (Class clazz : classes)
        {
            readKeyCombos(combos, clazz);
        }

        List<String> keys = new ArrayList<>(combos.keySet());

        keys.sort(Comparator.comparing((a) -> a));

        for (String key : keys)
        {
            List<KeyCombo> comboList = combos.get(key);

            builder.category(key);

            for (KeyCombo combo : comboList)
            {
                builder.register(new ValueKeyCombo(combo.id, combo));
                shortcuts.put(key + "/" + combo.id, combo);
            }
        }

        GamepadSettings.register(builder);
    }

    private static void readKeyCombos(Map<String, List<KeyCombo>> combos, Class clazz)
    {
        for (Field field : clazz.getDeclaredFields())
        {
            if (field.getType() != KeyCombo.class)
            {
                continue;
            }

            try
            {
                KeyCombo combo = (KeyCombo) field.get(null);
                List<KeyCombo> comboList = combos.computeIfAbsent(combo.categoryKey, (k) -> new ArrayList<>());

                comboList.add(combo);
            }
            catch (Exception e)
            {}
        }
    }
}
