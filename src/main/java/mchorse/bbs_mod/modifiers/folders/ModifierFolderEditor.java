package mchorse.bbs_mod.modifiers.folders;

import mchorse.bbs_mod.modifiers.folders.ModifierFolderLayout.Row;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierFamily;
import mchorse.bbs_mod.modifiers.model.ModifierLockRules;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.settings.values.base.BaseValue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/**
 * Every edit of the folders of the modifiers timeline, over the stacks of one host: the form stack and the context stack of a
 * replay, or only the stack of a body-part region ({@code context} null). A folder is a contiguous stretch of the evaluation order, so
 * each edit builds the rows it wants and {@link ModifierOrderWriter} writes them back (the owners never change). Both sides are
 * written together, so an edit made in a film changes the form inside the film and never the form asset. Gaps are those of the variables
 * timeline: gap {@code i} is the line before the row {@code i} of its container as it is now, and the number of rows is the end.
 * Each public edit is one change for the {@code root} owner, so it is one undo step. With a family the rows are only its own, and what
 * it moves leaves the modifiers of the other family where they are. Zero-UI.
 */
public final class ModifierFolderEditor
{
    private final ModifierStack form;
    private final ModifierStack context;
    private final ModifierFolders formFolders;
    private final ModifierFolders contextFolders;
    private final BaseValue root;
    private final ModifierFamily family;
    private final ModifierOrderWriter writer;

    /** A loose modifier, or a folder with its modifiers, while the rows are rearranged. */
    private static final class Node
    {
        private final String folder;
        private final Modifier modifier;
        private final List<Modifier> members = new ArrayList<>();

        private Node(String folder, Modifier modifier)
        {
            this.folder = folder;
            this.modifier = modifier;
        }
    }

    /**
     * Any of the stacks and folders may be {@code null}.
     *
     * @param root the value whose data holds the stacks and the folders together (what an edit notifies), or {@code null}
     */
    public ModifierFolderEditor(ModifierStack form, ModifierStack context, ModifierFolders formFolders, ModifierFolders contextFolders, BaseValue root)
    {
        this(form, context, formFolders, contextFolders, root, null);
    }

    /** @param family the only modifiers and folders it is about, or {@code null} for all of them */
    public ModifierFolderEditor(ModifierStack form, ModifierStack context, ModifierFolders formFolders, ModifierFolders contextFolders, BaseValue root, ModifierFamily family)
    {
        this.form = form;
        this.context = context;
        this.formFolders = formFolders;
        this.contextFolders = contextFolders;
        this.root = root;
        this.family = family;
        this.writer = new ModifierOrderWriter(form, context, family);
    }

    /* Reading */

    /** The rows of the timeline: folders and modifiers in evaluation order. */
    public List<Row> rows()
    {
        return ModifierFolderLayout.rows(this.writer.order(), this.folders());
    }

    /** The folders of both sides as one list (the film side wins). */
    public List<ModifierFolders.Folder> folders()
    {
        List<ModifierFolders.Folder> folders = this.allFolders();

        if (this.family != null)
        {
            List<Modifier> all = this.writer.all();

            folders.removeIf((folder) -> this.familyOf(folder, all) != this.family);
        }

        return folders;
    }

    private List<ModifierFolders.Folder> allFolders()
    {
        return ModifierFolders.merge(this.list(this.contextFolders), this.list(this.formFolders));
    }

    /** What a folder is of: what its modifiers are, or what it was made for while it is empty. */
    private ModifierFamily familyOf(ModifierFolders.Folder folder, List<Modifier> all)
    {
        for (Modifier modifier : all)
        {
            if (modifier.group.get().equals(folder.name()))
            {
                return ModifierFamily.of(modifier);
            }
        }

        return folder.family();
    }

    private ModifierFolders.Folder fresh(String name)
    {
        return ModifierFolders.Folder.of(name).withFamily(this.family == null ? ModifierFamily.MODIFIER : this.family);
    }

    public ModifierFolders.Folder folder(String name)
    {
        for (ModifierFolders.Folder folder : this.allFolders())
        {
            if (folder.name().equals(name))
            {
                return folder;
            }
        }

        return null;
    }

    public boolean isLocked(String name)
    {
        ModifierFolders.Folder folder = this.folder(name);

        return folder != null && folder.locked();
    }

    /** Whether there is a folder with the name, also of the other family: a modifier knows its folder only by the name. */
    public boolean exists(String name)
    {
        for (Row row : ModifierFolderLayout.rows(this.writer.all(), this.allFolders()))
        {
            if (row.header() && row.folder().equals(name))
            {
                return true;
            }
        }

        return false;
    }

    /* Folders */

    /** Adds an empty folder at the end; {@code false} when the name is empty or taken. */
    public boolean createFolder(String name)
    {
        String clean = name == null ? "" : name.trim();

        if (clean.isEmpty() || this.exists(clean))
        {
            return false;
        }

        List<Modifier> order = this.writer.order();
        String last = order.isEmpty() ? "" : order.get(order.size() - 1).instanceId.get();

        this.begin();
        this.writeSide().put(this.fresh(clean).withAnchors("", last));
        this.end();

        return true;
    }

    /** Adds a folder at the place of a modifier and puts the modifier in it; {@code false} when the name is taken or the modifier cannot leave its folder. */
    public boolean createFolderWith(String name, Modifier modifier)
    {
        String clean = name == null ? "" : name.trim();
        String from = modifier.group.get();

        if (clean.isEmpty() || this.exists(clean) || (!from.isEmpty() && this.isLocked(from)))
        {
            return false;
        }

        this.begin();
        this.writeSide().put(this.fresh(clean).withAnchors(modifier.instanceId.get(), ""));

        /* The empty folder sits right before the modifier by its anchor: the modifier goes into it */
        List<Node> nodes = this.nodes(this.rows());

        this.remove(nodes, modifier);
        this.folderNode(nodes, clean).members.add(modifier);
        this.apply(this.flatten(nodes));
        this.end();

        return true;
    }

    /** Renames a folder and its modifiers' group; {@code false} when the new name is empty or taken. */
    public boolean renameFolder(String from, String to)
    {
        String clean = to == null ? "" : to.trim();

        if (clean.isEmpty() || !this.exists(from) || (!clean.equals(from) && this.exists(clean)))
        {
            return false;
        }

        if (clean.equals(from))
        {
            return true;
        }

        this.begin();

        for (Row row : this.rows())
        {
            if (!row.header() && row.folder().equals(from))
            {
                row.modifier().group.set(clean);
            }
        }

        for (ModifierFolders side : this.sides())
        {
            side.rename(from, clean);
        }

        this.end();

        return true;
    }

    public void setColor(String name, int rgb)
    {
        this.begin();
        this.update(name, (folder) -> folder.withColor(rgb & 0xFFFFFF));
        this.end();
    }

    /**
     * Turns the eye of a folder on or off. A modifier only sees the folders of its own side, so the folder is written on both sides
     * (the form copy and the film) when the host has both.
     */
    public void setMuted(String name, boolean muted)
    {
        ModifierFolders.Folder shown = this.folder(name);

        this.begin();

        for (ModifierFolders side : this.sides())
        {
            ModifierFolders.Folder own = side.find(name);

            if (own != null)
            {
                side.put(own.withMuted(muted));
            }
            else if (this.form != null && this.context != null)
            {
                side.put((shown == null ? this.fresh(name) : shown).withMuted(muted));
            }
        }

        if (this.sides().stream().noneMatch((side) -> side.find(name) != null))
        {
            this.update(name, (folder) -> folder.withMuted(muted));
        }

        this.end();
    }

    public void setLocked(String name, boolean locked)
    {
        this.begin();
        this.update(name, (folder) -> folder.withLocked(locked));
        this.end();
    }

    /**
     * Removes a folder. The modifiers in it are removed too, or (when not asked) stay where they are, outside any folder. Locked
     * modifiers are removed as well.
     *
     * @param remover removes one modifier from its stack (the caller adds what else it needs), or {@code null} for a plain removal
     */
    public boolean removeFolder(String name, boolean removeModifiers, Consumer<Modifier> remover)
    {
        if (!this.exists(name))
        {
            return false;
        }

        List<Modifier> members = new ArrayList<>();

        for (Row row : this.rows())
        {
            if (!row.header() && row.folder().equals(name))
            {
                members.add(row.modifier());
            }
        }

        this.begin();

        for (Modifier modifier : members)
        {
            if (!removeModifiers)
            {
                modifier.group.set("");
            }
            else if (remover != null)
            {
                remover.accept(modifier);
            }
            else
            {
                this.removeFromStack(modifier);
            }
        }

        for (ModifierFolders side : this.sides())
        {
            side.remove(name);
        }

        this.end();

        return true;
    }

    /* Moving */

    /**
     * Puts a modifier in a folder ({@code ""}: at the root) at a gap of that container. A locked folder takes no modifier and gives
     * none back. The lock rules between modifiers apply.
     *
     * @return whether anything changed
     */
    public boolean moveModifier(Modifier modifier, String folder, int gap)
    {
        String to = folder == null ? "" : folder;
        String from = modifier.group.get();

        if (!to.equals(from) && ((!to.isEmpty() && this.isLocked(to)) || (!from.isEmpty() && this.isLocked(from))))
        {
            return false;
        }

        List<Row> rows = this.rows();
        List<Node> nodes = this.nodes(rows);
        Node target = to.isEmpty() ? null : this.folderNode(nodes, to);

        if (!to.isEmpty() && target == null)
        {
            return false;
        }

        int index = this.remove(nodes, modifier);
        int at = Math.max(0, Math.min(to.equals(from) && index < gap ? gap - 1 : gap, to.isEmpty() ? nodes.size() : target.members.size()));

        if (to.isEmpty())
        {
            nodes.add(at, new Node("", modifier));
        }
        else
        {
            target.members.add(at, modifier);
        }

        return this.commit(rows, this.flatten(nodes), modifier);
    }

    /**
     * Puts a folder at a gap of the root, with its modifiers. A locked folder does not move; it can move with locked modifiers inside
     * but not land between two locked modifiers outside it.
     *
     * @return whether anything changed
     */
    public boolean moveFolder(String name, int gap)
    {
        if (this.isLocked(name))
        {
            return false;
        }

        List<Row> rows = this.rows();
        List<Node> nodes = this.nodes(rows);
        int index = -1;

        for (int i = 0; i < nodes.size(); i++)
        {
            if (nodes.get(i).modifier == null && nodes.get(i).folder.equals(name))
            {
                index = i;
            }
        }

        if (index < 0)
        {
            return false;
        }

        Node moved = nodes.remove(index);

        nodes.add(Math.max(0, Math.min(index < gap ? gap - 1 : gap, nodes.size())), moved);

        List<Row> desired = this.flatten(nodes);

        if (!this.allowsFolderMove(desired, moved))
        {
            return false;
        }

        return this.commit(rows, desired, null);
    }

    /**
     * Moves a modifier one row up ({@code step} -1) or down (1) inside its container, passing a whole folder at the root. It does not
     * leave its folder (the drag does that).
     *
     * @return whether it moved
     */
    public boolean moveStep(Modifier modifier, int step)
    {
        List<Node> nodes = this.nodes(this.rows());

        for (int i = 0; i < nodes.size(); i++)
        {
            Node node = nodes.get(i);

            if (node.modifier == modifier)
            {
                int to = i + step;

                return to >= 0 && to < nodes.size() && this.moveModifier(modifier, "", step > 0 ? to + 1 : to);
            }

            int member = this.identityIndex(node.members, modifier);

            if (member >= 0)
            {
                int to = member + step;

                return to >= 0 && to < node.members.size() && this.moveModifier(modifier, node.folder, step > 0 ? to + 1 : to);
            }
        }

        return false;
    }

    /**
     * Takes a modifier out of its folder to the root: above the folder when it is its first modifier, else right below it.
     *
     * @return whether it moved (a locked folder keeps it)
     */
    public boolean removeFromFolder(Modifier modifier)
    {
        List<Node> nodes = this.nodes(this.rows());

        for (int i = 0; i < nodes.size(); i++)
        {
            int member = this.identityIndex(nodes.get(i).members, modifier);

            if (member >= 0)
            {
                return this.moveModifier(modifier, "", member == 0 ? i : i + 1);
            }
        }

        return false;
    }

    /* Internals */

    private boolean allowsFolderMove(List<Row> desired, Node moved)
    {
        List<Modifier> mods = this.modifiers(desired);

        if (moved.members.isEmpty())
        {
            return true;
        }

        int first = this.identityIndex(mods, moved.members.get(0));
        int last = first + moved.members.size() - 1;
        boolean above = first > 0 && mods.get(first - 1).locked.get();
        boolean below = last < mods.size() - 1 && mods.get(last + 1).locked.get();

        return !(above && below);
    }

    /** Applies the rows asked for, after the lock rules for a single modifier; {@code false} when nothing changes. */
    private boolean commit(List<Row> before, List<Row> desired, Modifier single)
    {
        if (this.same(before, desired))
        {
            return false;
        }

        if (single != null)
        {
            List<Modifier> mods = this.modifiers(before);
            int from = this.identityIndex(mods, single);
            int to = this.identityIndex(this.modifiers(desired), single);

            if (!ModifierLockRules.allowsMove(mods, from, to))
            {
                return false;
            }
        }

        this.begin();
        this.apply(desired);
        this.end();

        return true;
    }

    /** Writes the rows: the group of each modifier, the order of the stacks and the anchors of the empty folders. */
    private void apply(List<Row> desired)
    {
        for (Row row : desired)
        {
            if (!row.header() && !row.modifier().group.get().equals(row.folder()))
            {
                row.modifier().group.set(row.folder());
            }
        }

        this.writer.write(this.modifiers(desired));

        for (int i = 0; i < desired.size(); i++)
        {
            Row row = desired.get(i);

            if (row.header() && (i + 1 >= desired.size() || desired.get(i + 1).header() || !desired.get(i + 1).folder().equals(row.folder())))
            {
                this.anchor(row.folder(), this.neighbour(desired, i, 1), this.neighbour(desired, i, -1));
            }
        }
    }

    private void anchor(String folder, String before, String after)
    {
        this.update(folder, (value) -> value.withAnchors(before, after));
    }

    private String neighbour(List<Row> rows, int index, int step)
    {
        for (int i = index + step; i >= 0 && i < rows.size(); i += step)
        {
            if (!rows.get(i).header())
            {
                return rows.get(i).modifier().instanceId.get();
            }
        }

        return "";
    }

    private List<Node> nodes(List<Row> rows)
    {
        List<Node> nodes = new ArrayList<>();

        for (Row row : rows)
        {
            if (row.header())
            {
                nodes.add(new Node(row.folder(), null));
            }
            else if (row.folder().isEmpty())
            {
                nodes.add(new Node("", row.modifier()));
            }
            else
            {
                nodes.get(nodes.size() - 1).members.add(row.modifier());
            }
        }

        return nodes;
    }

    private List<Row> flatten(List<Node> nodes)
    {
        List<Row> rows = new ArrayList<>();

        for (Node node : nodes)
        {
            if (node.modifier != null)
            {
                rows.add(new Row("", node.modifier));
            }
            else
            {
                rows.add(new Row(node.folder, null));

                for (Modifier member : node.members)
                {
                    rows.add(new Row(node.folder, member));
                }
            }
        }

        return rows;
    }

    private Node folderNode(List<Node> nodes, String name)
    {
        for (Node node : nodes)
        {
            if (node.modifier == null && node.folder.equals(name))
            {
                return node;
            }
        }

        return null;
    }

    /** Takes a modifier out of its container; returns the place it had there. */
    private int remove(List<Node> nodes, Modifier modifier)
    {
        for (int i = 0; i < nodes.size(); i++)
        {
            Node node = nodes.get(i);

            if (node.modifier == modifier)
            {
                nodes.remove(i);

                return i;
            }

            int member = this.identityIndex(node.members, modifier);

            if (member >= 0)
            {
                node.members.remove(member);

                return member;
            }
        }

        return -1;
    }

    private boolean same(List<Row> a, List<Row> b)
    {
        if (a.size() != b.size())
        {
            return false;
        }

        for (int i = 0; i < a.size(); i++)
        {
            if (a.get(i).modifier() != b.get(i).modifier() || !a.get(i).folder().equals(b.get(i).folder()))
            {
                return false;
            }
        }

        return true;
    }

    private List<Modifier> modifiers(List<Row> rows)
    {
        List<Modifier> mods = new ArrayList<>();

        for (Row row : rows)
        {
            if (!row.header())
            {
                mods.add(row.modifier());
            }
        }

        return mods;
    }

    private int identityIndex(List<Modifier> list, Modifier modifier)
    {
        for (int i = 0; i < list.size(); i++)
        {
            if (list.get(i) == modifier)
            {
                return i;
            }
        }

        return -1;
    }

    private void removeFromStack(Modifier modifier)
    {
        if (this.form != null && this.identityIndex(this.form.getAllTyped(), modifier) >= 0)
        {
            this.form.removeModifier(modifier);
        }
        else if (this.context != null)
        {
            this.context.removeModifier(modifier);
        }
    }

    /* Sides */

    private List<ModifierFolders> sides()
    {
        List<ModifierFolders> sides = new ArrayList<>();

        if (this.contextFolders != null)
        {
            sides.add(this.contextFolders);
        }

        if (this.formFolders != null)
        {
            sides.add(this.formFolders);
        }

        return sides;
    }

    /** Where a new folder is written: the film side when there is one, else the form side. */
    private ModifierFolders writeSide()
    {
        return this.contextFolders != null ? this.contextFolders : this.formFolders;
    }

    private List<ModifierFolders.Folder> list(ModifierFolders side)
    {
        return side == null ? new ArrayList<>() : side.get();
    }

    /** Changes the folder on every side that has it, or makes it on the write side when none has it (a folder known only by its modifiers). */
    private void update(String name, UnaryOperator<ModifierFolders.Folder> change)
    {
        boolean found = false;

        for (ModifierFolders side : this.sides())
        {
            ModifierFolders.Folder folder = side.find(name);

            if (folder != null)
            {
                side.put(change.apply(folder));
                found = true;
            }
        }

        if (!found && this.writeSide() != null)
        {
            this.writeSide().put(change.apply(this.fresh(name)));
        }
    }

    private void begin()
    {
        if (this.root != null)
        {
            this.root.preNotify();
        }
    }

    private void end()
    {
        if (this.root != null)
        {
            this.root.postNotify();
        }
    }
}
