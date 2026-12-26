package mchorse.bbs_mod.film.project;

import mchorse.bbs_mod.data.DataParser;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.storage.DataBytesStorage;
import mchorse.bbs_mod.data.storage.DataGzipStorage;
import mchorse.bbs_mod.data.storage.DataStorage;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.film.world.WorldBundle;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Portable ZIP transport. Game repositories and UI callbacks belong to the client adapter. */
public final class FilmProjectArchive
{
    private static final long MAX_TOTAL = 2L * 1024L * 1024L * 1024L;
    private static final int MAX_FILM = 64 * 1024 * 1024;

    private FilmProjectArchive()
    {}

    public static List<String> write(Path destination, MapType film, Path assets, String name) throws IOException
    {
        return write(destination, film, ProjectAssetSource.directory(assets), name);
    }

    public static List<String> write(Path destination, MapType film, ProjectAssetSource assets, String name) throws IOException
    {
        return write(destination, film, assets, name, null);
    }

    /**
     * @param world the baked world to add (its schematic is declared as an asset, its section goes in the manifest), or null
     * @return the files the film needs that were not found, empty when the project is complete
     */
    public static List<String> write(Path destination, MapType film, ProjectAssetSource assets, String name, WorldBundle world) throws IOException
    {
        ProjectDependencies dependencies = new ProjectDependencies(assets);
        Set<String> files = new HashSet<>(dependencies.collect(film));

        if (world != null && !files.add(world.path()))
        {
            throw new IOException("Project asset collides with the world schematic: " + world.path());
        }

        MapType manifest = new MapType();
        manifest.putString("format", "bbs-film-project");
        manifest.putInt("version", 1);
        manifest.putString("name", name);
        ListType entries = new ListType();
        files.stream().sorted().forEach(path -> entries.add(new StringType(path)));
        manifest.put("assets", entries);

        if (world != null)
        {
            manifest.put("world", world.section());
        }

        Files.createDirectories(destination.toAbsolutePath().getParent());
        Path temporary = Files.createTempFile(destination.toAbsolutePath().getParent(), ".bbs-project-", ".tmp");
        try
        {
            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(temporary)))
            {
                DataBytesStorage bytes = new DataBytesStorage();
                new DataGzipStorage(bytes).write(film);
                put(zip, "film.dat", bytes.getBytes());
                put(zip, "manifest.json", DataToString.toString(manifest, true).getBytes(StandardCharsets.UTF_8));
                long total = 0L;
                for (String file : files.stream().sorted().toList())
                {
                    zip.putNextEntry(new ZipEntry("assets/" + file));
                    try (InputStream input = world != null && file.equals(world.path()) ? new ByteArrayInputStream(world.schematic()) : assets.open(file))
                    {
                        byte[] buffer = new byte[8192];
                        int count;
                        while ((count = input.read(buffer)) != -1)
                        {
                            total += count;
                            if (total > MAX_TOTAL) throw new IOException("Project exceeds archive size limit");
                            zip.write(buffer, 0, count);
                        }
                    }
                    zip.closeEntry();
                }
            }
            Files.move(temporary, destination);
        }
        finally
        {
            Files.deleteIfExists(temporary);
        }

        return dependencies.getMissing();
    }

    private static void put(ZipOutputStream zip, String name, byte[] bytes) throws IOException
    {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(bytes);
        zip.closeEntry();
    }

    public static ProjectImport read(Path source) throws IOException
    {
        Path stage = Files.createTempDirectory("bbs-project-");
        boolean success = false;
        try (ZipFile zip = new ZipFile(source.toFile()))
        {
            Set<String> names = new HashSet<>();
            Set<String> assets = new HashSet<>();
            long total = 0L;
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements())
            {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                ProjectPaths.validate(entry.isDirectory() && name.endsWith("/") ? name.substring(0, name.length() - 1) : name);
                if (!names.add(name.toLowerCase(Locale.ROOT)) || names.size() > 10000)
                    throw new IOException("Duplicate entries or too many archive entries");
                if (entry.isDirectory()) continue;
                if (!name.equals("film.dat") && !name.equals("manifest.json") && !name.startsWith("assets/"))
                    throw new IOException("Unsupported project entry: " + name);
                Path target = ProjectPaths.resolve(stage, name);
                Files.createDirectories(target.getParent());
                try (InputStream input = zip.getInputStream(entry); OutputStream output = Files.newOutputStream(target))
                {
                    byte[] buffer = new byte[8192];
                    int read;
                    long size = 0L;
                    while ((read = input.read(buffer)) != -1)
                    {
                        total += read;
                        size += read;
                        if (total > MAX_TOTAL || (!name.startsWith("assets/") && size > MAX_FILM))
                            throw new IOException("Project exceeds archive size limit");
                        output.write(buffer, 0, read);
                    }
                }
                if (name.startsWith("assets/")) assets.add(name.substring(7));
            }
            if (!names.contains("film.dat")) throw new IOException("Project has no film.dat");
            if (names.contains("manifest.json"))
            {
                MapType manifest = DataParser.parse(Files.readString(stage.resolve("manifest.json"))).asMap();
                if (!manifest.getString("format").equals("bbs-film-project") || manifest.getInt("version") != 1)
                    throw new IOException("Unsupported project manifest");
                Set<String> declared = new HashSet<>();
                for (BaseType path : manifest.getList("assets")) declared.add(path.asString());
                if (!declared.equals(assets)) throw new IOException("Project manifest does not match its assets");
                /* The baked world is read by the importers that know it; installing it as a game asset would only clutter */
                BaseType world = manifest.get("world");
                if (world != null && world.isMap() && world.asMap().has("schematic", BaseType.TYPE_STRING)) assets.remove(world.asMap().getString("schematic"));
            }
            MapType film;
            try (InputStream input = new GZIPInputStream(Files.newInputStream(stage.resolve("film.dat")));
                ByteArrayOutputStream output = new ByteArrayOutputStream())
            {
                byte[] bytes = input.readNBytes(MAX_FILM + 1);
                if (bytes.length > MAX_FILM) throw new IOException("Film document is too large");
                film = DataStorage.readFromStream(new ByteArrayInputStream(bytes)).asMap();
            }
            ProjectImport result = new ProjectImport(stage, film, assets);
            success = true;
            return result;
        }
        finally
        {
            if (!success) deleteStage(stage);
        }
    }

    static void deleteStage(Path stage) throws IOException
    {
        try (Stream<Path> paths = Files.walk(stage))
        {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
        }
    }
}
