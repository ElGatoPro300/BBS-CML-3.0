package mchorse.bbs_mod.importers.types;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.importers.ImporterContext;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.models.scene.SceneImportPlan;
import mchorse.bbs_mod.ui.UIKeys;

import java.io.File;
import java.io.IOException;

/** Imports a complete scene package instead of losing its binary buffers and texture subfolders. */
public final class SceneImporter implements IImporter
{
    @Override
    public IKey getName()
    {
        return UIKeys.FORMS_CATEGORIES_MODELS;
    }

    @Override
    public File getDefaultFolder()
    {
        return BBSMod.getAssetsPath("models");
    }

    @Override
    public boolean canImport(ImporterContext context)
    {
        return context.files.stream().anyMatch(file -> file.isFile() && SceneImportPlan.supports(file.getName()));
    }

    @Override
    public void importFiles(ImporterContext context)
    {
        for (File file : context.files)
        {
            if (!file.isFile() || !SceneImportPlan.supports(file.getName())) continue;

            try
            {
                SceneImportPlan.collect(file.toPath()).copyTo(context.getDestination(this).toPath());
            }
            catch (IOException | RuntimeException exception)
            {
                System.err.println("Failed to import model " + file + ": " + exception.getMessage());
            }
        }
    }
}
