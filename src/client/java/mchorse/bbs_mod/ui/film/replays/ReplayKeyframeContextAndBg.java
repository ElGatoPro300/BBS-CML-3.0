package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.audio.SoundBuffer;
import mchorse.bbs_mod.audio.Waveform;
import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.camera.clips.misc.AudioClip;
import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.film.capture.nbt.NbtTrackId;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIClipsPanel;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.pov.PovOverlayMenus;
import mchorse.bbs_mod.ui.film.replays.capture.UIExcludedKeysOverlayPanel;
import mchorse.bbs_mod.ui.film.replays.overlays.UIAnimationToPoseOverlayPanel;
import mchorse.bbs_mod.ui.film.replays.overlays.UIKeyframeSheetFilterOverlayPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeTrackLayout;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UIKeyframeDopeSheet;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.Scale;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Package-private waveform/clip-preview background rendering and keyframe
 * context-menu collaborator for {@link UIReplaysEditor}.
 */
final class ReplayKeyframeContextAndBg
{
    private ReplayKeyframeContextAndBg()
    {}

    static boolean renderBackground(UIContext context, UIKeyframes keyframes, Clips camera, int clipOffset)
    {
        if (!BBSSettings.audioWaveformVisibleInKeyframes.get())
        {
            return false;
        }

        Scale scale = keyframes.getXAxis();
        boolean renderedOnce = false;

        for (Clip clip : camera.get())
        {
            if (clip instanceof AudioClip audioClip)
            {
                Link link = audioClip.audio.get();

                if (link == null)
                {
                    continue;
                }

                SoundBuffer buffer = BBSModClient.getSounds().get(link, true);

                if (buffer == null || buffer.getWaveform() == null)
                {
                    continue;
                }

                Waveform wave = buffer.getWaveform();

                if (wave != null)
                {
                    int audioOffset = audioClip.offset.get();
                    float offset = audioClip.tick.get() - clipOffset;
                    int duration = Math.min((int) (wave.getDuration() * 20), clip.duration.get());

                    int x1 = (int) scale.to(offset);
                    int x2 = (int) scale.to(offset + duration);

                    wave.render(
                        context.batcher,
                        Colors.WHITE,
                        x1,
                        keyframes.area.y + 15,
                        x2 - x1,
                        20,
                        TimeUtils.toSeconds(audioOffset),
                        TimeUtils.toSeconds(audioOffset + duration)
                    );

                    renderedOnce = true;
                }
            }
        }

        return renderedOnce;
    }

    static void renderClipPreviewOverlay(UIContext context, UIKeyframes view, UIClipsPanel cameraEditor)
    {
        Clip clip = cameraEditor.getClip();

        if (clip != null && BBSSettings.editorClipPreview.get())
        {
            Scale scale = view.getXAxis();
            float offset = clip.tick.get();
            int duration = clip.duration.get();
            int x1 = (int) scale.to(offset);
            int x2 = (int) scale.to(offset + duration);

            ClipFactoryData data = cameraEditor.clips.getFactory().getData(clip);
            int color = data == null ? BBSSettings.primaryColor.get() : (Colors.A100 | data.color);
            int topColor = Colors.setA(color, 0.25F);
            int bottomColor = Colors.setA(color, 0.03F);
            int lineColor = Colors.setA(color, 0.40F);

            int y = view.area.y;
            int ey = view.area.ey();

            context.batcher.gradientVBox(x1, y, x2, ey, topColor, bottomColor);
            context.batcher.box(x1, y, x1 + 1, ey, lineColor);
            context.batcher.box(x2 - 1, y, x2, ey, lineColor);
        }
    }

    static void populateContextMenu(
        UIReplaysEditor editor,
        UIFilmPanel filmPanel,
        ContextMenuManager menu,
        Set<String> keys,
        Map<String, IKey> filterLabels
    )
    {
        UIKeyframeSheet clicked = editor.keyframeEditor.view.getGraph().getSheet(editor.getContext().mouseY);
        Replay replay = editor.getReplay();
        UIReplaysEditor.ReplayCategory category = editor.getCategory();

        if (category == UIReplaysEditor.ReplayCategory.POV_ACTIONS
            || category == UIReplaysEditor.ReplayCategory.POV_HUD
            || category == UIReplaysEditor.ReplayCategory.POV)
        {
            PovOverlayMenus.add(
                menu,
                editor.getContext(),
                replay,
                replay == null ? 0 : replay.getTick(filmPanel.getCursor()),
                clicked,
                editor::updateChannelsList
            );
        }

        PoseTrackMenus.add(menu, editor.keyframeEditor.view.getDopeSheet(), clicked, editor::updateChannelsList);

        if (clicked != null)
        {
            menu.action(Icons.FONT, UIKeys.FILM_REPLAY_RENAME_SHEET, () -> ReplayTrackActions.rename(editor, clicked));
        }

        Form sheetForm = clicked != null && clicked.property != null ? FormUtils.getForm(clicked.property) : null;

        if (sheetForm instanceof ModelForm modelForm)
        {
            addModelFormActions(editor, filmPanel, menu, replay, category, clicked, sheetForm, modelForm);
        }

        if (replay != null && replay.form.get() instanceof MobForm && isOverNbtTracks(editor, clicked))
        {
            menu.action(Icons.FILTER, UIKeys.FILM_MOB_CAPTURE_EXCLUDED_KEYS, () -> openExcludedKeys(editor, replay));
        }

        if (editor.keyframeEditor.view.getGraph() instanceof UIKeyframeDopeSheet)
        {
            menu.action(Icons.FILTER, UIKeys.FILM_REPLAY_FILTER_SHEETS, () -> openTrackFilter(editor, keys, filterLabels));
        }
    }

    /** Whether the click is on the group of the NBT tracks, on its data group, or on one of the tracks. */
    private static boolean isOverNbtTracks(UIReplaysEditor editor, UIKeyframeSheet clicked)
    {
        if (clicked != null)
        {
            return NbtTrackId.isAnyTrack(clicked.id);
        }

        if (!(editor.keyframeEditor.view.getGraph() instanceof UIKeyframeDopeSheet dopeSheet))
        {
            return false;
        }

        UIKeyframeGroup group = dopeSheet.getGroup(editor.getContext().mouseY);

        return group instanceof UIKeyframeTrackLayout.TrackGroup track && (track.id.endsWith(":nbt") || track.id.endsWith(":nbt:data"));
    }

    private static void openExcludedKeys(UIReplaysEditor editor, Replay replay)
    {
        UIExcludedKeysOverlayPanel panel = new UIExcludedKeysOverlayPanel(replay.excludedNbtKeys.get(), replay.excludedNbtKeys::set);

        UIOverlay.addOverlay(editor.getContext(), panel, 260, 300);
    }

    static void openTrackFilter(UIReplaysEditor editor, Set<String> keys, Map<String, IKey> filterLabels)
    {
        if (editor.keyframeEditor == null)
        {
            return;
        }

        Set<String> disabledSet = ReplayChannelSheetBuilder.normalizeDisabledFilters(BBSSettings.disabledSheets.get());
        Map<String, Integer> keyToColor = new HashMap<>();

        for (UIKeyframeSheet sheet : editor.keyframeEditor.view.getGraph().getSheets())
        {
            keyToColor.put(ReplayChannelSheetBuilder.filterKey(sheet), sheet.color);
        }

        UIKeyframeSheetFilterOverlayPanel panel = new UIKeyframeSheetFilterOverlayPanel(disabledSet, keys, keyToColor, filterLabels);

        UIOverlay.addOverlay(editor.getContext(), panel, 240, 0.9F);

        panel.onClose((e) ->
        {
            BBSSettings.disabledSheets.set(disabledSet);
            editor.updateChannelsList();
        });
    }

    static void openAnimationToKeyframes(UIReplaysEditor editor, UIFilmPanel filmPanel, UIKeyframeSheet sheet, ModelForm modelForm)
    {
        ModelInstance model = ModelFormRenderer.getModel(modelForm);

        if (model == null)
        {
            return;
        }

        UIOverlay.addOverlay(editor.getContext(), new UIAnimationToPoseOverlayPanel((animationKey, onlyKeyframes, length, step) ->
        {
            int current = filmPanel.getCursor();
            IEntity entity = filmPanel.getController().getCurrentEntity();

            UIReplaysEditorUtils.animationToPoseKeyframes(editor.keyframeEditor, sheet, modelForm, entity, current, animationKey, onlyKeyframes, length, step);
        }, modelForm, sheet), 560, 340);
    }

    /** The model whose animations can be turned into keyframes of the track, or null. */
    static ModelForm getAnimatedForm(UIKeyframeSheet sheet)
    {
        if (sheet == null || sheet.property == null || sheet.channel.getFactory() != KeyframeFactories.POSE || !StringUtils.fileName(sheet.id).equals("pose"))
        {
            return null;
        }

        return FormUtils.getForm(sheet.property) instanceof ModelForm modelForm ? modelForm : null;
    }

    private static void addModelFormActions(
        UIReplaysEditor editor,
        UIFilmPanel filmPanel,
        ContextMenuManager menu,
        Replay replay,
        UIReplaysEditor.ReplayCategory category,
        UIKeyframeSheet sheet,
        Form sheetForm,
        ModelForm modelForm
    )
    {
        if (sheet != null
            && sheet.channel.getFactory() == KeyframeFactories.POSE
            && StringUtils.fileName(sheet.id).equals("pose"))
        {
            menu.action(Icons.POSE, UIKeys.FILM_REPLAY_CONTEXT_ANIMATION_TO_KEYFRAMES, () -> openAnimationToKeyframes(editor, filmPanel, sheet, modelForm));
        }

        if (ReplayTrackActions.getLimbForm(editor, sheet) != null)
        {
            menu.action(Icons.LIMB, UIKeys.FILM_REPLAY_CONTEXT_POSES_TO_LIMBS, () -> ReplayTrackActions.posesToLimbs(editor, sheet));
        }
    }
}
