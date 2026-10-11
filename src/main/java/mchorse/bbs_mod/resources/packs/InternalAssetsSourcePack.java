package mchorse.bbs_mod.resources.packs;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.resources.ISourcePack;
import mchorse.bbs_mod.resources.Link;

import net.fabricmc.loader.api.FabricLoader;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.JarURLConnection;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipFile;

/** Internal resources can occupy several Fabric roots or separate classpath outputs. */
public class InternalAssetsSourcePack implements ISourcePack
{
    private final String prefix;
    private final String internalPrefix;
    private final Class<?> clazz;
    private final String modId;
    private List<Path> roots;
    private List<String> archiveEntries;

    private static String inferModId(String internalPrefix)
    {
        String[] parts = internalPrefix.split("/");

        return parts.length > 1 && parts[0].equals("assets") ? parts[1] : "";
    }

    public InternalAssetsSourcePack()
    {
        this(Link.ASSETS, "assets/bbs/assets", InternalAssetsSourcePack.class, BBSMod.MOD_ID);
    }

    public InternalAssetsSourcePack(String prefix, String internalPrefix, Class<?> clazz)
    {
        this(prefix, internalPrefix, clazz, inferModId(internalPrefix));
    }

    public InternalAssetsSourcePack(String prefix, String internalPrefix, Class<?> clazz, String modId)
    {
        this.prefix = prefix;
        this.internalPrefix = internalPrefix.replaceAll("^/+|/+$", "");
        this.clazz = clazz;
        this.modId = modId;
    }

    private List<Path> getRoots()
    {
        if (this.roots != null)
        {
            return this.roots;
        }

        Set<Path> found = new LinkedHashSet<>();
        FabricLoader.getInstance().getModContainer(this.modId).ifPresent(mod ->
        {
            for (Path root : mod.getRootPaths())
            {
                Path assets = root.resolve(this.internalPrefix);

                if (Files.isDirectory(assets))
                {
                    found.add(assets);
                }
            }
        });

        /* Loom/IDE outputs may expose resources separately from the mod's class root. */
        try
        {
            Enumeration<URL> resources = this.clazz.getClassLoader().getResources(this.internalPrefix);

            while (resources.hasMoreElements())
            {
                URL resource = resources.nextElement();

                if (resource.getProtocol().equals("file"))
                {
                    found.add(Paths.get(resource.toURI()));
                }
            }
        }
        catch (Exception exception)
        {
            throw new IllegalStateException("Cannot discover internal resources: " + this.internalPrefix, exception);
        }

        this.roots = new ArrayList<>(found);

        return this.roots;
    }

    private Path resolve(Path root, String path)
    {
        Path candidate = root.resolve(path).normalize();

        return candidate.startsWith(root.normalize()) ? candidate : null;
    }

    @Override
    public String getPrefix()
    {
        return this.prefix;
    }

    @Override
    public boolean hasAsset(Link link)
    {
        for (Path root : this.getRoots())
        {
            Path path = this.resolve(root, link.path);

            if (path != null && Files.isRegularFile(path))
            {
                return true;
            }
        }

        return this.clazz.getClassLoader().getResource(this.internalPrefix + "/" + link.path) != null;
    }

    @Override
    public InputStream getAsset(Link link) throws IOException
    {
        for (Path root : this.getRoots())
        {
            Path path = this.resolve(root, link.path);

            if (path != null && Files.isRegularFile(path))
            {
                return Files.newInputStream(path);
            }
        }

        return this.clazz.getClassLoader().getResourceAsStream(this.internalPrefix + "/" + link.path);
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
    {
        Set<Link> found = new LinkedHashSet<>();

        for (Path root : this.getRoots())
        {
            Path folder = this.resolve(root, link.path);

            if (folder == null || !Files.isDirectory(folder))
            {
                continue;
            }

            try (Stream<Path> paths = Files.walk(folder, recursive ? Integer.MAX_VALUE : 1))
            {
                paths.filter(path -> !path.equals(folder)).forEach(path -> found.add(new Link(this.prefix,
                    root.relativize(path).toString().replace('\\', '/') + (Files.isDirectory(path) ? "/" : ""))));
            }
            catch (IOException exception)
            {
                throw new UncheckedIOException(exception);
            }
        }

        /* A development classpath may mix resource directories and dependency JARs. */
        this.listClasspathArchives(found, link, recursive);

        links.addAll(found);
    }

    private void listClasspathArchives(Collection<Link> links, Link link, boolean recursive)
    {
        if (this.archiveEntries == null)
        {
            this.archiveEntries = this.readClasspathArchives();
        }

        String parent = link.path.replaceAll("/+$", "");
        parent = parent.isEmpty() ? "" : parent + "/";

        for (String entry : this.archiveEntries)
        {
            if (!entry.startsWith(parent) || entry.equals(parent))
            {
                continue;
            }

            String suffix = entry.substring(parent.length());
            int separator = suffix.indexOf('/');
            String path = !recursive && separator >= 0 ? parent + suffix.substring(0, separator + 1) : entry;
            links.add(new Link(this.prefix, path));
        }
    }

    private List<String> readClasspathArchives()
    {
        Set<Path> archives = new LinkedHashSet<>();
        Set<String> entries = new LinkedHashSet<>();

        try
        {
            Enumeration<URL> resources = this.clazz.getClassLoader().getResources(this.internalPrefix);

            while (resources.hasMoreElements())
            {
                URL url = resources.nextElement();

                if (url.getProtocol().equals("jar"))
                {
                    archives.add(Paths.get(((JarURLConnection) url.openConnection()).getJarFileURL().toURI()));
                }
            }

            if (this.clazz.getProtectionDomain().getCodeSource() != null)
            {
                URL location = this.clazz.getProtectionDomain().getCodeSource().getLocation();

                if (location.getProtocol().equals("file") && Files.isRegularFile(Paths.get(location.toURI())))
                {
                    archives.add(Paths.get(location.toURI()));
                }
            }

            if (this.clazz.getClassLoader() instanceof URLClassLoader loader)
            {
                for (URL location : loader.getURLs())
                {
                    if (location.getProtocol().equals("file") && Files.isRegularFile(Paths.get(location.toURI())))
                    {
                        archives.add(Paths.get(location.toURI()));
                    }
                }
            }

            for (Path archive : archives)
            {
                try (ZipFile zip = new ZipFile(archive.toFile()))
                {
                    zip.stream().map(entry -> entry.getName()).filter(name -> name.startsWith(this.internalPrefix + "/"))
                        .forEach(name ->
                        {
                            String relative = name.substring(this.internalPrefix.length() + 1);
                            entries.add(relative);

                            for (int index = relative.indexOf('/'); index >= 0; index = relative.indexOf('/', index + 1))
                            {
                                entries.add(relative.substring(0, index + 1));
                            }
                        });
                }
            }
        }
        catch (Exception exception)
        {
            throw new IllegalStateException("Cannot list internal resources: " + this.internalPrefix, exception);
        }

        return new ArrayList<>(entries);
    }
}
