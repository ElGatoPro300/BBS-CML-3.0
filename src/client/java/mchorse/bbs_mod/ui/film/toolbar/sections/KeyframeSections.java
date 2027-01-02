package mchorse.bbs_mod.ui.film.toolbar.sections;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.toolbar.ToolbarItem;
import mchorse.bbs_mod.ui.film.toolbar.ToolbarSection;
import mchorse.bbs_mod.ui.film.toolbar.modes.KeyframeModes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.KeyframeActions;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Sections of a keyframe editor. The editor is asked for every time, because timelines rebuild theirs; while there is
 * none, every row is disabled.
 */
public final class KeyframeSections
{
    private final Supplier<UIKeyframes> keyframes;

    private KeyframeSections(Supplier<UIKeyframes> keyframes)
    {
        this.keyframes = keyframes;
    }

    /**
     * @param add rows the timeline puts first in Add
     * @param tracks rows the timeline puts first in Tracks, or null for a timeline without that section
     */
    public static List<ToolbarSection> build(Supplier<UIKeyframes> keyframes, List<ToolbarItem> add, List<ToolbarItem> tracks)
    {
        return build(keyframes, add, tracks, List.of());
    }

    /**
     * @param columns rows that insert on several tracks at once, put first in the insert submenu; the first is also what
     * clicking that submenu does
     */
    public static List<ToolbarSection> build(Supplier<UIKeyframes> keyframes, List<ToolbarItem> add, List<ToolbarItem> tracks, List<ToolbarItem> columns)
    {
        KeyframeSections sections = new KeyframeSections(keyframes);

        List<ToolbarSection> built = new ArrayList<>(List.of(sections.add(add, columns), sections.edit(), sections.select(), sections.keyframes()));

        if (tracks != null)
        {
            built.add(sections.tracks(tracks));
        }

        return built;
    }

    private ToolbarSection add(List<ToolbarItem> extra, List<ToolbarItem> columns)
    {
        ToolbarSection section = new ToolbarSection(UIKeys.TIMELINE_TOOLBAR_ADD, Icons.ADD);

        if (!extra.isEmpty())
        {
            section.add(extra.toArray(new ToolbarItem[0]));
            section.add(ToolbarItem.separator());
        }

        return section.add(
            this.insert(columns),
            this.duplicate(),
            ToolbarItem.separator(),
            this.item(Keys.PRESETS.label, KeyframeActions::openPresets, KeyframeActions::canModify).icon(Icons.MORE).shortcut(Keys.PRESETS)
        );
    }

    private ToolbarItem insert(List<ToolbarItem> columns)
    {
        List<ToolbarItem> rows = new ArrayList<>(columns);

        if (!rows.isEmpty())
        {
            rows.add(ToolbarItem.separator());
        }

        rows.add(this.mode(UIKeys.KEYFRAMES_INSERT_SINGLE_AT_TIMELINE, (view) -> KeyframeModes.insertSingle(view, true), KeyframeActions::canPlace).icon(Icons.ADD));
        rows.add(this.mode(UIKeys.KEYFRAMES_INSERT_SINGLE_AT_CURSOR, (view) -> KeyframeModes.insertSingle(view, false), KeyframeActions::canPlace)
            .icon(Icons.POINTER)
            .clickShortcut(InputCodes.KEY_LEFT_CONTROL));

        ToolbarItem insert = ToolbarItem.submenu(Keys.FILM_CONTROLLER_INSERT_FRAME.label, rows.toArray(new ToolbarItem[0]))
            .icon(Icons.ADD)
            .enabledIf(() -> this.keyframes.get() != null && this.keyframes.get().getActions().canModify());

        if (!columns.isEmpty())
        {
            ToolbarItem first = columns.get(0);

            insert.defaultAction(first::run).shortcut(first.getShortcut());
        }

        return insert;
    }

    private ToolbarItem duplicate()
    {
        Predicate<KeyframeActions> available = (actions) -> actions.canPlace() && actions.hasSelection();

        return ToolbarItem.submenu(UIKeys.KEYFRAMES_DUPLICATE,
            this.mode(UIKeys.KEYFRAMES_DUPLICATE_AT_CURSOR, (view) -> KeyframeModes.duplicate(view, false), available)
                .icon(Icons.CURSOR)
                .clickShortcut(InputCodes.KEY_LEFT_ALT),
            this.mode(UIKeys.KEYFRAMES_DUPLICATE_AT_TIMELINE, (view) -> KeyframeModes.duplicate(view, true), available).icon(Icons.ADD)
        ).icon(Icons.COPY).enabledIf(() -> this.keyframes.get() != null && available.test(this.keyframes.get().getActions()));
    }

    private ToolbarItem paste()
    {
        return ToolbarItem.submenu(UIKeys.KEYFRAMES_CONTEXT_PASTE,
            this.mode(UIKeys.KEYFRAMES_CONTEXT_PASTE_AT_CURSOR, (view) -> KeyframeModes.paste(view, false), KeyframeActions::canPaste).icon(Icons.PASTE),
            this.mode(UIKeys.KEYFRAMES_CONTEXT_PASTE_AT_TIMELINE, (view) -> KeyframeModes.paste(view, true), KeyframeActions::canPaste).icon(Icons.PASTE)
        ).icon(Icons.PASTE).shortcut(Keys.PASTE).enabledIf(() -> this.keyframes.get() != null && this.keyframes.get().getActions().canPaste());
    }

    private ToolbarSection edit()
    {
        return new ToolbarSection(UIKeys.TIMELINE_TOOLBAR_EDIT, Icons.EDIT).add(
            this.item(UIKeys.KEYFRAMES_CONTEXT_COPY, KeyframeActions::copy, KeyframeActions::hasSelection).icon(Icons.COPY).shortcut(Keys.COPY),
            this.item(Keys.CUT.label, KeyframeActions::cut, KeyframeActions::hasSelection).icon(Icons.CUT).shortcut(Keys.CUT),
            this.paste(),
            ToolbarItem.separator(),
            this.item(UIKeys.KEYFRAMES_CONTEXT_MAXIMIZE, KeyframeActions::viewAll, KeyframeActions::canModify).icon(Icons.MAXIMIZE).shortcut(Keys.KEYFRAMES_MAXIMIZE),
            this.item(UIKeys.KEYFRAMES_CONTEXT_ROUND, KeyframeActions::round, KeyframeActions::hasSelection).icon(Icons.OUTLINE_SPHERE),
            ToolbarItem.separator(),
            this.item(UIKeys.KEYFRAMES_CONTEXT_REMOVE, KeyframeActions::remove, KeyframeActions::hasSelection).icon(Icons.REMOVE).shortcut(Keys.DELETE).destructive()
        );
    }

    private ToolbarSection select()
    {
        return new ToolbarSection(UIKeys.TIMELINE_TOOLBAR_SELECT, Icons.POINTER).add(
            this.item(UIKeys.KEYFRAMES_CONTEXT_SELECT_ALL, KeyframeActions::selectAll, KeyframeActions::canModify).shortcut(Keys.KEYFRAMES_SELECT_ALL),
            this.item(UIKeys.KEYFRAMES_KEYS_SELECT_LEFT, (a) -> a.selectSide(-1), KeyframeActions::canModify).shortcut(Keys.KEYFRAMES_SELECT_LEFT),
            this.item(UIKeys.KEYFRAMES_KEYS_SELECT_RIGHT, (a) -> a.selectSide(1), KeyframeActions::canModify).shortcut(Keys.KEYFRAMES_SELECT_RIGHT),
            this.mode(UIKeys.KEYFRAMES_KEYS_SELECT_PREV, (view) -> KeyframeModes.selectNeighbor(view, -1), KeyframeActions::canSelectNeighbor).shortcut(Keys.KEYFRAMES_SELECT_PREV),
            this.mode(UIKeys.KEYFRAMES_KEYS_SELECT_NEXT, (view) -> KeyframeModes.selectNeighbor(view, 1), KeyframeActions::canSelectNeighbor).shortcut(Keys.KEYFRAMES_SELECT_NEXT),
            ToolbarItem.submenu(UIKeys.KEYFRAMES_KEYS_SELECT_SAME,
                this.mode(UIKeys.KEYFRAMES_KEYS_SELECT_SAME_ALL, (view) -> KeyframeModes.selectSame(view, false), KeyframeActions::canPlace),
                this.mode(UIKeys.KEYFRAMES_KEYS_SELECT_SAME_TRACK, (view) -> KeyframeModes.selectSame(view, true), KeyframeActions::canPlace)
            ).shortcut(Keys.KEYFRAMES_SELECT_SAME).enabledIf(() -> this.keyframes.get() != null && this.keyframes.get().getActions().canPlace()),
            ToolbarItem.separator(),
            this.item(UIKeys.KEYFRAMES_KEYS_SELECT_COLUMN, KeyframeActions::selectColumn, KeyframeActions::canModify).icon(Icons.FULLSCREEN)
        );
    }

    private ToolbarSection keyframes()
    {
        return new ToolbarSection(UIKeys.TIMELINE_TOOLBAR_KEYFRAMES, Icons.MAIN_HANDLE).add(
            this.item(UIKeys.KEYFRAMES_KEYS_TOGGLE_INTERP, KeyframeActions::openInterpolation, KeyframeActions::hasSelection).icon(Icons.CURVES).shortcut(Keys.KEYFRAMES_INTERP),
            ToolbarItem.submenu(UIKeys.CAMERA_PANELS_INTERPOLATION,
                this.interpolation(Interpolations.LINEAR).icon(Icons.INTERP_LINEAR),
                this.interpolation(Interpolations.BEZIER).icon(Icons.ARC),
                this.interpolation(Interpolations.HERMITE).icon(Icons.CURVES),
                this.interpolation(Interpolations.STEP).icon(Icons.INTERP_STEP)
            ).icon(Icons.CURVES),
            this.item(UIKeys.KEYFRAMES_CONTEXT_SPREAD, KeyframeActions::spread, KeyframeActions::canSpread).shortcut(Keys.KEYFRAMES_SPREAD),
            this.item(UIKeys.KEYFRAMES_KEYS_SCALE_TIME, KeyframeActions::scaleTime, KeyframeActions::canScaleTime).icon(Icons.SCALE).shortcut(Keys.KEYFRAMES_SCALE_TIME),
            this.item(UIKeys.KEYFRAMES_KEYS_STACK_KEYFRAMES, KeyframeActions::stack, KeyframeActions::hasSelection).icon(Icons.STRUCTURE).shortcut(Keys.KEYFRAMES_STACK_KEYFRAMES),
            ToolbarItem.submenu(UIKeys.KEYFRAMES_CONTEXT_ADJUST_VALUES,
                this.item(UIKeys.KEYFRAMES_CONTEXT_ADJUST_VALUES_LEFT, (a) -> a.adjustValues(false), KeyframeActions::canAdjustValues).icon(Icons.ARROW_LEFT),
                this.item(UIKeys.KEYFRAMES_CONTEXT_ADJUST_VALUES_RIGHT, (a) -> a.adjustValues(true), KeyframeActions::canAdjustValues).icon(Icons.ARROW_RIGHT)
            ).icon(Icons.SEARCH)
        );
    }

    private ToolbarSection tracks(List<ToolbarItem> extra)
    {
        ToolbarSection section = new ToolbarSection(UIKeys.TIMELINE_TOOLBAR_TRACKS, Icons.LAYOUT);

        if (!extra.isEmpty())
        {
            section.add(extra.toArray(new ToolbarItem[0]));
            section.add(ToolbarItem.separator());
        }

        return section.add(
            this.mode(UIKeys.TIMELINE_TOOLBAR_EDIT_TRACK,
                (view) -> KeyframeModes.pickTrack(view, view.getActions()::canEditTrack, view.getActions()::editTrack),
                KeyframeActions::canPickTrackToEdit).icon(Icons.EDIT),
            this.item(UIKeys.KEYFRAMES_CONTEXT_EXIT_TRACK, KeyframeActions::exitTrack, KeyframeActions::isEditingTrack).icon(Icons.CLOSE)
        );
    }

    private ToolbarItem interpolation(IInterp interp)
    {
        return this.item(UIKeys.C_INTERPOLATION.get(interp.getKey()), (a) -> a.setInterpolation(interp), KeyframeActions::hasSelection);
    }

    /** A row that starts a mode, which needs the editor and not only its actions. */
    private ToolbarItem mode(IKey label, Consumer<UIKeyframes> start, Predicate<KeyframeActions> enabled)
    {
        BooleanSupplier available = () -> this.keyframes.get() != null && enabled.test(this.keyframes.get().getActions());

        return ToolbarItem.action(label, () -> start.accept(this.keyframes.get())).enabledIf(available);
    }

    private ToolbarItem item(IKey label, Consumer<KeyframeActions> action, Predicate<KeyframeActions> enabled)
    {
        BooleanSupplier available = () -> this.keyframes.get() != null && enabled.test(this.keyframes.get().getActions());

        return ToolbarItem.action(label, () -> action.accept(this.keyframes.get().getActions())).enabledIf(available);
    }
}
