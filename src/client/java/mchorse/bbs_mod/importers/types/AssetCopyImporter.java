package mchorse.bbs_mod.importers.types;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.importers.ImporterContext;
import mchorse.bbs_mod.importers.ImporterUtils;
import mchorse.bbs_mod.l10n.keys.IKey;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

/**
 * Direct file-copy importer into a dedicated {@code assets/<folder>} directory.
 * Does not require FFmpeg and generates unique filenames on collision.
 */
public class AssetCopyImporter implements IImporter
{
    private final IKey name;
    private final String folder;
    private final String[] extensions;

    public AssetCopyImporter(IKey name, String folder, String... extensions)
    {
        this.name = name;
        this.folder = folder;
        this.extensions = extensions;
    }

    @Override
    public IKey getName()
    {
        return this.name;
    }

    @Override
    public File getDefaultFolder()
    {
        return BBSMod.getAssetsPath(this.folder);
    }

    @Override
    public boolean requiresFFmpeg()
    {
        return false;
    }

    @Override
    public boolean canImport(ImporterContext context)
    {
        return ImporterUtils.checkFileExtension(context.files, this.extensions);
    }

    @Override
    public void importFiles(ImporterContext context)
    {
        File destination = context.getDestination(this);

        if (destination == null)
        {
            return;
        }

        destination.mkdirs();

        for (File file : context.files)
        {
            try
            {
                String targetName = ImporterUtils.getName(destination, file.getName());

                Files.copy(file.toPath(), new File(destination, targetName).toPath());
            }
            catch (IOException e)
            {
                e.printStackTrace();
            }
        }
    }
}
