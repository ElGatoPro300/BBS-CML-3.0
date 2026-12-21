package mchorse.bbs_mod.ui.film.project;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.project.FilmProjectArchive;
import mchorse.bbs_mod.film.project.ProjectImport;
import mchorse.bbs_mod.film.world.FilmWorldCapture;
import mchorse.bbs_mod.film.world.WorldBaker;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.NativeFolderPicker;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.repos.IRepository;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Util;

import org.slf4j.LoggerFactory;

import java.io.File;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Coordinates snapshots, background package IO and repository persistence. */
public final class FilmProjectActions
{
    /** The value of the import mode setting that keeps the paths of the project (0 is safe). */
    private static final int IMPORT_ORIGINAL = 1;

    private FilmProjectActions()
    {}

    public static void exportProject(UIFilmPanel panel)
    {
        if (panel.getData() == null) return;
        NativeFolderPicker.select(UIKeys.FILM_PROJECT_EXPORT, BBSMod.getAssetsFolder().getParentFile(), folder ->
        {
            if (folder == null || panel.getData() == null) return;
            panel.save();
            String name = panel.getData().getId();
            MapType snapshot = (MapType) panel.getData().toData().copy();
            /* The world is read here, on the game thread; the heavy part runs below with the file IO */
            FilmWorldCapture.Plan worldPlan = panel.getData().worldExport.enabled.get() ? FilmWorldCapture.capture(panel.getData()) : null;
            Path assets = BBSMod.getAssetsFolder().toPath();
            ProviderProjectAssets source = new ProviderProjectAssets(BBSMod.getProvider(), assets);
            UIContext context = panel.getContext();
            CompletableFuture.runAsync(() ->
            {
                try
                {
                    String base = name.replaceAll("[^a-zA-Z0-9_-]", "_");
                    Path destination = folder.toPath().resolve(base + "_" + UUID.randomUUID().toString().substring(0, 8) + ".bbsproject");
                    WorldBaker.Result world = worldPlan == null ? null : worldPlan.bake();
                    FilmProjectArchive.write(destination, snapshot, source, name, world == null ? null : world.bundle());
                    MinecraftClient.getInstance().execute(() ->
                    {
                        if (world != null && world.bundle() == null) context.notify(UIKeys.FILM_PROJECT_WORLD_EMPTY, Colors.ORANGE);
                        else if (world != null && !world.warnings().isEmpty()) context.notify(UIKeys.FILM_PROJECT_WORLD_WARNING, Colors.ORANGE);
                        else context.notifySuccess(UIKeys.GENERAL_SUCCESS);
                        UIUtils.openFolder(folder);
                    });
                }
                catch (Exception error)
                {
                    fail(context, error);
                }
            }, Util.getIoWorkerExecutor());
        });
    }

    public static void chooseImport(UIFilmPanel panel)
    {
        NativeFolderPicker.selectFile(UIKeys.FILM_PROJECT_IMPORT, BBSMod.getAssetsFolder().getParentFile(), file ->
        {
            if (file != null) importProject(panel, file);
        });
    }

    public static void importProject(UIFilmPanel panel, File file)
    {
        UIContext context = panel.getContext();
        IRepository<? extends ValueGroup> repository = ContentType.FILMS.getRepository();
        Path assets = BBSMod.getAssetsFolder().toPath();
        String base = file.getName().replaceFirst("(?i)\\.bbsproject$", "").replaceAll("[^a-zA-Z0-9_-]", "_");
        String id = base + "_" + UUID.randomUUID().toString().substring(0, 8);
        CompletableFuture.runAsync(() ->
        {
            ProjectImport staged = null;
            try
            {
                staged = FilmProjectArchive.read(file.toPath());
                MapType data = staged.install(assets, id, BBSSettings.editorImportMode.get() == IMPORT_ORIGINAL);
                ProjectImport installation = staged;
                MinecraftClient.getInstance().execute(() ->
                {
                    try
                    {
                        repository.save(id, data);
                        repository.load(id, document ->
                        {
                            if (document == null)
                            {
                                rollback(installation, context, new IllegalStateException("Imported film was not saved"));
                                return;
                            }
                            installation.commit();
                            close(installation);
                            panel.requestNames();
                            if (ContentType.FILMS.getRepository() == repository) panel.pickData(id);
                            context.notifySuccess(UIKeys.GENERAL_SUCCESS);
                        });
                    }
                    catch (Exception error)
                    {
                        rollback(installation, context, error);
                    }
                });
            }
            catch (Exception error)
            {
                if (staged != null) close(staged);
                fail(context, error);
            }
        }, Util.getIoWorkerExecutor());
    }

    private static void rollback(ProjectImport installation, UIContext context, Exception error)
    {
        close(installation);
        fail(context, error);
    }

    private static void close(ProjectImport installation)
    {
        CompletableFuture.runAsync(() ->
        {
            try
            {
                installation.close();
            }
            catch (Exception error)
            {
                LoggerFactory.getLogger(FilmProjectActions.class).warn("Project cleanup failed", error);
            }
        }, Util.getIoWorkerExecutor());
    }

    private static void fail(UIContext context, Exception error)
    {
        LoggerFactory.getLogger(FilmProjectActions.class).error("Film project operation failed", error);
        MinecraftClient.getInstance().execute(() -> context.notifyError(UIKeys.GENERAL_ERROR));
    }
}
