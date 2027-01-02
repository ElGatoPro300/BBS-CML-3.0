package mchorse.bbs_mod.ui.framework;

import mchorse.bbs_mod.importers.IImportPathProvider;
import mchorse.bbs_mod.importers.ImporterContext;
import mchorse.bbs_mod.importers.Importers;
import mchorse.bbs_mod.importers.types.IImporter;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.FFMpegUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Files dropped on a window of BBS, the one of the game or a detached one.
 */
public final class FileDropImporter
{
    private FileDropImporter()
    {}

    /** Imports the files that were dropped on the window of the menu, wherever what is open in it keeps them. */
    public static void accept(UIBaseMenu menu, String[] paths)
    {
        IImportPathProvider activeProvider = null;
        File directory = null;
        boolean open = true;

        for (IImportPathProvider provider : menu.getRoot().getChildren(IImportPathProvider.class))
        {
            directory = provider.getImporterPath();

            if (directory != null)
            {
                activeProvider = provider;
                open = false;

                break;
            }
        }

        List<File> files = new ArrayList<>();

        for (String path : paths)
        {
            File file = new File(path);

            if (file.exists())
            {
                files.add(file);
            }
        }

        if (files.isEmpty())
        {
            return;
        }

        ImporterContext context = new ImporterContext(files, directory);

        if (tryImportBatch(menu, context, activeProvider, open))
        {
            return;
        }

        /* Mixed-format drop: fall back to importing each file individually. */
        if (files.size() > 1)
        {
            IImporter lastMatched = null;
            boolean anyImported = false;

            for (File file : files)
            {
                ImporterContext single = new ImporterContext(List.of(file), directory);

                for (IImporter importer : Importers.getImporters())
                {
                    if (importer.canImport(single))
                    {
                        if (importer.requiresFFmpeg() && !FFMpegUtils.checkFFMPEG())
                        {
                            menu.context.notifyError(UIKeys.IMPORTER_FFMPEG_NOTIFICATION);

                            continue;
                        }

                        importer.importFiles(single);
                        lastMatched = importer;
                        anyImported = true;

                        break;
                    }
                }
            }

            if (anyImported)
            {
                if (activeProvider != null)
                {
                    activeProvider.onFilesImported();
                }

                if (lastMatched != null && !lastMatched.reportsCompletion())
                {
                    if (open)
                    {
                        UIUtils.openFolder(context.getDestination(lastMatched));
                    }

                    menu.context.notifySuccess(UIKeys.IMPORTER_SUCCESS_NOTIFICATION.format(lastMatched.getName()));
                }
            }
        }
    }

    private static boolean tryImportBatch(UIBaseMenu menu, ImporterContext context, IImportPathProvider activeProvider, boolean open)
    {
        for (IImporter importer : Importers.getImporters())
        {
            if (importer.canImport(context))
            {
                if (importer.requiresFFmpeg() && !FFMpegUtils.checkFFMPEG())
                {
                    menu.context.notifyError(UIKeys.IMPORTER_FFMPEG_NOTIFICATION);

                    return true;
                }

                importer.importFiles(context);

                if (activeProvider != null)
                {
                    activeProvider.onFilesImported();
                }

                if (importer.reportsCompletion())
                {
                    return true;
                }

                if (open)
                {
                    UIUtils.openFolder(context.getDestination(importer));
                }

                menu.context.notifySuccess(UIKeys.IMPORTER_SUCCESS_NOTIFICATION.format(importer.getName()));

                return true;
            }
        }

        return false;
    }
}
