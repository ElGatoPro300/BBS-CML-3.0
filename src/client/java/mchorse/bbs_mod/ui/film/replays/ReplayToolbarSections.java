package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.toolbar.ToolbarItem;
import mchorse.bbs_mod.ui.film.toolbar.ToolbarSection;
import mchorse.bbs_mod.ui.film.toolbar.modes.KeyframeModes;
import mchorse.bbs_mod.ui.film.toolbar.sections.HistorySection;
import mchorse.bbs_mod.ui.film.toolbar.sections.KeyframeSections;
import mchorse.bbs_mod.ui.film.toolbar.sections.ReplaySections;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** The toolbar of the replay timeline: the shared sections plus what only a replay can do. */
final class ReplayToolbarSections
{
    private final UIReplaysEditor editor;
    private final UIFilmPanel film;

    private ReplayToolbarSections(UIReplaysEditor editor, UIFilmPanel film)
    {
        this.editor = editor;
        this.film = film;
    }

    static List<ToolbarSection> build(UIReplaysEditor editor, UIFilmPanel film, Set<String> keys, Map<String, IKey> filterLabels)
    {
        ReplayToolbarSections replay = new ReplayToolbarSections(editor, film);
        ToolbarItem filter = ToolbarItem.action(UIKeys.FILM_REPLAY_FILTER_SHEETS, () -> ReplayKeyframeContextAndBg.openTrackFilter(editor, keys, filterLabels))
            .icon(Icons.FILTER)
            .enabledIf(() -> editor.keyframeEditor != null && !editor.keyframeEditor.view.isEditing());
        List<ToolbarSection> sections = new ArrayList<>();

        sections.add(ReplaySections.replay(film));
        sections.addAll(KeyframeSections.build(replay::getKeyframes, List.of(), List.of(replay.getRenameItem(), filter, replay.getAnimationItem(), replay.getLimbsItem()), replay.getColumnItems()));
        /* The POV timeline has no list of actors to add to */
        if (!editor.isPovOnly())
        {
            sections.add(ReplayActorSection.build(editor, film));
        }

        sections.add(HistorySection.history(film));

        return sections;
    }

    private ToolbarItem getAnimationItem()
    {
        return ToolbarItem.action(UIKeys.FILM_REPLAY_CONTEXT_ANIMATION_TO_KEYFRAMES, () -> KeyframeModes.pickTrack(this.getKeyframes(),
            (sheet) -> ReplayKeyframeContextAndBg.getAnimatedForm(sheet) != null,
            (sheet) -> ReplayKeyframeContextAndBg.openAnimationToKeyframes(this.editor, this.film, sheet, ReplayKeyframeContextAndBg.getAnimatedForm(sheet))))
            .icon(Icons.POSE)
            .enabledIf(() -> this.getKeyframes() != null && this.getKeyframes().getActions().canPlace());
    }

    private ToolbarItem getRenameItem()
    {
        return this.pickItem(UIKeys.FILM_REPLAY_RENAME_SHEET, (sheet) -> true, (sheet) -> ReplayTrackActions.rename(this.editor, sheet))
            .icon(Icons.FONT);
    }

    /** Only the pose tracks with selected keyframes can be picked. */
    private ToolbarItem getLimbsItem()
    {
        return this.pickItem(UIKeys.FILM_REPLAY_CONTEXT_POSES_TO_LIMBS,
            (sheet) -> ReplayTrackActions.getLimbForm(this.editor, sheet) != null,
            (sheet) -> ReplayTrackActions.posesToLimbs(this.editor, sheet))
            .icon(Icons.LIMB);
    }

    private ToolbarItem pickItem(IKey label, Predicate<UIKeyframeSheet> eligible, Consumer<UIKeyframeSheet> action)
    {
        return ToolbarItem.action(label, () -> KeyframeModes.pickTrack(this.getKeyframes(), eligible, action))
            .enabledIf(() -> this.getKeyframes() != null && this.getKeyframes().getActions().canPlace());
    }

    private UIKeyframes getKeyframes()
    {
        return this.editor.keyframeEditor == null ? null : this.editor.keyframeEditor.view;
    }

    /* A column writes the tracks of the actor at once */

    private List<ToolbarItem> getColumnItems()
    {
        return List.of(
            ToolbarItem.action(UIKeys.KEYFRAMES_INSERT_AT_TIMELINE, () -> this.film.getController().insertFrame())
                .icon(Icons.ADD)
                .shortcut(Keys.FILM_CONTROLLER_INSERT_FRAME)
                .enabledIf(() -> this.getKeyframes() != null && this.editor.getReplay() != null),
            ToolbarItem.action(UIKeys.KEYFRAMES_INSERT_AT_CURSOR, () -> KeyframeModes.insertColumn(this.getKeyframes(), this::getColumn, this::insertColumn))
                .icon(Icons.CURSOR)
                .enabledIf(this::canInsertColumn)
        );
    }

    /** Away from the playhead there is nothing to record, so only tracks that can be interpolated make a column. */
    private boolean canInsertColumn()
    {
        UIReplaysEditor.ReplayCategory category = this.editor.getCategory();
        boolean supported = category == UIReplaysEditor.ReplayCategory.ALL
            || category == UIReplaysEditor.ReplayCategory.PLAYER
            || category == UIReplaysEditor.ReplayCategory.POSE;

        return supported && this.editor.getReplay() != null && this.getKeyframes() != null && this.getKeyframes().getActions().canPlace();
    }

    private Collection<? extends KeyframeChannel<?>> getColumn()
    {
        Replay replay = this.editor.getReplay();

        if (replay == null)
        {
            return List.of();
        }

        if (this.editor.getCategory() == UIReplaysEditor.ReplayCategory.POSE)
        {
            List<KeyframeChannel<?>> bones = new ArrayList<>();

            for (KeyframeChannel<?> channel : replay.properties.properties.values())
            {
                if (PerLimbService.isPoseBoneChannel(channel.getId()))
                {
                    bones.add(channel);
                }
            }

            return bones;
        }

        return replay.keyframes.getTransformChannels();
    }

    private void insertColumn(float tick)
    {
        Replay replay = this.editor.getReplay();

        if (replay == null)
        {
            return;
        }

        if (this.editor.getCategory() == UIReplaysEditor.ReplayCategory.POSE)
        {
            UIReplaysEditorUtils.insertPoseKeyframesAtTick(replay, tick);
        }
        else
        {
            BaseValue.edit(replay.keyframes, (keyframes) -> keyframes.insertInterpolated(tick));
        }
    }
}
