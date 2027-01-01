package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.cubic.CubicLoader;
import mchorse.bbs_mod.cubic.model.loaders.IModelLoader;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.models.editor.ModelGeometryCommands;
import mchorse.bbs_mod.models.editor.ModelGeometryDocument;
import mchorse.bbs_mod.resources.Link;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Collection;

/** Native-file adapter with the same source selection as the cubic runtime loader. */
final class ModelGeometryRepository
{
    private final Link source;
    /** The geometry as it was saved. */
    private MapType saved;
    /** The same as it is read from the file, which gives some numbers back as other types. */
    private MapType onDisk;

    ModelGeometryRepository(String id)
    {
        Link folder = id.contains(":") ? Link.create(id) : Link.assets("models/" + id);
        Collection<Link> links = BBSMod.getProvider().getLinksFromPath(folder, false);
        this.source = IModelLoader.getLink(folder.combine("model.bbs.json"), links, ".bbs.json");
        if (this.source == null)
        {
            throw new IllegalArgumentException("No native model geometry: " + id);
        }
    }

    private MapType read()
    {
        try (InputStream stream = BBSMod.getProvider().getAsset(this.source))
        {
            return CubicLoader.loadFile(stream);
        }
        catch (IOException e)
        {
            throw new UncheckedIOException(e);
        }
    }

    ModelGeometryDocument load(String id)
    {
        this.saved = this.read();
        this.onDisk = this.saved;
        return new ModelGeometryDocument(id, this.saved);
    }

    boolean isEdited(ModelGeometryDocument document)
    {
        return !document.source().equals(this.saved);
    }

    /** Whether something else wrote the file. */
    boolean isOutdated()
    {
        return !this.read().equals(this.onDisk);
    }

    String getFile()
    {
        return this.source.path;
    }

    void save(ModelGeometryDocument document)
    {
        MapType edited = document.source();
        if (edited.equals(this.saved))
        {
            return;
        }
        ModelGeometryCommands.validate(edited);
        if (this.isOutdated())
        {
            throw new IllegalStateException("Geometry changed outside this document: " + this.source);
        }
        File target = BBSMod.getProvider().getFile(this.source);
        if (target == null)
        {
            throw new IllegalArgumentException("Geometry is not writable: " + this.source);
        }
        try
        {
            DataToString.write(target, edited, true);
            this.saved = edited;
            this.onDisk = this.read();
        }
        catch (IOException e)
        {
            throw new UncheckedIOException(e);
        }
    }
}
