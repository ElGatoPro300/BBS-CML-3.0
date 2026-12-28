package mchorse.bbs_mod.film.project;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;
import mchorse.bbs_mod.film.converter.io.mineimator.MineimatorAssets;
import mchorse.bbs_mod.film.converter.io.mineimator.MineimatorReport;
import mchorse.bbs_mod.film.converter.io.mineimator.MineimatorSpawners;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Takes a spawner of Mine-imator that was saved by itself, as particle effects of this mod. */
public final class MineimatorParticleFile
{
    public static final String EXTENSION = ".miparticles";

    private static final String EFFECTS = "particles/";
    private static final String JSON = ".json";

    private MineimatorParticleFile()
    {}

    /**
     * Writes its effects and their textures in the assets, without touching what is there.
     *
     * @param namespace a name that nothing in the assets has
     * @return the ids of the effects
     * @throws IllegalArgumentException with the reason when the file cannot be read
     */
    public static List<String> install(Path source, Path assets, String namespace) throws IOException
    {
        Path stage = Files.createTempDirectory("bbs-project-");
        MineimatorAssets files;
        List<String> effects;

        try
        {
            MineimatorProject project = MineimatorProjectReader.readParticles(Files.readString(source));

            files = new MineimatorAssets(project, source.toAbsolutePath().getParent(), Files.createDirectories(stage.resolve("assets")), new MineimatorReport());

            effects = MineimatorSpawners.createEffects(files, project.templates().get(MineimatorProjectReader.PARTICLES));

            if (effects.isEmpty())
            {
                throw new IllegalArgumentException("invalid_source");
            }

        }
        catch (IOException | RuntimeException exception)
        {
            FilmProjectArchive.deleteStage(stage);

            throw exception;
        }

        try (ProjectImport result = new ProjectImport(stage, new MapType(), files.getPaths()))
        {
            result.install(assets, namespace);
            result.commit();
        }

        List<String> ids = new ArrayList<>();

        for (String effect : effects)
        {
            String path = ProjectPaths.imported(EFFECTS + effect + JSON, namespace);

            ids.add(path.substring(EFFECTS.length(), path.length() - JSON.length()));
        }

        return ids;
    }
}
