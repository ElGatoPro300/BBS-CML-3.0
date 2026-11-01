package mchorse.bbs_mod.textures.browser;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.resources.LinkPaths;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValueList;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

import java.util.ArrayList;
import java.util.List;

/** Folder preferences and recent locations persist through the shared Value system. */
public final class TextureBrowserPreferences extends ValueGroup
{
    public final ValueList<Folder> folders = new ValueList<>("folders")
    {
        @Override
        protected Folder create(String id)
        {
            return new Folder(id);
        }
    };
    public final ValueList<ValueLink> recent = new ValueList<>("recent")
    {
        @Override
        protected ValueLink create(String id)
        {
            return new ValueLink(id, null);
        }
    };

    public TextureBrowserPreferences()
    {
        super("texture_browser");
        this.add(this.folders);
        this.add(this.recent);
    }

    public Folder folder(Link path)
    {
        for (Folder folder : this.folders.getList())
        {
            if (path.equals(folder.path.get()))
            {
                return folder;
            }
        }

        Folder folder = new Folder(String.valueOf(this.folders.getList().size()));
        folder.path.set(path);
        this.folders.preNotify();
        this.folders.add(folder);
        this.folders.postNotify();
        return folder;
    }

    public List<Link> recent()
    {
        return this.recent.getList().stream().map(ValueLink::get).filter(link -> link != null).toList();
    }

    public void touch(Link path)
    {
        if (path.source.isEmpty())
        {
            return;
        }

        List<Link> paths = new ArrayList<>(this.recent());
        paths.remove(path);
        paths.add(0, path);
        this.recent.preNotify();
        this.recent.getAllTyped().clear();

        for (Link link : paths.stream().limit(12).toList())
        {
            this.recent.add(new ValueLink(String.valueOf(this.recent.getList().size()), link));
        }

        this.recent.postNotify();
    }

    public void relocate(Link from, Link to)
    {
        for (Folder folder : this.folders.getList())
        {
            folder.path.set(LinkPaths.relocate(folder.path.get(), from, to));
        }

        for (ValueLink link : this.recent.getList())
        {
            link.set(LinkPaths.relocate(link.get(), from, to));
        }
    }

    public static final class Folder extends ValueGroup
    {
        public final ValueLink path = new ValueLink("path", null);
        public final ValueString mode = new ValueString("mode", "mosaic");
        public final ValueString sort = new ValueString("sort", "name");
        public final ValueBoolean descending = new ValueBoolean("descending", false);
        public final ValueBoolean recursive = new ValueBoolean("recursive", false);
        public final ValueInt cellSize = new ValueInt("cell_size", 76, 48, 180);

        public Folder(String id)
        {
            super(id);
            this.add(this.path);
            this.add(this.mode);
            this.add(this.sort);
            this.add(this.descending);
            this.add(this.recursive);
            this.add(this.cellSize);
        }
    }
}
