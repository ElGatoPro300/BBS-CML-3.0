package mchorse.bbs_mod.ui.film.project;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.project.ProjectAssetSource;
import mchorse.bbs_mod.film.project.ProjectReferenceWalker;
import mchorse.bbs_mod.film.project.ReferenceRole;
import mchorse.bbs_mod.forms.structure.StructureManager;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.resources.StructureIds;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Adds to the assets the structures that a film uses from the save of its world, which nobody else has. */
public final class WorldStructureAssets implements ProjectAssetSource
{
    private static final String FOLDER = StructureIds.FOLDER + "/world/";

    private final ProjectAssetSource assets;
    private final Map<String, Path> structures = new HashMap<>();
    private final Set<String> missing = new TreeSet<>();

    public WorldStructureAssets(ProjectAssetSource assets)
    {
        this.assets = assets;
    }

    /** Points the structures of the world of this copy of a film at the assets they are exported as. */
    public void adopt(MapType film) throws IOException
    {
        ProjectReferenceWalker.walk(film, true, (role, value) ->
            role == ReferenceRole.STRUCTURE && !StructureIds.isAsset(value) ? this.adopt(value) : value);
    }

    private String adopt(String id)
    {
        Path file = find(id);

        if (file == null)
        {
            /* The ones of the game, a data pack or a mod keep their id: they are not of the world */
            if (!StructureManager.isBuiltIn(id))
            {
                this.missing.add(id);
            }

            return id;
        }

        int colon = id.indexOf(':');
        String namespace = colon < 0 ? "minecraft" : id.substring(0, colon);
        String name = StringUtils.removeExtension(StructureIds.withExtension(id.substring(colon + 1)));
        String path = FOLDER + namespace + "/" + name + "." + StringUtils.extension(file.getFileName().toString());

        this.structures.put(path, file);

        return StructureIds.assetId(path);
    }

    private static Path find(String id)
    {
        try
        {
            return StructureManager.findWorldFile(id);
        }
        catch (InvalidPathException invalid)
        {
            /* An id typed by hand can be no path at all */
            return null;
        }
    }

    /** @return the ids of the structures that are neither in the world nor in the game */
    public List<String> getMissing()
    {
        return new ArrayList<>(this.missing);
    }

    @Override
    public boolean isFile(String name) throws IOException
    {
        return this.structures.containsKey(name) || this.assets.isFile(name);
    }

    @Override
    public List<String> list(String directory) throws IOException
    {
        return this.assets.list(directory);
    }

    @Override
    public InputStream open(String name) throws IOException
    {
        Path structure = this.structures.get(name);

        return structure == null ? this.assets.open(name) : Files.newInputStream(structure);
    }
}
