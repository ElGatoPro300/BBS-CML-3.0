package mchorse.bbs_mod.modifiers.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure layout helper: turns a flat options id list into ordered mask rows.
 * Known {@link ModifierTransformComponent} ids group by {@link ModifierTransformComponent#group}
 * in enum display order; unknown ids each become a singleton row (options order).
 */
public final class ModifierComponentMaskLayout
{
    private ModifierComponentMaskLayout()
    {}

    public static List<ModifierComponentMaskGroup> fromOptions(Collection<String> options)
    {
        if (options == null || options.isEmpty())
        {
            return List.of();
        }

        Set<String> remaining = new LinkedHashSet<>();

        for (String id : options)
        {
            if (id != null && !id.isEmpty())
            {
                remaining.add(id);
            }
        }

        if (remaining.isEmpty())
        {
            return List.of();
        }

        Map<String, List<String>> known = new LinkedHashMap<>();

        for (ModifierTransformComponent component : ModifierTransformComponent.ALL)
        {
            if (remaining.remove(component.id))
            {
                known.computeIfAbsent(component.group, (g) -> new ArrayList<>()).add(component.id);
            }
        }

        List<ModifierComponentMaskGroup> rows = new ArrayList<>();

        for (Map.Entry<String, List<String>> entry : known.entrySet())
        {
            rows.add(new ModifierComponentMaskGroup(entry.getKey(), entry.getValue()));
        }

        for (String id : remaining)
        {
            rows.add(new ModifierComponentMaskGroup(id, List.of(id)));
        }

        return List.copyOf(rows);
    }
}
