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

    public int size()
    {
        return this.names.size();
    }

    public boolean contains(String name)
    {
        return name != null && this.names.contains(name);
    }

    public int indexOf(String name)
    {
        return name == null ? -1 : this.names.indexOf(name);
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

    public boolean moveUp(String name)
    {
        int index = this.indexOf(name);

        return this.move(index, index - 1);
    }

    public boolean moveDown(String name)
    {
        int index = this.indexOf(name);

        return this.move(index, index + 1);
    }

    public boolean move(int fromIndex, int toIndex)
    {
        if (fromIndex < 0 || fromIndex >= this.names.size() || toIndex < 0 || toIndex >= this.names.size() || fromIndex == toIndex)
        {
            return false;
        }

        String item = this.names.remove(fromIndex);

        this.names.add(toIndex, item);

        return true;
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
