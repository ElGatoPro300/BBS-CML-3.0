package mchorse.bbs_mod.modifiers.folders;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.modifiers.model.ModifierFamily;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The folders of one side of the modifiers timeline (the form side or the film side), next to the stack they belong to so they are
 * saved and undone with it. A modifier points to its folder by name ({@code Modifier#group}); this keeps what the name alone cannot say:
 * the look (colour), the padlock, and, for a folder with no modifier, where it sits (the anchors). Sparse: written only when not
 * empty. Zero-UI.
 */
public class ModifierFolders extends BaseValueBasic<List<ModifierFolders.Folder>>
{
    /**
     * One folder.
     *
     * @param color      RGB, or -1 for the automatic one
     * @param muted      the eye of the folder: while it is off none of the modifiers in it is applied (their own eye is kept)
     * @param runsBefore instance id of the modifier right below the folder (used only while it is empty), or an empty text
     * @param runsAfter  instance id of the modifier right above the folder (the fallback of {@code runsBefore})
     * @param family     what it was made for: a folder holds modifiers or constraints, never both
     */
    public record Folder(String name, int color, boolean locked, boolean muted, String runsBefore, String runsAfter, ModifierFamily family)
    {
        public static Folder of(String name)
        {
            return new Folder(name, -1, false, false, "", "", ModifierFamily.MODIFIER);
        }

        public Folder withName(String name)
        {
            return new Folder(name, this.color, this.locked, this.muted, this.runsBefore, this.runsAfter, this.family);
        }

        public Folder withColor(int color)
        {
            return new Folder(this.name, color, this.locked, this.muted, this.runsBefore, this.runsAfter, this.family);
        }

        public Folder withLocked(boolean locked)
        {
            return new Folder(this.name, this.color, locked, this.muted, this.runsBefore, this.runsAfter, this.family);
        }

        public Folder withMuted(boolean muted)
        {
            return new Folder(this.name, this.color, this.locked, muted, this.runsBefore, this.runsAfter, this.family);
        }

        public Folder withAnchors(String runsBefore, String runsAfter)
        {
            return new Folder(this.name, this.color, this.locked, this.muted, runsBefore, runsAfter, this.family);
        }

        public Folder withFamily(ModifierFamily family)
        {
            return new Folder(this.name, this.color, this.locked, this.muted, this.runsBefore, this.runsAfter, family);
        }
    }

    public ModifierFolders(String id)
    {
        super(id, new ArrayList<>());
    }

    /**
     * Whether an owner writes this child: an empty list of folders is not written. Owners call it from their {@code canPersist}.
     */
    public static boolean persists(BaseValue value)
    {
        return !(value instanceof ModifierFolders folders) || !folders.get().isEmpty();
    }

    /**
     * The folders of two sides as one list: those of the primary side, then the ones only the other side has. When both sides define
     * a name, the primary one wins.
     */
    public static List<Folder> merge(List<Folder> primary, List<Folder> other)
    {
        Map<String, Folder> merged = new LinkedHashMap<>();

        for (Folder folder : primary)
        {
            merged.putIfAbsent(folder.name(), folder);
        }

        for (Folder folder : other)
        {
            merged.putIfAbsent(folder.name(), folder);
        }

        return new ArrayList<>(merged.values());
    }

    @Override
    protected List<Folder> copyValue(List<Folder> value)
    {
        return value == null ? new ArrayList<>() : new ArrayList<>(value);
    }

    public Folder find(String name)
    {
        for (Folder folder : this.get())
        {
            if (folder.name().equals(name))
            {
                return folder;
            }
        }

        return null;
    }

    /** Adds the folder, or replaces the one with its name keeping its place. One notification. */
    public void put(Folder folder)
    {
        List<Folder> next = new ArrayList<>(this.get());

        for (int i = 0; i < next.size(); i++)
        {
            if (next.get(i).name().equals(folder.name()))
            {
                next.set(i, folder);
                this.set(next);

                return;
            }
        }

        next.add(folder);
        this.set(next);
    }

    /**
     * Adds the folders whose name is not here yet, and leaves the ones that are, as one change.
     *
     * @return the names that were added
     */
    public List<String> putMissing(List<Folder> folders)
    {
        List<Folder> next = new ArrayList<>(this.get());
        List<String> added = new ArrayList<>();

        for (Folder folder : folders)
        {
            if (this.find(folder.name()) == null && !added.contains(folder.name()))
            {
                next.add(folder);
                added.add(folder.name());
            }
        }

        if (!added.isEmpty())
        {
            this.set(next);
        }

        return added;
    }

    /** Takes the folder with a name out; {@code false} when there is none. */
    public boolean remove(String name)
    {
        List<Folder> next = new ArrayList<>(this.get());

        if (!next.removeIf((folder) -> folder.name().equals(name)))
        {
            return false;
        }

        this.set(next);

        return true;
    }

    /** Gives a folder another name, keeping its place; {@code false} when there is none. */
    public boolean rename(String from, String to)
    {
        List<Folder> next = new ArrayList<>(this.get());

        for (int i = 0; i < next.size(); i++)
        {
            if (next.get(i).name().equals(from))
            {
                next.set(i, next.get(i).withName(to));
                this.set(next);

                return true;
            }
        }

        return false;
    }

    /**
     * The owner's data has no key for this list when it was empty (or the data is older than the folders): loading it must leave no
     * folders behind.
     */
    public void clearIfAbsent(BaseType ownerData)
    {
        if (ownerData != null && ownerData.isMap() && !ownerData.asMap().has(this.getId()))
        {
            this.value.clear();
        }
    }

    @Override
    public BaseType toData()
    {
        ListType list = new ListType();

        for (Folder folder : this.value)
        {
            MapType map = new MapType();

            map.putString("name", folder.name());

            if (folder.color() >= 0)
            {
                map.putInt("color", folder.color());
            }

            if (folder.locked())
            {
                map.putBool("locked", true);
            }

            if (folder.muted())
            {
                map.putBool("muted", true);
            }

            if (!folder.runsBefore().isEmpty())
            {
                map.putString("runs_before", folder.runsBefore());
            }

            if (!folder.runsAfter().isEmpty())
            {
                map.putString("runs_after", folder.runsAfter());
            }

            if (folder.family() != ModifierFamily.MODIFIER)
            {
                map.putString("family", folder.family().id);
            }

            list.add(map);
        }

        return list;
    }

    @Override
    public void fromData(BaseType data)
    {
        this.value.clear();

        if (!data.isList())
        {
            return;
        }

        for (BaseType type : data.asList())
        {
            if (type.isMap() && type.asMap().has("name"))
            {
                MapType map = type.asMap();

                this.value.add(new Folder(
                    map.getString("name"),
                    map.has("color") ? map.getInt("color") : -1,
                    map.getBool("locked", false),
                    map.getBool("muted", false),
                    map.getString("runs_before", ""),
                    map.getString("runs_after", ""),
                    ModifierFamily.byId(map.getString("family", ""))
                ));
            }
        }
    }
}
