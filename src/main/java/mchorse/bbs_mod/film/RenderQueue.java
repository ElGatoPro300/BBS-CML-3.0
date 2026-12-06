package mchorse.bbs_mod.film;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The films waiting to be rendered, in the order they were added. Pure data: the
 * chain that renders them one after another lives next to the film editor.
 */
public class RenderQueue
{
    private final List<String> names = new ArrayList<>();

    public List<String> getNames()
    {
        return Collections.unmodifiableList(this.names);
    }

    public boolean isEmpty()
    {
        return this.names.isEmpty();
    }

    /** A film is queued once; adding it again changes nothing. */
    public boolean add(String name)
    {
        if (name == null || name.isEmpty() || this.names.contains(name))
        {
            return false;
        }

        this.names.add(name);

        return true;
    }

    public boolean remove(String name)
    {
        return this.names.remove(name);
    }

    /** Takes the next film off the queue, or null when it is empty. */
    public String poll()
    {
        return this.names.isEmpty() ? null : this.names.remove(0);
    }

    public void clear()
    {
        this.names.clear();
    }
}
