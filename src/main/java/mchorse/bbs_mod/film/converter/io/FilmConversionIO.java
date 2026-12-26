package mchorse.bbs_mod.film.converter.io;

import mchorse.bbs_mod.data.DataParser;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.Film2To3Converter;
import mchorse.bbs_mod.film.converter.domain.FilmDetector;
import mchorse.bbs_mod.film.converter.domain.bbs2.Bbs2FilmConverter;
import mchorse.bbs_mod.film.converter.domain.fs.FsFilmConverter;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.model.MigrationIssue;
import mchorse.bbs_mod.utils.manager.DeferredWriter;
import mchorse.bbs_mod.utils.manager.storage.CompressedDataStorage;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

/**
 * In-place conversion of the films of CML 2.0 and BBS FS to CML 3.0, with hidden dedicated backups.
 *
 * <p>Backups are written to a sibling {@code _cml2_backups} or {@code _fs_backups} folder (invisible to
 * {@link mchorse.bbs_mod.utils.manager.FolderManager}) before atomically replacing
 * the original film so no duplicate films appear in the editor.</p>
 */
public final class FilmConversionIO
{
    public static final String BACKUP_FOLDER_NAME = "_cml2_backups";
    public static final String FS_BACKUP_FOLDER_NAME = "_fs_backups";
    public static final String BBS2_BACKUP_FOLDER_NAME = "_bbs2_backups";
    public static final int REVISION = 8;
    public static final long MAX_FILE_BYTES = 67108864L;

    public enum Status
    {
        CONVERTED,
        SKIPPED
    }

    public record ConversionOutcome(Status status, int warnings)
    {}

    private FilmConversionIO()
    {}

    /** Each source keeps its originals apart, so a film of one never takes the place of the backup of the other. */
    public static String backupFolder(FilmDetector.Kind kind)
    {
        if (kind == FilmDetector.Kind.FS)
        {
            return FS_BACKUP_FOLDER_NAME;
        }

        if (kind == FilmDetector.Kind.BBS2)
        {
            return BBS2_BACKUP_FOLDER_NAME;
        }

        return BACKUP_FOLDER_NAME;
    }

    public static MapType readFilm(Path source) throws IOException
    {
        if (!Files.isRegularFile(source) || Files.size(source) > MAX_FILE_BYTES)
        {
            throw new IOException("invalid_source");
        }

        try
        {
            String name = source.getFileName().toString().toLowerCase(Locale.ROOT);

            if (name.endsWith(".dat"))
            {
                return new CompressedDataStorage().load(source.toFile());
            }

            BaseType data = DataParser.parse(Files.readString(source, StandardCharsets.UTF_8));

            if (data instanceof MapType map)
            {
                return map;
            }
        }
        catch (RuntimeException exception)
        {
            throw new IOException("invalid_source", exception);
        }

        throw new IOException("invalid_source");
    }

    public static ConversionOutcome convertInPlace(WorldFilmScanner.FilmEntry entry, boolean includeAmbiguous, boolean unifyRotations) throws IOException
    {
        Path source = entry.file().toAbsolutePath().normalize();

        DeferredWriter.get().await(source.toFile());

        if (!Files.isRegularFile(source))
        {
            return new ConversionOutcome(Status.SKIPPED, 0);
        }

        MapType legacy = readFilm(source);
        FilmDetector.Kind kind = FilmDetector.detect(legacy);

        if (kind == FilmDetector.Kind.MODERN || kind == FilmDetector.Kind.INVALID)
        {
            return new ConversionOutcome(Status.SKIPPED, 0);
        }

        if (kind == FilmDetector.Kind.AMBIGUOUS && !includeAmbiguous)
        {
            return new ConversionOutcome(Status.SKIPPED, 0);
        }

        MigrationContext context = new MigrationContext(unifyRotations);
        context.curves(CustomCurveFiles.load());
        MapType converted;

        if (kind == FilmDetector.Kind.FS)
        {
            converted = new FsFilmConverter(new AssetImageSizes()).convert(legacy, context);
        }
        else if (kind == FilmDetector.Kind.BBS2)
        {
            converted = new Bbs2FilmConverter(new AssetImageSizes()).convert(legacy, context);
        }
        else
        {
            converted = new Film2To3Converter().convert(legacy, context);
        }

        byte[] originalBytes = Files.readAllBytes(source);
        Path backupRoot = entry.backupRoot().toAbsolutePath().normalize();
        Path backupFile = backupRoot.resolve(entry.relativePath()).normalize();

        if (!backupFile.startsWith(backupRoot))
        {
            throw new IOException("unsafe_backup_path");
        }

        Files.createDirectories(backupFile.getParent());

        /* Preserve the first original backup untouched if conversion is ever re-run. */
        if (!Files.exists(backupFile))
        {
            Files.write(backupFile, originalBytes);
        }

        Path reportFile = backupRoot.resolve(entry.relativePath() + ".report.json").normalize();

        if (reportFile.startsWith(backupRoot))
        {
            Files.writeString(reportFile, DataToString.toString(buildReport(entry, kind, context), true), StandardCharsets.UTF_8);
        }

        boolean isJson = source.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json");
        Path target = isJson
            ? source.resolveSibling(source.getFileName().toString().replaceFirst("(?i)\\.json$", ".dat"))
            : source;

        DeferredWriter.get().await(target.toFile());

        Path temp = Files.createTempFile(target.getParent(), "_cml3_converting_", ".tmp");

        try
        {
            new CompressedDataStorage().save(temp.toFile(), converted);
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);

            /* Remove legacy .json only after backup and native .dat are safely persisted. */
            if (isJson && !target.equals(source))
            {
                Files.deleteIfExists(source);
            }
        }
        finally
        {
            Files.deleteIfExists(temp);
        }

        return new ConversionOutcome(Status.CONVERTED, context.getIssues().size());
    }

    private static MapType buildReport(WorldFilmScanner.FilmEntry entry, FilmDetector.Kind kind, MigrationContext context)
    {
        MapType report = new MapType();
        ListType issues = new ListType();

        report.putInt("converter_revision", REVISION);
        report.putString("scope", entry.scopeName());
        report.putString("film", entry.filmId());
        report.putString("detected_kind", kind.name());
        report.putString("source_format", context.sourceFormat());
        report.putString("rotation2_policy", context.unifiesRotations() ? "unified" : "preserved");

        for (MigrationIssue issue : context.getIssues())
        {
            MapType item = new MapType();

            item.putString("code", issue.code());
            item.putString("path", issue.path());
            item.putString("detail", issue.detail());
            issues.add(item);
        }

        report.put("issues", issues);

        return report;
    }
}
