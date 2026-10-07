package mchorse.bbs_mod.ui.dashboard.addons;

import mchorse.bbs_mod.resources.ISourcePack;
import mchorse.bbs_mod.resources.Link;

import net.fabricmc.loader.api.FabricLoader;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Reads mod icons through their original filesystem, including packaged JAR resources. */
public final class AddonIconSourcePack implements ISourcePack
{
    public static final String PREFIX = "cml-addon-icons";

    private final Map<String, Optional<Path>> icons = new HashMap<>();

    private synchronized Optional<Path> resolve(String id)
    {
        return this.icons.computeIfAbsent(id, key -> FabricLoader.getInstance().getModContainer(key)
            .flatMap(mod -> mod.getMetadata().getIconPath(64).flatMap(mod::findPath))
            .filter(Files::isRegularFile));
    }

    @Override
    public String getPrefix()
    {
        return PREFIX;
    }

    @Override
    public boolean hasAsset(Link link)
    {
        return PREFIX.equals(link.source) && this.resolve(link.path).isPresent();
    }

    @Override
    public InputStream getAsset(Link link) throws IOException
    {
        if (!PREFIX.equals(link.source))
        {
            throw new IOException(link.toString());
        }

        return Files.newInputStream(this.resolve(link.path).orElseThrow(() -> new IOException(link.toString())));
    }

    @Override
    public File getFile(Link link)
    {
        return null;
    }

    @Override
    public Link getLink(File file)
    {
        return null;
    }

    @Override
    public void getLinksFromPath(Collection<Link> links, Link link, boolean recursive)
    {}
}
