package mchorse.bbs_mod.film.converter.io;

import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.model.MigrationIssue;
import mchorse.bbs_mod.storage.AtomicFiles;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Converts one preset in place, with its original and a report kept apart from the lists of presets. */
public final class PresetConversionIO
{
    private PresetConversionIO()
    {}

    public static FilmConversionIO.ConversionOutcome convertInPlace(PresetScanner.PresetEntry entry, boolean unifyRotations) throws IOException
    {
        Path source = entry.file();

        if (!Files.isRegularFile(source))
        {
            return new FilmConversionIO.ConversionOutcome(FilmConversionIO.Status.SKIPPED, 0);
        }

        MigrationContext context = new MigrationContext(unifyRotations);
        context.curves(CustomCurveFiles.load());
        MapType converted = entry.type().convert(FilmConversionIO.readFilm(source), context);
        Path backup = entry.backupRoot().resolve(entry.relativePath());

        Files.createDirectories(backup.getParent());

        /* The first original stays, should the conversion be run again */
        if (!Files.exists(backup))
        {
            Files.copy(source, backup);
        }

        Files.writeString(backup.resolveSibling(backup.getFileName() + ".report"), DataToString.toString(report(context), true), StandardCharsets.UTF_8);
        AtomicFiles.replace(source, DataToString.toString(converted, true).getBytes(StandardCharsets.UTF_8));

        return new FilmConversionIO.ConversionOutcome(FilmConversionIO.Status.CONVERTED, context.getIssues().size());
    }

    private static MapType report(MigrationContext context)
    {
        MapType report = new MapType();
        ListType issues = new ListType();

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
