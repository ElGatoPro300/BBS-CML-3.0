package mchorse.bbs_mod.textures.browser;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.resources.LinkPaths;

import java.util.ArrayList;
import java.util.List;

/** Navigation snapshots contain no widgets or engine objects. */
public final class TextureBrowserState
{
    private final List<Visit> history = new ArrayList<>();
    private int index = -1;

    public TextureBrowserState(Link path)
    {
        this.navigate(path);
    }

    public Visit current()
    {
        return this.history.get(this.index);
    }

    public List<Visit> history()
    {
        return List.copyOf(this.history);
    }

    public int index()
    {
        return this.index;
    }

    public void navigate(Link path)
    {
        if (this.index >= 0 && this.current().path.equals(path))
        {
            return;
        }

        this.history.subList(this.index + 1, this.history.size()).clear();
        this.history.add(new Visit(path));
        this.index = this.history.size() - 1;
    }

    public boolean move(int index)
    {
        if (index < 0 || index >= this.history.size())
        {
            return false;
        }

        this.index = index;
        return true;
    }

    public void relocate(Link from, Link to)
    {
        for (Visit visit : this.history)
        {
            visit.path = LinkPaths.relocate(visit.path, from, to);
            visit.selected = visit.selected.stream().map(link -> LinkPaths.relocate(link, from, to)).toList();
        }
    }

    public TextureBrowserState copy()
    {
        TextureBrowserState copy = new TextureBrowserState(this.current().path);
        copy.history.clear();

        for (Visit visit : this.history)
        {
            Visit next = new Visit(visit.path);
            next.query = visit.query;
            next.selected = List.copyOf(visit.selected);
            next.scroll = visit.scroll;
            copy.history.add(next);
        }

        copy.index = this.index;
        return copy;
    }

    public static final class Visit
    {
        public Link path;
        public String query = "";
        public List<Link> selected = List.of();
        public double scroll;

        public Visit(Link path)
        {
            this.path = path;
        }
    }
}
