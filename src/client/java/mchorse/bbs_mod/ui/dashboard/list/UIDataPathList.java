package mchorse.bbs_mod.ui.dashboard.list;

import mchorse.bbs_mod.collab.locks.AssetLockUi;
import mchorse.bbs_mod.collab.presence.CollabTimelineCursorRenderer;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.NaturalOrderComparator;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

public class UIDataPathList extends UIList<DataPath>
{
    private Function<DataPath, Icon> fileIconProvider;
    private Function<DataPath, String> filmBadgeIdProvider;
    /**
     * A list of paths.
     */
    private Set<DataPath> hierarchy = new LinkedHashSet<>();

    /**
     * Path in which current list is located. It's expected to be
     * something like "abc/def/ghi" (i.e. without trailing slash).
     */
    private DataPath path = new DataPath(true);

    /**
     * Icon that is used to render "files."
     */
    private Icon fileIcon = Icons.FILE;

    private DataPath previousPath;
    private boolean openOnSingleClick = true;
    private boolean flat;
    private Consumer<List<DataPath>> openCallback;
    private ArrayList<DataPath> openArgs = new ArrayList<>(1);

    public UIDataPathList(Consumer<List<DataPath>> callback)
    {
        super(null);

        this.openCallback = callback;
        this.scroll.scrollItemSize = 16;
    }

    public UIDataPathList openOnSingleClick(boolean openOnSingleClick)
    {
        this.openOnSingleClick = openOnSingleClick;

        return this;
    }

    /**
     * List entries exactly as they were filled in, rather than folding their paths into
     * folders to walk through.
     *
     * <p>For listings that are a set of projects rather than a tree of them: a trail of
     * recently opened ones is in whatever order it was visited, and an entry two folders
     * down belongs in it as itself, not as the folder it happens to live under.</p>
     */
    public UIDataPathList flat()
    {
        this.flat = true;

        return this;
    }

    private void open(DataPath dataPath)
    {
        if (this.openCallback == null)
        {
            return;
        }

        this.openArgs.clear();
        this.openArgs.add(dataPath);

        this.openCallback.accept(this.openArgs);
    }

    /** When set, resolves the icon per entry, which mixed content lists need. */
    public void setFileIconProvider(Function<DataPath, Icon> provider)
    {
        this.fileIconProvider = provider;
    }

    public void setFileIcon(Icon icon)
    {
        this.fileIcon = icon;
    }

    public DataPath getPath()
    {
        return this.path;
    }

    public DataPath getPath(String name)
    {
        if (this.path.strings.isEmpty())
        {
            return new DataPath(name);
        }

        DataPath copy = this.path.copy();

        copy.combine(new DataPath(name));

        return copy;
    }

    public boolean isFolderSelected()
    {
        DataPath item = this.getCurrentFirst();

        return item != null && item.folder;
    }

    public void fill(Collection<String> hierarchy)
    {
        this.hierarchy.clear();

        for (String string : hierarchy)
        {
            this.hierarchy.add(new DataPath(string));
        }

        this.goTo(DataPath.EMPTY);
    }

    /** The same, with the paths as they are, so a file keeps what it belongs to (see {@link DataPath#tag}) and two files with the same name can be told apart. */
    public void fillPaths(Collection<DataPath> hierarchy)
    {
        this.hierarchy.clear();

        for (DataPath path : hierarchy)
        {
            this.hierarchy.add(path.copy());
        }

        this.goTo(DataPath.EMPTY);
    }

    /** Show the contents of a folder. Filling always lands at the root, so anything
     *  that has to stay where it was comes back through here. */
    public void goTo(DataPath path)
    {
        this.path.copy(path);
        this.previousPath = null;

        this.filter("");
        this.deselect();
        this.updateStrings();
    }

    public void activateSelection()
    {
        DataPath dataPath = this.getCurrentFirst();

        if (dataPath == null)
        {
            return;
        }

        if (dataPath.folder)
        {
            DataPath newPath;

            if (dataPath.getLast().equals(".."))
            {
                newPath = this.path.getParent();
            }
            else
            {
                newPath = dataPath;
            }

            this.goTo(newPath);
        }
        else
        {
            this.open(dataPath);
        }

        this.previousPath = dataPath.copy();
    }

    private void updateStrings()
    {
        if (this.flat)
        {
            /* Nothing to walk into, so the listing is what it was filled with, in the
             * order it came: whoever filled it meant that order */
            this.list.clear();
            this.list.addAll(this.hierarchy);
            this.update();

            return;
        }

        Set<DataPath> paths = new LinkedHashSet<>();

        if (!this.path.strings.isEmpty())
        {
            DataPath copy = this.path.copy();

            copy.strings.add("..");
            paths.add(copy);
        }

        for (DataPath dataPath : this.hierarchy)
        {
            if (dataPath.startsWith(this.path, 1))
            {
                paths.add(dataPath);
            }
            else if (dataPath.startsWith(this.path) && !dataPath.equals(this.path))
            {
                DataPath to = dataPath.getTo(this.path.strings.size() + 1);

                paths.add(to);
            }
        }

        this.list.clear();
        this.list.addAll(paths);

        this.sort();
        this.update();
    }

    public boolean hasInHierarchy(String path)
    {
        return this.hasInHierarchy(new DataPath(path));
    }

    public boolean hasInHierarchy(DataPath path)
    {
        return this.hierarchy.contains(path);
    }

    /**
     * Whether anything is filed under this folder, at any depth below it.
     *
     * <p>The listing only ever shows one level at a time, so what is inside a folder
     * cannot be counted off the rows: the whole hierarchy has to be asked.</p>
     */
    public boolean hasChildren(DataPath folder)
    {
        for (DataPath path : this.hierarchy)
        {
            if (path.startsWith(folder) && !path.equals(folder))
            {
                return true;
            }
        }

        return false;
    }

    /**
     * Add file path to this hierarchy.
     */
    public void addFile(String path)
    {
        DataPath dataPath = this.getFilename(path);

        if (dataPath != null)
        {
            this.hierarchy.add(dataPath);

            this.add(dataPath);
            this.sort();
            this.setCurrentFile(path);
        }
    }

    /**
     * Removes given path from the hierarchy and currently displayed list.
     */
    public void removeFile(String path)
    {
        DataPath dataPath = this.getFilename(path);

        if (dataPath != null && this.hasInHierarchy(path))
        {
            this.hierarchy.remove(dataPath);

            this.remove(dataPath);
            this.deselect();
        }
    }

    /**
     * Get the filename of the path. It returns filename only if
     * given path matches the current path in the hierarchy, otherwise
     * it will return {@code null}.
     */
    private DataPath getFilename(String path)
    {
        DataPath dataPath = new DataPath(path);

        if (dataPath.startsWith(this.path, 1))
        {
            return dataPath;
        }

        return null;
    }

    public void setCurrentFile(String path)
    {
        if (path == null)
        {
            return;
        }

        DataPath dataPath = new DataPath(path);

        if (dataPath.strings.size() == 1)
        {
            this.goTo(DataPath.EMPTY);
            this.setCurrentScroll(dataPath);
        }
        else
        {
            this.goTo(dataPath.getParent());
            this.setCurrentScroll(dataPath);
        }
    }

    /* UIList overrides */

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.scroll.mouseClicked(context))
        {
            return true;
        }

        if (this.area.isInside(context) && context.mouseButton == 0)
        {
            int index = this.getIndexAtCursor(context);

            if (this.exists(index))
            {
                this.applySelectionOnClick(index);

                DataPath dataPath = this.list.get(index);

                if (dataPath.folder)
                {
                    if (Objects.equals(this.previousPath, dataPath))
                    {
                        DataPath newPath;

                        if (dataPath.getLast().equals(".."))
                        {
                            newPath = this.path.getParent();
                        }
                        else
                        {
                            newPath = dataPath;
                        }

                        this.goTo(newPath);
                    }
                }
                else if (this.openOnSingleClick || Objects.equals(this.previousPath, dataPath))
                {
                    this.open(dataPath);
                }

                this.previousPath = dataPath.copy();

                return true;
            }
        }

        return super.subMouseClicked(context);
    }

    @Override
    protected boolean mouseClickedContextMenu(UIContext context)
    {
        if (this.area.isInside(context) && context.mouseButton == 1 && !context.hasContextMenu())
        {
            int index = this.getIndexAtCursor(context);

            if (this.exists(index) && !this.current.contains(index))
            {
                this.setIndex(index);
            }
        }

        return super.mouseClickedContextMenu(context);
    }

    @Override
    protected boolean sortElements()
    {
        if (this.flat)
        {
            return false;
        }

        this.list.sort((a, b) ->
        {
            if (a.folder && !b.folder) return -1;
            if (b.folder && !a.folder) return 1;

            if (a.toString().endsWith("/..")) return -1;
            if (b.toString().endsWith("/..")) return 1;

            return NaturalOrderComparator.compare(true, a.toString(), b.toString());
        });

        return true;
    }

    public void setFilmBadgeIdProvider(Function<DataPath, String> filmBadgeIdProvider)
    {
        this.filmBadgeIdProvider = filmBadgeIdProvider;
    }

    @Override
    protected void renderElementPart(UIContext context, DataPath element, int i, int x, int y, boolean hover, boolean selected)
    {
        Icon icon = element.folder ? Icons.FOLDER
            : (this.fileIconProvider != null ? this.fileIconProvider.apply(element) : this.fileIcon);

        context.batcher.icon(icon, x, y);

        super.renderElementPart(context, element, i, x + 12, y, hover, selected);

        if (!element.folder && this.filmBadgeIdProvider != null)
        {
            String filmId = this.filmBadgeIdProvider.apply(element);

            if (filmId != null && !filmId.isEmpty())
            {
                int labelWidth = context.batcher.getFont().getWidth(element.getLast());

                AssetLockUi.renderFilmBadge(context, filmId, x + 16 + labelWidth, y + this.scroll.scrollItemSize / 2F);
                CollabTimelineCursorRenderer.renderFilmBrowserPresence(context, filmId, x + 28 + labelWidth, y + (this.scroll.scrollItemSize - 10) / 2);
            }
        }
    }

    @Override
    protected String elementToString(UIContext context, int i, DataPath element)
    {
        /* A flat listing has no folder to stand in, so an entry carries its own */
        if (this.flat)
        {
            return element.toString();
        }

        return element.getLast() + (element.folder ? "/" : "");
    }
}
