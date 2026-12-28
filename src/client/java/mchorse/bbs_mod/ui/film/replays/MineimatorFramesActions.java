package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorHumans;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;
import mchorse.bbs_mod.film.project.MineimatorFramesFile;
import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.NativeFolderPicker;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Util;

import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/** Puts keyframes that Mine-imator saves by themselves on a model of a replay, from the cursor on. */
final class MineimatorFramesActions
{
    private static final String MODEL = ".mimodel";

    private MineimatorFramesActions()
    {}

    /** @param sheet the track whose bone takes the keyframes of a file that is of only one object */
    static void chooseImport(UIReplaysEditor editor, Replay replay, ModelForm form, UIKeyframeSheet sheet, int cursor)
    {
        ModelInstance instance = ModelFormRenderer.getModel(form);
        File model = findModel(form);
        boolean person = model == null && instance != null && instance.getModel().getAllGroupKeys().containsAll(MineimatorHumans.createStand().names().values());

        if (model == null && !person)
        {
            editor.getContext().notifyError(UIKeys.FILM_MINEIMATOR_FRAMES_MODEL);

            return;
        }

        String id = form.model.get().toLowerCase(Locale.ROOT);
        boolean slim = id.contains("alex") || id.contains("slim");
        PerLimbService.PoseBonePath path = PerLimbService.parsePoseBonePath(sheet.id);
        String bone = path == null ? "" : path.bone();

        NativeFolderPicker.selectFile(UIKeys.FILM_MINEIMATOR_FRAMES, BBSMod.getAssetsFolder().getParentFile(), (file) ->
        {
            if (file == null)
            {
                return;
            }

            CompletableFuture.supplyAsync(() ->
            {
                try
                {
                    return MineimatorFramesFile.read(file.toPath(), model == null ? null : model.toPath(), slim, bone);
                }
                catch (Exception exception)
                {
                    throw new IllegalArgumentException(exception.getMessage(), exception);
                }
            }, Util.getIoWorkerExecutor()).whenComplete((frames, error) -> MinecraftClient.getInstance().execute(() ->
            {
                if (error == null)
                {
                    BaseValue.edit(replay, (target) -> frames.paste(target, form, target.getTick(cursor)));
                    editor.updateChannelsList();
                }
                else
                {
                    fail(editor.getContext(), file, error.getCause() == null ? error : error.getCause());
                }
            }));
        });
    }

    /** The file of a model of Mine-imator, or {@code null} for a model of another kind. */
    private static File findModel(ModelForm form)
    {
        String id = form.model.get();
        Link folder = Link.assets("models/" + id + "/");

        if (id.isEmpty())
        {
            return null;
        }

        for (Link link : BBSMod.getProvider().getLinksFromPath(folder, false))
        {
            if (link.path.toLowerCase(Locale.ROOT).endsWith(MODEL))
            {
                return BBSMod.getProvider().getFile(link);
            }
        }

        return null;
    }

    private static void fail(UIContext context, File file, Throwable error)
    {
        LoggerFactory.getLogger(MineimatorFramesActions.class).error("The keyframes of {} could not be imported", file.getName(), error);

        if (context != null)
        {
            context.notifyError(MineimatorProjectReader.UNSUPPORTED.equals(error.getMessage()) ? UIKeys.FILM_MINEIMATOR_FRAMES_UNSUPPORTED : UIKeys.GENERAL_ERROR);
        }
    }
}
