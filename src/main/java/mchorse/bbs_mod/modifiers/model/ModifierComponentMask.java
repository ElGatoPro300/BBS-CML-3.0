package mchorse.bbs_mod.modifiers.model;

import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.ui.ValueStringKeys;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Selected transform channel ids for a modifier instance.
 *
 * <ul>
 *   <li>Empty stored set — legacy / uninitialized: {@link #effectiveSelected} falls
 *       back to type defaults.</li>
 *   <li>{@link #EXPLICIT_NONE} — intentional mute-all (bake or UI cleared every axis).</li>
 * </ul>
 */
public class ModifierComponentMask extends ValueGroup
{
    /**
     * Stored when the user / bake wants every axis off. Not a transform component id.
     */
    public static final String EXPLICIT_NONE = "__none__";

    public final ValueStringKeys selected = new ValueStringKeys("selected");

    public ModifierComponentMask(String id)
    {
        super(id);

        this.add(this.selected);
    }

    public boolean contains(String componentId)
    {
        if (componentId == null || componentId.isEmpty() || EXPLICIT_NONE.equals(componentId))
        {
            return false;
        }

        return this.realSelected().contains(componentId);
    }

    public void setSelected(Collection<String> ids)
    {
        if (ids == null || ids.isEmpty())
        {
            this.selected.set(Collections.singleton(EXPLICIT_NONE));

            return;
        }

        HashSet<String> next = new HashSet<>();

        for (String id : ids)
        {
            if (id != null && !id.isEmpty() && !EXPLICIT_NONE.equals(id))
            {
                next.add(id);
            }
        }

        this.selected.set(next.isEmpty() ? Collections.singleton(EXPLICIT_NONE) : next);
    }

    /**
     * Effective selection for playback/UI: real stored ids; empty legacy →
     * {@code defaultsWhenEmpty}; {@link #EXPLICIT_NONE} alone → empty (all muted).
     */
    public Set<String> effectiveSelected(List<String> defaultsWhenEmpty)
    {
        Set<String> stored = this.selected.get();

        if (stored.contains(EXPLICIT_NONE))
        {
            Set<String> real = this.realSelected();

            return real.isEmpty() ? Collections.emptySet() : real;
        }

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
        if (componentId == null || componentId.isEmpty() || EXPLICIT_NONE.equals(componentId))
        {
            return;
        }

        Set<String> next = new HashSet<>(this.realSelected());

        if (on)
        {
            next.add(componentId);
        }
        else
        {
            next.remove(componentId);
        }

        if (next.isEmpty())
        {
            this.selected.set(Collections.singleton(EXPLICIT_NONE));
        }
        else
        {
            this.selected.set(next);
        }
    }

    private Set<String> realSelected()
    {
        Set<String> stored = this.selected.get();

        if (stored == null || stored.isEmpty())
        {
            return Collections.emptySet();
        }

        if (!stored.contains(EXPLICIT_NONE))
        {
            return stored;
        }

        HashSet<String> real = new HashSet<>(stored);

        real.remove(EXPLICIT_NONE);

        return real;
    }
}
