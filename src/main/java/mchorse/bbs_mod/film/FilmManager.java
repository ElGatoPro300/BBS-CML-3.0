package mchorse.bbs_mod.film;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.api.events.FilmLoadEvent;
import mchorse.bbs_mod.data.DataParser;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.manager.BaseManager;
import mchorse.bbs_mod.utils.manager.storage.CompressedDataStorage;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Supplier;

public class FilmManager extends BaseManager<Film>
{
    public FilmManager(Supplier<File> folder)
    {
        super(folder);

        this.backUps = true;
        this.storage = new CompressedDataStorage();
    }

    @Override
    protected boolean isData(File file)
    {
        return super.isData(file) || file.getName().endsWith(".json");
    }

    @Override
    public boolean exists(String id)
    {
        return super.exists(id) || new File(this.getFolder(), id + ".json").isFile();
    }

    @Override
    public Film load(String id)
    {
        try
        {
            Path root = this.getFolder().toPath().toRealPath();
            Path source = this.getFile(id).toPath().toAbsolutePath().normalize();
            boolean json = !Files.isRegularFile(source);
            if (json) source = root.resolve(id + ".json").normalize();
            source = source.toRealPath();
            if (!source.startsWith(root) || Files.size(source) > 67108864L) return null;
            MapType data = json ? DataParser.parse(Files.readString(source)).asMap() : this.storage.load(source.toFile());
            FilmLoadEvent event = new FilmLoadEvent(this, id, source, data);
            BBSMod.events.post(event);
            if (event.isRejected() || event.id().isBlank()) return null;
            Path destination = this.getFile(event.id()).toPath().toAbsolutePath().normalize();
            if (!destination.startsWith(root)) return null;
            return this.create(event.id(), event.data());
        }
        catch (Exception exception)
        {
            exception.printStackTrace();
            return null;
        }
    }

    @Override
    protected Film createData(String id, MapType mapType)
    {
        Film film = new Film();

        if (mapType != null)
        {
            film.fromData(mapType);
        }

        return film;
    }

    @Override
    protected String getExtension()
    {
        return ".dat";
    }
}
