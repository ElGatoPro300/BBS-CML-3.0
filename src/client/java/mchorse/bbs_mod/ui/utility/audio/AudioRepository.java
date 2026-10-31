package mchorse.bbs_mod.ui.utility.audio;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.audio.AudioDocument;
import mchorse.bbs_mod.audio.ColorCode;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.dashboard.openasset.OpenAssetAssetCatalog;
import mchorse.bbs_mod.utils.repos.IRepository;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

/** Repository for existing audio assets and their compatible color-code sidecars. */
public final class AudioRepository implements IRepository<AudioDocument>
{
    public static Link link(String id)
    {
        return id.contains(":") ? Link.create(id) : Link.assets("audio/" + id);
    }

    public static String id(Link link)
    {
        return Link.isAssets(link) && link.path.startsWith("audio/") ? link.path.substring(6) : link.toString();
    }

    @Override
    public AudioDocument create(String id, MapType data)
    {
        throw new UnsupportedOperationException("Import an audio asset before editing annotations");
    }

    @Override
    public void load(String id, Consumer<AudioDocument> callback)
    {
        AudioDocument document = new AudioDocument(id);
        List<ColorCode> codes = BBSModClient.getSounds().readColorCodes(link(id));
        if (codes != null)
        {
            document.codes.get().addAll(codes);
        }
        callback.accept(document);
    }

    @Override
    public void save(String id, MapType data)
    {
        Link audio = link(id);
        File file = BBSMod.getProvider().getFile(new Link(audio.source, audio.path + ".json"));
        if (file == null)
        {
            throw new IllegalArgumentException("Audio annotations are not writable: " + id);
        }
        try
        {
            DataToString.write(file, data.getList("codes"), true);
            BBSModClient.getSounds().deleteSound(audio);
        }
        catch (IOException e)
        {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void requestKeys(Consumer<Collection<String>> callback)
    {
        callback.accept(OpenAssetAssetCatalog.listAudios());
    }

    @Override
    public File getFolder()
    {
        return new File(BBSMod.getAssetsFolder(), "audio");
    }

    @Override
    public void rename(String id, String name)
    {
        throw new UnsupportedOperationException();
    }

    @Override
    public void delete(String id)
    {
        throw new UnsupportedOperationException();
    }

    @Override
    public void addFolder(String path, Consumer<Boolean> callback)
    {
        callback.accept(false);
    }

    @Override
    public void renameFolder(String path, String name, Consumer<Boolean> callback)
    {
        callback.accept(false);
    }

    @Override
    public void deleteFolder(String path, Consumer<Boolean> callback)
    {
        callback.accept(false);
    }
}
