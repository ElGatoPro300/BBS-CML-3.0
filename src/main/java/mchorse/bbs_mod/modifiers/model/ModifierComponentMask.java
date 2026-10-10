package mchorse.bbs_mod.modifiers.model;

import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.ui.ValueStringKeys;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Selected transform channel ids for a modifier instance. Empty set means
 * “use type defaults at evaluate time” for types that define them (e.g. Shake).
 */
public class ModifierComponentMask extends ValueGroup
{
    public final ValueStringKeys selected = new ValueStringKeys("selected");

    public ModifierComponentMask(String id)
    {
        super(id);

        this.add(this.selected);
    }

    public boolean contains(String componentId)
    {
        return this.selected.get().contains(componentId);
    }

    public void setSelected(Collection<String> ids)
    {
        this.selected.set(ids == null ? Collections.emptySet() : new HashSet<>(ids));
    }

    /**
     * Effective selection for playback/UI: stored ids, or {@code defaultsWhenEmpty}
     * when the stored set is empty (legacy / fresh instances).
     */
    public Set<String> effectiveSelected(List<String> defaultsWhenEmpty)
    {
        Set<String> stored = this.selected.get();

        if (!stored.isEmpty())
        {
            return stored;
        }

        if (defaultsWhenEmpty == null || defaultsWhenEmpty.isEmpty())
        {
            return Collections.emptySet();
        }

        return new HashSet<>(defaultsWhenEmpty);
    }

    public void setComponent(String componentId, boolean on)
    {
        if (componentId == null || componentId.isEmpty())
        {
            return;
        }

        Set<String> next = new HashSet<>(this.selected.get());

        if (on)
        {
            next.add(componentId);
        }
        else
        {
            next.remove(componentId);
        }

        this.selected.set(next);
    }
}
