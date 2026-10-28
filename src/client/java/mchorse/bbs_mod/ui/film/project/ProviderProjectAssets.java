package mchorse.bbs_mod.ui.film.project;

import mchorse.bbs_mod.film.project.ProjectAssetSource;
import mchorse.bbs_mod.film.project.ProjectPaths;
import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.Link;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Uses the same external, bundled and addon asset precedence as the client. */
public final class ProviderProjectAssets implements ProjectAssetSource
{
    private final AssetProvider provider;
    private final Path root;

    public ProviderProjectAssets(AssetProvider provider, Path root)
    {
        this.provider = provider;
        this.root = root;
    }

    @Override
    public boolean isFile(String name) throws IOException
    {
        if (Files.isDirectory(ProjectPaths.resolve(this.root, name))) return false;
        if (!this.provider.getLinksFromPath(Link.assets(name), false).isEmpty()) return false;
        try (InputStream input = this.open(name))
        {
            return input != null;
        }
        catch (FileNotFoundException missing)
        {
            return false;
        }
    }

    @Override
    public List<String> list(String directory) throws IOException
    {
        ProjectPaths.resolve(this.root, directory);
        List<String> files = new ArrayList<>();
        for (Link link : this.provider.getLinksFromPath(Link.assets(directory), true))
        {
            if (!link.path.endsWith("/"))
            {
                ProjectPaths.resolve(this.root, link.path);
                files.add(link.path);
            }
        }
        return files;
    }

    @Override
    public InputStream open(String name) throws IOException
    {
        ProjectPaths.resolve(this.root, name);
        InputStream input = this.provider.getAsset(Link.assets(name));
        if (input == null) throw new FileNotFoundException("Missing project asset: " + name);
        return input;
    }
}
