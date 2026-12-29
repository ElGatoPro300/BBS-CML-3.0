package mchorse.bbs_mod.ui.particles;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;
import mchorse.bbs_mod.film.project.MineimatorParticleFile;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.NativeFolderPicker;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Util;

import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Opens the spawners that Mine-imator saves by themselves as effects of the particle editor. */
public final class MineimatorParticleActions
{
    private MineimatorParticleActions()
    {}

    public static void chooseImport(UIParticleSchemePanel panel)
    {
        NativeFolderPicker.selectFile(UIKeys.SNOWSTORM_IMPORT_MINEIMATOR, BBSMod.getAssetsFolder().getParentFile(), (file) ->
        {
            if (file != null)
            {
                importFile(panel, file);
            }
        });
    }

    public static void importFile(UIParticleSchemePanel panel, File file)
    {
        String base = file.getName().replaceFirst("\\.[^.]*$", "").replaceAll("[^a-zA-Z0-9_-]", "_");
        String namespace = base + "_" + UUID.randomUUID().toString().substring(0, 8);

        CompletableFuture.supplyAsync(() ->
        {
            try
            {
                return MineimatorParticleFile.install(file.toPath(), BBSMod.getAssetsFolder().toPath(), namespace);
            }
            catch (Exception exception)
            {
                throw new IllegalArgumentException(exception.getMessage(), exception);
            }
        }, Util.getIoWorkerExecutor()).whenComplete((effects, error) -> MinecraftClient.getInstance().execute(() -> finish(panel, file, effects, error)));
    }

    private static void finish(UIParticleSchemePanel panel, File file, List<String> effects, Throwable error)
    {
        if (error == null)
        {
            panel.requestNames();
            panel.pickData(effects.get(0));

            return;
        }

        Throwable cause = error.getCause() == null ? error : error.getCause();
        boolean version = MineimatorProjectReader.UNSUPPORTED.equals(cause.getMessage());

        LoggerFactory.getLogger(MineimatorParticleActions.class).error("The particles of {} could not be imported", file.getName(), cause);

        if (panel.getContext() != null)
        {
            panel.getContext().notifyError(version ? UIKeys.FILM_MINEIMATOR_UNSUPPORTED : UIKeys.GENERAL_ERROR);
        }
    }
}
