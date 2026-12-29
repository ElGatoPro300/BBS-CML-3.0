package mchorse.bbs_mod.importers.types;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.project.MineimatorParticleFile;
import mchorse.bbs_mod.importers.ImporterContext;
import mchorse.bbs_mod.importers.ImporterUtils;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.particles.MineimatorParticleActions;
import mchorse.bbs_mod.ui.particles.UIParticleSchemePanel;

import java.io.File;
import java.util.Locale;

/** Takes the spawners of Mine-imator that were saved by themselves, as particle effects. */
public final class MineimatorParticleImporter implements IImporter
{
    @Override
    public IKey getName()
    {
        return UIKeys.SNOWSTORM_IMPORT_MINEIMATOR;
    }

    @Override
    public File getDefaultFolder()
    {
        return BBSMod.getAssetsPath("particles");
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
        return BBSModClient.getDashboardIfCreated() != null && ImporterUtils.checkFileExtension(context.files, MineimatorParticleFile.EXTENSION);
    }

    @Override
    public void importFiles(ImporterContext context)
    {
        UIParticleSchemePanel panel = BBSModClient.getDashboard().getPanel(UIParticleSchemePanel.class);

        for (File file : context.files)
        {
            if (file.getName().toLowerCase(Locale.ROOT).endsWith(MineimatorParticleFile.EXTENSION))
            {
                MineimatorParticleActions.importFile(panel, file);
            }
        }
    }
}
