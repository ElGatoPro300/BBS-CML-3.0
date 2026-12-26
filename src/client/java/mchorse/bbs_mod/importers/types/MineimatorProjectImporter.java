package mchorse.bbs_mod.importers.types;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.project.MineimatorProjectFile;
import mchorse.bbs_mod.importers.ImporterContext;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.project.MineimatorProjectActions;

import java.io.File;
import java.util.Locale;

public final class MineimatorProjectImporter implements IImporter
{
    private static boolean isProject(File file)
    {
        return file.getName().toLowerCase(Locale.ROOT).endsWith(MineimatorProjectFile.EXTENSION);
    }

    @Override
    public IKey getName()
    {
        return UIKeys.FILM_MINEIMATOR_IMPORT;
    }

    @Override
    public File getDefaultFolder()
    {
        return BBSMod.getAssetsFolder().getParentFile();
    }

    @Override
    public boolean reportsCompletion()
    {
        return true;
    }

    @Override
    public boolean requiresFFmpeg()
    {
        return false;
    }

    @Override
    public boolean canImport(ImporterContext context)
    {
        return BBSModClient.getDashboardIfCreated() != null && context.files.stream().anyMatch(MineimatorProjectImporter::isProject);
    }

    @Override
    public void importFiles(ImporterContext context)
    {
        UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);

        for (File file : context.files)
        {
            if (isProject(file))
            {
                MineimatorProjectActions.importProject(panel, file);
            }
        }
    }
}
