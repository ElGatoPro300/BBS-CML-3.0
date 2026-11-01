package mchorse.bbs_mod.textures.browser;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Stable identity selection with independent range anchor and keyboard focus. */
public final class BrowserSelection<T>
{
    private final Set<T> selected = new LinkedHashSet<>();
    private T anchor;
    private T focused;

    public List<T> selected()
    {
        return List.copyOf(this.selected);
    }

    public T focused()
    {
        return this.focused;
    }

    public boolean contains(T value)
    {
        return this.selected.contains(value);
    }

    public void replace(Collection<T> values)
    {
        this.selected.clear();
        this.selected.addAll(values);
        this.focused = values.isEmpty() ? null : this.selected.stream().reduce((a, b) -> b).orElse(null);
        this.anchor = this.focused;
    }

    public void select(List<T> entries, T value, boolean control, boolean shift)
    {
        if (shift && this.anchor != null && entries.contains(this.anchor))
        {
            int start = entries.indexOf(this.anchor);
            int end = entries.indexOf(value);

            if (end < 0)
            {
                return;
            }

            if (!control)
            {
                this.selected.clear();
            }

            this.selected.addAll(entries.subList(Math.min(start, end), Math.max(start, end) + 1));
        }
        else
        {
            if (!control)
            {
                this.selected.clear();
            }

            if (!control || !this.selected.remove(value))
            {
                this.selected.add(value);
            }

            this.anchor = value;
        }

        this.focused = value;
    }
}
