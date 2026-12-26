package mchorse.bbs_mod.film.converter.io;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.FilmDetector;
import mchorse.bbs_mod.film.converter.domain.bbs2.Bbs2FilmConverter;
import mchorse.bbs_mod.film.converter.domain.fs.FsFilmConverter;
import mchorse.bbs_mod.film.converter.domain.math.SecondaryRotationMigration;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Scans all Minecraft worlds and the local BBS data folder for the films of CML 2.0 and BBS FS.
 *
 * <p>Skips hidden/internal directories starting with {@code _} (such as backups).</p>
 */
public final class WorldFilmScanner
{
    public record FilmEntry(
        String scopeName,
        Path filmsRoot,
        Path backupRoot,
        Path file,
        String relativePath,
        String filmId,
        FilmDetector.Kind kind,
        boolean hasSecondaryRotation,
        boolean newerVersion
    )
    {}

    public record ScanResult(
        List<FilmEntry> legacyFilms,
        List<FilmEntry> ambiguousFilms,
        List<FilmEntry> fsFilms,
        List<FilmEntry> bbs2Films,
        int modernCount,
        int invalidCount,
        int worldsScanned
    )
    {
        public int totalConvertible(boolean includeAmbiguous)
        {
            return this.legacyFilms.size() + this.fsFilms.size() + this.bbs2Films.size()
                + (includeAmbiguous ? this.ambiguousFilms.size() : 0);
        }

        public boolean hasSecondaryRotation(boolean includeAmbiguous)
        {
            for (FilmEntry entry : this.legacyFilms)
            {
                if (entry.hasSecondaryRotation())
                {
                    return true;
                }
            }

            if (includeAmbiguous)
            {
                for (FilmEntry entry : this.ambiguousFilms)
                {
                    if (entry.hasSecondaryRotation())
                    {
                        return true;
                    }
                }
            }

            return false;
        }
    }

    private WorldFilmScanner()
    {}

    public static ScanResult scanAll(Path gameFolder, Path assetsFolder)
    {
        List<FilmEntry> legacy = new ArrayList<>();
        List<FilmEntry> ambiguous = new ArrayList<>();
        List<FilmEntry> fs = new ArrayList<>();
        List<FilmEntry> bbs2 = new ArrayList<>();
        int[] counters = new int[3]; /* [0] modern, [1] invalid, [2] worldsScanned */

        if (gameFolder != null)
        {
            Path savesDir = gameFolder.resolve("saves");

            if (Files.isDirectory(savesDir))
            {
                try (Stream<Path> worlds = Files.list(savesDir))
                {
                    List<Path> sortedWorlds = worlds
                        .filter(Files::isDirectory)
                        .sorted(Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT)))
                        .toList();

                    for (Path worldDir : sortedWorlds)
                    {
                        Path filmsRoot = worldDir.resolve("bbs").resolve("films");

                        if (Files.isDirectory(filmsRoot))
                        {
                            counters[2]++;
                            String worldName = worldDir.getFileName().toString();

                            scanRoot(worldName, filmsRoot, legacy, ambiguous, fs, bbs2, counters);
                        }
                    }
                }
                catch (IOException ignored)
                {}
            }
        }

        if (assetsFolder != null && assetsFolder.getParent() != null)
        {
            Path dataDir = assetsFolder.getParent().resolve("data");
            Path localFilms = dataDir.resolve("films");

            if (Files.isDirectory(localFilms))
            {
                scanRoot("local", localFilms, legacy, ambiguous, fs, bbs2, counters);
            }
        }

        return new ScanResult(
            Collections.unmodifiableList(legacy),
            Collections.unmodifiableList(ambiguous),
            Collections.unmodifiableList(fs),
            Collections.unmodifiableList(bbs2),
            counters[0],
            counters[1],
            counters[2]
        );
    }

    private static void scanRoot(
        String scopeName,
        Path filmsRoot,
        List<FilmEntry> legacy,
        List<FilmEntry> ambiguous,
        List<FilmEntry> fs,
        List<FilmEntry> bbs2,
        int[] counters
    )
    {
        Path normalizedRoot = filmsRoot.toAbsolutePath().normalize();

        try
        {
            Files.walkFileTree(normalizedRoot, new SimpleFileVisitor<>()
            {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs)
                {
                    if (!dir.equals(normalizedRoot))
                    {
                        String dirName = dir.getFileName().toString();

                        if (dirName.startsWith("_") || dirName.startsWith("."))
                        {
                            return FileVisitResult.SKIP_SUBTREE;
                        }
                    }

                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs)
                {
                    String fileName = file.getFileName().toString().toLowerCase(Locale.ROOT);

                    if (!fileName.endsWith(".dat") && !fileName.endsWith(".json"))
                    {
                        return FileVisitResult.CONTINUE;
                    }

                    classifyFile(scopeName, normalizedRoot, file, legacy, ambiguous, fs, bbs2, counters);

                    return FileVisitResult.CONTINUE;
                }
            });
        }
        catch (IOException ignored)
        {}
    }

    private static void classifyFile(
        String scopeName,
        Path filmsRoot,
        Path file,
        List<FilmEntry> legacy,
        List<FilmEntry> ambiguous,
        List<FilmEntry> fs,
        List<FilmEntry> bbs2,
        int[] counters
    )
    {
        try
        {
            MapType data = FilmConversionIO.readFilm(file);
            FilmDetector.Kind kind = FilmDetector.detect(data);

            if (kind == FilmDetector.Kind.MODERN)
            {
                counters[0]++;

                return;
            }

            if (kind == FilmDetector.Kind.INVALID)
            {
                counters[1]++;

                return;
            }

            String rel = filmsRoot.relativize(file.toAbsolutePath().normalize()).toString().replace('\\', '/');
            String id = rel.replaceFirst("(?i)\\.(dat|json)$", "");
            boolean hasSecondary = SecondaryRotationMigration.hasSecondary(data);
            boolean newer = (kind == FilmDetector.Kind.FS && FsFilmConverter.version(data) > FsFilmConverter.KNOWN_VERSION)
                || (kind == FilmDetector.Kind.BBS2 && Bbs2FilmConverter.version(data) > Bbs2FilmConverter.KNOWN_VERSION);
            Path backupRoot = filmsRoot.resolveSibling(FilmConversionIO.backupFolder(kind));
            FilmEntry entry = new FilmEntry(scopeName, filmsRoot, backupRoot, file, rel, id, kind, hasSecondary, newer);

            if (kind == FilmDetector.Kind.LEGACY)
            {
                legacy.add(entry);
            }
            else if (kind == FilmDetector.Kind.AMBIGUOUS)
            {
                ambiguous.add(entry);
            }
            else if (kind == FilmDetector.Kind.FS)
            {
                fs.add(entry);
            }
            else if (kind == FilmDetector.Kind.BBS2)
            {
                bbs2.add(entry);
            }
        }
        catch (Exception ignored)
        {
            counters[1]++;
        }
    }
}
