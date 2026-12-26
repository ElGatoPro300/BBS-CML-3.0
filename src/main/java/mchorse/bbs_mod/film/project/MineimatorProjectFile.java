package mchorse.bbs_mod.film.project;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;
import mchorse.bbs_mod.film.converter.io.mineimator.MineimatorAssets;
import mchorse.bbs_mod.film.converter.io.mineimator.MineimatorFilmBuilder;
import mchorse.bbs_mod.film.converter.io.mineimator.MineimatorReport;

import org.joml.Vector3d;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Opens a project of Mine-imator as a staged import, with the same rules as a project of this mod. */
public final class MineimatorProjectFile
{
    public static final String EXTENSION = ".miproject";

    private MineimatorProjectFile()
    {}

    /**
     * @param origin where the center of the project goes in the world, in blocks
     * @param report takes what could not be converted
     * @throws IllegalArgumentException with the reason when the project cannot be read
     */
    public static ProjectImport read(Path source, Vector3d origin, MineimatorReport report) throws IOException
    {
        Path stage = Files.createTempDirectory("bbs-project-");
        boolean success = false;

        try
        {
            String name = source.getFileName().toString();
            MineimatorProject project = MineimatorProjectReader.read(Files.readString(source), name.substring(0, name.length() - EXTENSION.length()));
            Path files = Files.createDirectories(stage.resolve("assets"));
            MineimatorAssets assets = new MineimatorAssets(project, source.toAbsolutePath().getParent(), files, report);
            Film film = new MineimatorFilmBuilder(project, assets, report, origin).build();
            ProjectImport result = new ProjectImport(stage, (MapType) film.toData(), assets.getPaths());

            success = true;

            return result;
        }
        finally
        {
            if (!success)
            {
                FilmProjectArchive.deleteStage(stage);
            }
        }
    }
}
