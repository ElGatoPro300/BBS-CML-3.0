package mchorse.bbs_mod.ui.film.project;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorFeature;
import mchorse.bbs_mod.film.converter.io.mineimator.MineimatorReport;
import mchorse.bbs_mod.film.project.MineimatorProjectFile;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.NativeFolderPicker;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.BlockPos;

import org.joml.Vector3d;

import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Opens the projects of Mine-imator as new films. */
public final class MineimatorProjectActions
{
    /** How many names of each kind the message shows; all of them go to the log. */
    private static final int NAMED = 6;

    private static final String FEATURE = "bbs.ui.film.mineimator.feature.";

    private MineimatorProjectActions()
    {}

    public static void chooseImport(UIFilmPanel panel)
    {
        NativeFolderPicker.selectFile(UIKeys.FILM_MINEIMATOR_IMPORT, BBSMod.getAssetsFolder().getParentFile(), (file) ->
        {
            if (file != null)
            {
                importProject(panel, file);
            }
        });
    }

    public static void importProject(UIFilmPanel panel, File file)
    {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        BlockPos block = player == null ? BlockPos.ORIGIN : player.getBlockPos();
        /* A project has no place in the world: its center goes where the player is */
        Vector3d origin = new Vector3d(block.getX(), block.getY(), block.getZ());
        MineimatorReport report = new MineimatorReport();

        FilmProjectActions.importProject(panel, file, (path) -> MineimatorProjectFile.read(path, origin, report), false, () -> show(panel, file, report));
    }

    private static void show(UIFilmPanel panel, File file, MineimatorReport report)
    {
        if (report.isEmpty())
        {
            panel.getContext().notifySuccess(UIKeys.GENERAL_SUCCESS);

            return;
        }

        List<IKey> lines = new ArrayList<>();

        lines.add(UIKeys.FILM_MINEIMATOR_REPORT);

        for (MineimatorReport.Reason reason : MineimatorReport.Reason.values())
        {
            List<String> names = report.get(reason);

            if (names.isEmpty())
            {
                continue;
            }

            String shown = String.join(", ", names.subList(0, Math.min(NAMED, names.size())));

            LoggerFactory.getLogger(MineimatorProjectActions.class).warn("Mine-imator project {} imported with {}: {}", file.getName(), reason, names);
            lines.add(IKey.constant("\n\n"));
            lines.add(getMessage(reason).format(names.size(), names.size() > NAMED ? shown + "…" : shown));
        }

        for (MineimatorFeature.Group group : MineimatorFeature.Group.values())
        {
            Map<MineimatorFeature, List<String>> features = report.getFeatures(group);

            if (features.isEmpty())
            {
                continue;
            }

            List<IKey> names = new ArrayList<>();

            for (MineimatorFeature feature : features.keySet())
            {
                if (!names.isEmpty())
                {
                    names.add(IKey.constant(", "));
                }

                names.add(L10n.lang(FEATURE + feature.getId()));
            }

            LoggerFactory.getLogger(MineimatorProjectActions.class).warn("Mine-imator project {} imported without {}: {}", file.getName(), group, features);
            lines.add(IKey.constant("\n\n"));
            lines.add(getMessage(group).format(features.size(), IKey.comp(names).get()));
        }

        UIOverlay.addOverlay(panel.getContext(), new UIMessageOverlayPanel(UIKeys.FILM_MINEIMATOR_IMPORT, IKey.comp(lines)));
    }

    private static IKey getMessage(MineimatorReport.Reason reason)
    {
        return switch (reason)
        {
            case MISSING_FILE -> UIKeys.FILM_MINEIMATOR_REPORT_FILES;
            case MODEL -> UIKeys.FILM_MINEIMATOR_REPORT_MODELS;
            case OBJECT -> UIKeys.FILM_MINEIMATOR_REPORT_OBJECTS;
            case SKEWED -> UIKeys.FILM_MINEIMATOR_REPORT_SKEWED;
            case SOUND -> UIKeys.FILM_MINEIMATOR_REPORT_SOUNDS;
            case UNKNOWN -> UIKeys.FILM_MINEIMATOR_REPORT_UNKNOWN;
        };
    }

    private static IKey getMessage(MineimatorFeature.Group group)
    {
        return switch (group)
        {
            case EFFECT -> UIKeys.FILM_MINEIMATOR_REPORT_EFFECTS;
            case LOOK -> UIKeys.FILM_MINEIMATOR_REPORT_LOOKS;
            case MOTION -> UIKeys.FILM_MINEIMATOR_REPORT_MOTIONS;
            case BACKGROUND -> UIKeys.FILM_MINEIMATOR_REPORT_BACKGROUND;
        };
    }
}
