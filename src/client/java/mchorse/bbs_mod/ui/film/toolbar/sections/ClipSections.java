package mchorse.bbs_mod.ui.film.toolbar.sections;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.ClipTimelineActions;
import mchorse.bbs_mod.ui.film.UIClips;
import mchorse.bbs_mod.ui.film.UIClipsPanel;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.toolbar.ToolbarItem;
import mchorse.bbs_mod.ui.film.toolbar.ToolbarSection;
import mchorse.bbs_mod.ui.film.toolbar.modes.ClipModes;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.clips.Clip;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

/** Sections of the camera and action clip timelines. */
public final class ClipSections
{
    private final UIFilmPanel film;
    private final UIClips clips;
    private final ClipTimelineActions actions;
    private final boolean camera;
    private final BooleanSupplier canUse;
    private final BooleanSupplier canEdit;
    private final BooleanSupplier hasClip;
    private final BooleanSupplier canEditClip;

    private ClipSections(UIClipsPanel panel)
    {
        this.film = panel.filmPanel;
        this.clips = panel.clips;
        this.actions = this.clips.getActions();
        this.camera = this.clips.getFactory() == BBSMod.getFactoryCameraClips();
        this.canUse = () -> this.film.getData() != null && this.clips.getClips() != null && this.clips.canUseTimeline();
        this.canEdit = () -> this.canUse.getAsBoolean() && this.clips.canEdit();
        this.hasClip = () -> this.canUse.getAsBoolean() && panel.getClip() != null;
        this.canEditClip = () -> this.canEdit.getAsBoolean() && panel.getClip() != null;
    }

    public static List<ToolbarSection> build(UIClipsPanel panel)
    {
        ClipSections sections = new ClipSections(panel);
        List<ToolbarSection> built = new ArrayList<>();

        built.add(sections.replay());
        built.add(sections.add());
        built.add(sections.edit());
        built.add(sections.select());
        built.add(sections.transform());
        built.add(HistorySection.history(sections.film));

        return built;
    }

    private ToolbarSection replay()
    {
        return ReplaySections.replay(this.film).add(
            ToolbarItem.separator(),
            ToolbarItem.submenu(UIKeys.CAMERA_EDITOR_KEYS_MODES_LOOPING,
                ToolbarItem.action(Keys.LOOPING_SET_MIN.label, () -> ClipModes.loopStart(this.clips)).icon(Icons.IN).shortcut(Keys.LOOPING_SET_MIN).enabledIf(this.canUse),
                ToolbarItem.action(Keys.LOOPING_SET_MAX.label, () -> ClipModes.loopEnd(this.clips)).icon(Icons.OUT).shortcut(Keys.LOOPING_SET_MAX).enabledIf(this.canUse),
                ToolbarItem.action(Keys.LOOPING.label, () -> BBSSettings.editorLoop.set(!BBSSettings.editorLoop.get())).shortcut(Keys.LOOPING)
            ).icon(Icons.REVERSE)
        );
    }

    /* Add: a click on the layers says where the new clip goes */

    private ToolbarSection add()
    {
        ToolbarSection section = new ToolbarSection(UIKeys.TIMELINE_TOOLBAR_ADD, Icons.ADD).add(
            ToolbarItem.action(UIKeys.CAMERA_TIMELINE_CONTEXT_ADD_AT_CURSOR, () -> ClipModes.add(this.clips, (Integer) null)).icon(Icons.CURSOR).shortcut(Keys.ADD_AT_CURSOR).enabledIf(this.canEdit),
            ToolbarItem.action(UIKeys.CAMERA_TIMELINE_CONTEXT_ADD_AT_TICK, () -> ClipModes.add(this.clips, this.film.getCursor())).icon(Icons.SHIFT_TO).shortcut(Keys.ADD_AT_TICK).enabledIf(this.canEdit),
            ToolbarItem.action(UIKeys.CAMERA_TIMELINE_CONTEXT_ADD_ON_TOP, this.actions::showAddsOnTop).icon(Icons.UPLOAD).shortcut(Keys.ADD_ON_TOP).enabledIf(this.canEditClip),
            ToolbarItem.separator()
        );

        this.addTypeGroups(section);

        if (this.camera)
        {
            section.add(
                ToolbarItem.separator(),
                this.fromRecording(),
                ToolbarItem.action(UIKeys.CAMERA_TIMELINE_CONTEXT_RECORD_MICROPHONE, () -> ClipModes.record(this.film, this.clips)).icon(Icons.SOUND).enabledIf(this.canEdit)
            );
        }

        return section;
    }

    private void addTypeGroups(ToolbarSection section)
    {
        Map<IKey, List<String>> groups = new LinkedHashMap<>();

        if (this.camera)
        {
            groups.put(UIKeys.CAMERA_TIMELINE_CLIPS_TABS_CAMERA, List.of("idle", "path", "keyframe", "dolly"));
            groups.put(UIKeys.CAMERA_TIMELINE_CLIPS_TABS_RESOURCE, List.of("curve", "audio", "video", "shake", "translate", "angle"));
            groups.put(UIKeys.CAMERA_TIMELINE_CLIPS_TABS_SCREEN, List.of("subtitle", "hotbar", "image", "boss_bar", "effects"));
            groups.put(UIKeys.CAMERA_TIMELINE_CLIPS_TABS_ANCHOR, List.of("look", "orbit", "tracker"));
        }
        else
        {
            groups.put(UIKeys.ACTION_TIMELINE_CLIPS_TABS_BLOCKS, List.of("place_block", "interact_block", "break_block", "close_container"));
            groups.put(UIKeys.ACTION_TIMELINE_CLIPS_TABS_ITEMS, List.of("use_item", "use_block_item", "drop_item", "pickup_item", "inventory", "world_item"));
            groups.put(UIKeys.ACTION_TIMELINE_CLIPS_TABS_COMBAT, List.of("attack", "damage", "swipe", "projectile"));
        }

        /* Whatever no group names, including types of addons, goes to the last one */
        List<Link> rest = new ArrayList<>(this.clips.getFactory().getKeys());

        for (Map.Entry<IKey, List<String>> group : groups.entrySet())
        {
            List<Link> types = new ArrayList<>();

            for (String id : group.getValue())
            {
                Link type = Link.bbs(id);

                if (rest.remove(type))
                {
                    types.add(type);
                }
            }

            this.addTypeGroup(section, group.getKey(), types);
        }

        this.addTypeGroup(section, this.camera ? UIKeys.CAMERA_TIMELINE_CLIPS_TABS_EXTRAS : UIKeys.ACTION_TIMELINE_CLIPS_TABS_OTHER, rest);
    }

    private void addTypeGroup(ToolbarSection section, IKey label, List<Link> types)
    {
        if (types.isEmpty())
        {
            return;
        }

        ToolbarItem[] items = types.stream().map((type) ->
        {
            ClipFactoryData data = this.clips.getFactory().getData(type);

            return ToolbarItem.action(UIKeys.C_CLIP.get(type), () -> ClipModes.add(this.clips, type)).icon(data.icon).enabledIf(this.canEdit);
        }).toArray(ToolbarItem[]::new);

        section.add(ToolbarItem.submenu(label, items));
    }

    private ToolbarItem fromRecording()
    {
        return ToolbarItem.submenu(UIKeys.CAMERA_TIMELINE_CONTEXT_FROM_PLAYER_RECORDING, this::getRecordings)
            .icon(Icons.PLAYER)
            .enabledIf(this.canEdit);
    }

    /** One row per actor of the film. */
    private List<ToolbarItem> getRecordings()
    {
        Film data = this.film.getData();
        List<ToolbarItem> items = new ArrayList<>();

        if (data != null)
        {
            for (Replay replay : data.replays.getList())
            {
                Form form = replay.form.get();
                IKey label = IKey.constant(form == null ? "-" : form.getFormIdOrName());

                items.add(ToolbarItem.action(label, () -> ClipModes.addFromReplay(this.clips, replay)).icon(Icons.EDITOR).enabledIf(this.canEdit));
            }
        }

        return items;
    }

    /* Edit, select and transform */

    private ToolbarSection edit()
    {
        ToolbarSection section = new ToolbarSection(UIKeys.TIMELINE_TOOLBAR_EDIT, Icons.EDIT).add(
            ToolbarItem.action(UIKeys.CAMERA_TIMELINE_CONTEXT_COPY, this.clips::copySelection).icon(Icons.COPY).shortcut(Keys.COPY).enabledIf(this.hasClip),
            ToolbarItem.action(Keys.CUT.label, this.clips::cutSelection).icon(Icons.CUT).shortcut(Keys.CUT).enabledIf(this.canEditClip),
            ToolbarItem.action(UIKeys.CAMERA_TIMELINE_CONTEXT_PASTE, this.clips::pasteAtPlayhead).icon(Icons.PASTE).shortcut(Keys.PASTE).enabledIf(this.canEdit),
            ToolbarItem.action(Keys.PRESETS.label, this.clips::openPresetsAtPlayhead).icon(Icons.MORE).shortcut(Keys.PRESETS).enabledIf(this.canUse),
            ToolbarItem.separator(),
            ToolbarItem.action(UIKeys.CAMERA_TIMELINE_CONTEXT_MAXIMIZE, this.clips::viewAll).icon(Icons.MAXIMIZE).shortcut(Keys.KEYFRAMES_MAXIMIZE).enabledIf(this.canUse),
            ToolbarItem.separator(),
            ToolbarItem.action(UIKeys.CAMERA_TIMELINE_CONTEXT_CUT, this.actions::cut).icon(Icons.CUT).shortcut(Keys.CLIP_CUT).enabledIf(this.canEdit),
            ToolbarItem.action(UIKeys.CAMERA_TIMELINE_CONTEXT_SHIFT, this.actions::shiftToCursor).icon(Icons.MOVE_TO).shortcut(Keys.CLIP_SHIFT).enabledIf(this.canEditClip),
            ToolbarItem.action(UIKeys.CAMERA_TIMELINE_CONTEXT_SHIFT_DURATION, this.actions::shiftDurationToCursor).icon(Icons.SHIFT_TO).shortcut(Keys.CLIP_DURATION).enabledIf(this.canEditClip),
            ToolbarItem.action(UIKeys.CAMERA_TIMELINE_KEYS_ENABLED, this.actions::toggleEnabled).shortcut(Keys.CLIP_ENABLE).enabledIf(this.canEditClip),
            ToolbarItem.action(UIKeys.CAMERA_TIMELINE_CONTEXT_LOCK, this.actions::toggleLocked).icon(Icons.LOCKED).enabledIf(this.canEditClip)
        );

        if (this.camera)
        {
            section.add(
                ToolbarItem.separator(),
                this.convert(),
                ToolbarItem.action(UIKeys.CAMERA_TIMELINE_CONTEXT_REORGANIZE, () -> this.clips.getClips().sortLayers()).icon(Icons.EXCHANGE).enabledIf(this.canEdit)
            );
        }

        return section.add(
            ToolbarItem.separator(),
            ToolbarItem.action(UIKeys.CAMERA_TIMELINE_CONTEXT_REMOVE_CLIPS, this.actions::removeSelected).icon(Icons.REMOVE).shortcut(Keys.DELETE).destructive().enabledIf(this.canEditClip)
        );
    }

    /** Every type some clip can become; each row is available when the selected clip converts to it. */
    private ToolbarItem convert()
    {
        List<Link> targets = this.clips.getFactory().getKeys().stream()
            .flatMap((type) -> this.clips.getFactory().getData(type).converters.keySet().stream())
            .distinct()
            .toList();
        ToolbarItem[] items = targets.stream().map((target) ->
        {
            BooleanSupplier converts = () -> this.canEditClip.getAsBoolean() && this.getConverters().contains(target);

            return ToolbarItem.action(UIKeys.CAMERA_TIMELINE_CONTEXT_CONVERT_TO.format(UIKeys.C_CLIP.get(target)), () -> this.actions.convertTo(target))
                .icon(Icons.REFRESH)
                .enabledIf(converts);
        }).toArray(ToolbarItem[]::new);

        return ToolbarItem.submenu(UIKeys.CAMERA_TIMELINE_CONTEXT_CONVERT, items)
            .icon(Icons.REFRESH)
            .enabledIf(() -> this.canEditClip.getAsBoolean() && !this.getConverters().isEmpty());
    }

    private Set<Link> getConverters()
    {
        Clip clip = this.clips.getEditedClip();

        return this.clips.getFactory().getData(clip).converters.keySet();
    }

    private ToolbarSection select()
    {
        return new ToolbarSection(UIKeys.TIMELINE_TOOLBAR_SELECT, Icons.POINTER).add(
            ToolbarItem.action(UIKeys.CAMERA_EDITOR_KEYS_CLIPS_DESELECT, this.clips::deselect).shortcut(Keys.DESELECT).enabledIf(this.hasClip),
            ToolbarItem.action(Keys.CLIP_SELECT_ALL.label, this.actions::selectAll).shortcut(Keys.CLIP_SELECT_ALL).enabledIf(this.canUse),
            ToolbarItem.action(Keys.CLIP_SELECT_BEFORE.label, this.actions::selectBefore).shortcut(Keys.CLIP_SELECT_BEFORE).enabledIf(this.canUse),
            ToolbarItem.action(Keys.CLIP_SELECT_AFTER.label, this.actions::selectAfter).shortcut(Keys.CLIP_SELECT_AFTER).enabledIf(this.canUse)
        );
    }

    private ToolbarSection transform()
    {
        return new ToolbarSection(UIKeys.TIMELINE_TOOLBAR_TRANSFORM, Icons.SCALE).add(
            ToolbarItem.action(UIKeys.CAMERA_EDITOR_KEYS_EDITOR_FADE_IN, this.actions::fadeIn).shortcut(Keys.FADE_IN).enabledIf(this.canEditClip),
            ToolbarItem.action(UIKeys.CAMERA_EDITOR_KEYS_EDITOR_FADE_OUT, this.actions::fadeOut).shortcut(Keys.FADE_OUT).enabledIf(this.canEditClip)
        );
    }
}
