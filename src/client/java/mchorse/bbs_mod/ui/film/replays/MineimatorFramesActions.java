package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorHumans;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;
import mchorse.bbs_mod.film.converter.io.mineimator.MineimatorCycles;
import mchorse.bbs_mod.film.project.MineimatorFramesExport;
import mchorse.bbs_mod.film.project.MineimatorFramesFile;
import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.NativeFolderPicker;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Pose;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Util;

import org.slf4j.LoggerFactory;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/** Keyframes of a model of a replay from and to the files of Mine-imator: pasted, repeated between two keyframes or saved. */
final class MineimatorFramesActions
{
    private static final String MODEL = ".mimodel";

    /** Two moments of a replay, in ticks. */
    record Range(float start, float end)
    {}

    private MineimatorFramesActions()
    {}

    /** A model that can take keyframes of Mine-imator. */
    private record Target(Path model, boolean slim, List<String> names)
    {}

    /** @param sheet the track whose bone takes the keyframes of a file that is of only one object */
    static void chooseImport(UIReplaysEditor editor, Replay replay, ModelForm form, UIKeyframeSheet sheet, int cursor)
    {
        Target model = findTarget(editor, form);
        PerLimbService.PoseBonePath path = PerLimbService.parsePoseBonePath(sheet.id);
        String bone = path == null ? "" : path.bone();

        if (model == null)
        {
            return;
        }

        NativeFolderPicker.selectFile(UIKeys.FILM_MINEIMATOR_FRAMES, BBSMod.getAssetsFolder().getParentFile(), (file) ->
        {
            if (file != null)
            {
                load(editor, file.getName(), () -> MineimatorFramesFile.read(file.toPath(), model.model, model.slim, bone), (frames) ->
                    BaseValue.edit(replay, (target) -> frames.paste(target, form, target.getTick(cursor))));
            }
        });
    }

    /** Whether there are picked keyframes of the pose of a model. */
    static boolean canSave(UIKeyframes view, ModelForm form)
    {
        for (UIKeyframeSheet sheet : view.getGraph().getSheets())
        {
            if (isPose(sheet, form) && !sheet.selection.getSelected().isEmpty())
            {
                return true;
            }
        }

        return false;
    }

    /** Whether a track is the pose of a model, or a bone of it. */
    private static boolean isPose(UIKeyframeSheet sheet, ModelForm form)
    {
        String path = FormUtils.getPath(form);
        PerLimbService.PoseBonePath bone = PerLimbService.parsePoseBonePath(sheet.id);

        if (bone != null)
        {
            return bone.formPath().equals(path);
        }

        return sheet.channel.getFactory() == KeyframeFactories.POSE && sheet.id.equals(path.isEmpty() ? StringUtils.fileName(sheet.id) : path + FormUtils.PATH_SEPARATOR + StringUtils.fileName(sheet.id));
    }

    /** Saves the picked keyframes of the pose of a model. */
    static void chooseExport(UIReplaysEditor editor, Replay replay, ModelForm form, UIKeyframes view)
    {
        Target model = findTarget(editor, form);

        if (model == null)
        {
            return;
        }

        File name = new File(BBSMod.getAssetsFolder().getParentFile(), model.names.get(0) + MineimatorFramesFile.EXTENSION);

        NativeFolderPicker.saveFile(UIKeys.FILM_MINEIMATOR_FRAMES_EXPORT, name, (file) ->
        {
            if (file != null)
            {
                export(editor.getContext(), replay, form, view, model, file);
            }
        });
    }

    private static void export(UIContext context, Replay replay, ModelForm form, UIKeyframes view, Target model, File file)
    {
        try
        {
            MineimatorFramesExport export = new MineimatorFramesExport(replay, form, model.model, model.slim);

            for (UIKeyframeSheet sheet : view.getGraph().getSheets())
            {
                if (!isPose(sheet, form))
                {
                    continue;
                }

                PerLimbService.PoseBonePath bone = PerLimbService.parsePoseBonePath(sheet.id);

                for (Keyframe<?> keyframe : (List<Keyframe>) sheet.selection.getSelected())
                {
                    if (bone != null)
                    {
                        export.add(bone.bone(), keyframe);
                    }
                    else if (keyframe.getValue() instanceof Pose pose)
                    {
                        export.add(pose, keyframe);
                    }
                }
            }

            if (export.isEmpty())
            {
                context.notifyError(UIKeys.FILM_MINEIMATOR_FRAMES_LOST_BONES);

                return;
            }

            Set<MineimatorFramesExport.Loss> losses = export.write(file.toPath());

            context.notifySuccess(UIKeys.FILM_MINEIMATOR_FRAMES_SAVED);
            losses.forEach((loss) -> context.notifyInfo(getMessage(loss)));
        }
        catch (Exception exception)
        {
            LoggerFactory.getLogger(MineimatorFramesActions.class).error("The keyframes could not be saved to {}", file, exception);
            context.notifyError(UIKeys.GENERAL_ERROR);
        }
    }

    private static IKey getMessage(MineimatorFramesExport.Loss loss)
    {
        return switch (loss)
        {
            case BONES -> UIKeys.FILM_MINEIMATOR_FRAMES_LOST_BONES;
            case SKEWED -> UIKeys.FILM_MINEIMATOR_FRAMES_LOST_SKEWED;
            case LOOKS -> UIKeys.FILM_MINEIMATOR_FRAMES_LOST_LOOKS;
            case TEXTURES -> UIKeys.FILM_MINEIMATOR_FRAMES_LOST_TEXTURES;
            case SOLVED -> UIKeys.FILM_MINEIMATOR_FRAMES_LOST_SOLVED;
        };
    }

    /**
     * What the picked keyframes are the beginning and the end of: with only one, it ends at the next one of its track.
     *
     * @return the two moments, or {@code null}
     */
    static Range findRange(UIKeyframes view)
    {
        float start = Float.MAX_VALUE;
        float end = -Float.MAX_VALUE;
        float next = Float.MAX_VALUE;

        for (UIKeyframeSheet sheet : view.getGraph().getSheets())
        {
            for (Keyframe keyframe : sheet.selection.getSelected())
            {
                start = Math.min(start, keyframe.getTick());
                end = Math.max(end, keyframe.getTick());

                for (Object other : sheet.channel.getKeyframes())
                {
                    float tick = ((Keyframe) other).getTick();

                    if (tick > keyframe.getTick())
                    {
                        next = Math.min(next, tick);
                    }
                }
            }
        }

        end = end > start ? end : next;

        return start == Float.MAX_VALUE || end == Float.MAX_VALUE ? null : new Range(start, end);
    }

    /** Lets the person choose what is repeated between two keyframes. */
    static void chooseCycle(UIReplaysEditor editor, Replay replay, ModelForm form, Range range)
    {
        Target model = findTarget(editor, form);

        if (model == null)
        {
            return;
        }

        editor.getContext().replaceContextMenu((menu) ->
        {
            menu.action(Icons.PLAY, UIKeys.FILM_MINEIMATOR_CYCLE_WALK, () -> findCycle(editor, replay, form, range, model, MineimatorCycles.Kind.WALK));
            menu.action(Icons.FORWARD, UIKeys.FILM_MINEIMATOR_CYCLE_RUN, () -> findCycle(editor, replay, form, range, model, MineimatorCycles.Kind.RUN));
            menu.action(Icons.FOLDER, UIKeys.FILM_MINEIMATOR_CYCLE_FILE, () -> NativeFolderPicker.selectFile(UIKeys.FILM_MINEIMATOR_CYCLE_FILE, BBSMod.getAssetsFolder().getParentFile(), (file) ->
            {
                if (file != null)
                {
                    repeat(editor, replay, form, range, file.getName(), () -> MineimatorFramesFile.read(file.toPath(), model.model, model.slim, ""));
                }
            }));
        });
    }

    /** Takes a cycle of the Mine-imator of the person, who is asked where it is the first time. */
    private static void findCycle(UIReplaysEditor editor, Replay replay, ModelForm form, Range range, Target model, MineimatorCycles.Kind kind)
    {
        String known = BBSSettings.mineimatorFolder.get();

        if (!known.isEmpty() && MineimatorCycles.isInstallation(Path.of(known)))
        {
            repeatCycle(editor, replay, form, range, model, kind, Path.of(known));

            return;
        }

        NativeFolderPicker.select(UIKeys.FILM_MINEIMATOR_CYCLE_FOLDER, BBSMod.getAssetsFolder().getParentFile(), (folder) ->
        {
            if (folder == null)
            {
                return;
            }

            if (!MineimatorCycles.isInstallation(folder.toPath()))
            {
                editor.getContext().notifyError(UIKeys.FILM_MINEIMATOR_CYCLE_NO_FOLDER);

                return;
            }

            BBSSettings.mineimatorFolder.set(folder.getAbsolutePath());
            repeatCycle(editor, replay, form, range, model, kind, folder.toPath());
        });
    }

    private static void repeatCycle(UIReplaysEditor editor, Replay replay, ModelForm form, Range range, Target model, MineimatorCycles.Kind kind, Path folder)
    {
        repeat(editor, replay, form, range, kind.name(), () ->
        {
            String text = MineimatorCycles.read(folder, model.names, kind);

            return text == null ? null : MineimatorFramesFile.readCycle(text, model.model, model.slim);
        });
    }

    private static void repeat(UIReplaysEditor editor, Replay replay, ModelForm form, Range range, String name, Callable<MineimatorFramesFile> reader)
    {
        load(editor, name, reader, (frames) ->
        {
            if (frames == null)
            {
                editor.getContext().notifyError(UIKeys.FILM_MINEIMATOR_CYCLE_NONE);
            }
            else
            {
                BaseValue.edit(replay, (target) -> frames.repeat(target, form, range.start, range.end));
            }
        });
    }

    /** Reads keyframes without stopping the game. */
    private static void load(UIReplaysEditor editor, String name, Callable<MineimatorFramesFile> reader, Consumer<MineimatorFramesFile> callback)
    {
        CompletableFuture.supplyAsync(() ->
        {
            try
            {
                return reader.call();
            }
            catch (Exception exception)
            {
                throw new IllegalArgumentException(exception.getMessage(), exception);
            }
        }, Util.getIoWorkerExecutor()).whenComplete((frames, error) -> MinecraftClient.getInstance().execute(() ->
        {
            if (error == null)
            {
                callback.accept(frames);
                editor.updateChannelsList();
            }
            else
            {
                fail(editor.getContext(), name, error.getCause() == null ? error : error.getCause());
            }
        }));
    }

    /** What a model is for Mine-imator, or {@code null} (and the person is told) when it is nothing. */
    private static Target findTarget(UIReplaysEditor editor, ModelForm form)
    {
        ModelInstance instance = ModelFormRenderer.getModel(form);
        File model = findModel(form);

        if (model == null && (instance == null || !instance.getModel().getAllGroupKeys().containsAll(MineimatorHumans.createStand().names().values())))
        {
            editor.getContext().notifyError(UIKeys.FILM_MINEIMATOR_FRAMES_MODEL);

            return null;
        }

        String id = form.model.get().toLowerCase(Locale.ROOT);
        String name = StringUtils.fileName(id);
        /* A second character of the same kind has a number after its name */
        List<String> names = model == null ? List.of(MineimatorHumans.NAME) : List.of(name, name.replaceFirst("_\\d+$", ""));

        return new Target(model == null ? null : model.toPath(), id.contains("alex") || id.contains("slim"), names);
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

    private static void fail(UIContext context, String name, Throwable error)
    {
        LoggerFactory.getLogger(MineimatorFramesActions.class).error("The keyframes of {} could not be imported", name, error);

        if (context != null)
        {
            context.notifyError(MineimatorProjectReader.UNSUPPORTED.equals(error.getMessage()) ? UIKeys.FILM_MINEIMATOR_FRAMES_UNSUPPORTED : UIKeys.GENERAL_ERROR);
        }
    }
}
