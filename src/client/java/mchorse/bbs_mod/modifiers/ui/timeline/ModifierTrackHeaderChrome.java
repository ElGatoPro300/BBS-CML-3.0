package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.modifiers.folders.ModifierFolderEditor;
import mchorse.bbs_mod.modifiers.folders.ModifierFolderMute;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.IKeyframeTrackHeaderChrome;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Hover drag handle for the modifiers timeline label strip. Fold detail is the
 * group chevron (not a bank mode toggle).
 */
public class ModifierTrackHeaderChrome implements IKeyframeTrackHeaderChrome
{
    public static final int HANDLE_W = 18;
    public static final int CHROME_W = HANDLE_W;
    private static final int MARK_W = 20;

    private final Supplier<ModifierTrackListModel> model;
    private final Runnable onReorderCommitted;
    private Runnable onToggleCommitted;
    private final ModifierTrackDragProcessor drag = new ModifierTrackDragProcessor();
    private Supplier<List<Integer>> topLevelHeights = Collections::emptyList;
    private Function<String, RegionLayout> regionLayout = (prefix) -> null;
    private Consumer<Runnable> writeGuard = Runnable::run;
    private ModifierFolderDrag folderDrag;
    private ModifierPresetMarks marks;
    private Function<ModifierFolderHeader, ModifierFolderEditor> folderEditors = (header) -> null;

    /**
     * Where the tracks of a nested region sit on the label strip.
     *
     * @param offsetY pixels from the list origin to the region's first track
     * @param heights pixel height of each track of the region
     */
    public record RegionLayout(int offsetY, List<Integer> heights)
    {
    }

    /** Highlight indices of region tracks are offset so they never match concat indices. */
    private static final int REGION_INDEX_STRIDE = 10000;

    public ModifierTrackHeaderChrome(
        Supplier<ModifierTrackListModel> model,
        Runnable onReorderCommitted
    )
    {
        this.model = model;
        this.onReorderCommitted = onReorderCommitted;
    }

    /**
     * Pixel heights of each concat top-level row (modifier group header).
     */
    public void setTopLevelHeights(Supplier<List<Integer>> topLevelHeights)
    {
        this.topLevelHeights = topLevelHeights == null ? Collections::emptyList : topLevelHeights;
    }

    /**
     * Wraps the drag commit (a stack write) so the host can make it one undo step.
     */
    public void setWriteGuard(Consumer<Runnable> writeGuard)
    {
        this.writeGuard = writeGuard == null ? Runnable::run : writeGuard;
    }

    /**
     * The drag of the timelines with folders (drop zones, line, folders); without it, or when it is not {@code enabled}, the rows are
     * reordered by index as before.
     */
    public void setFolderDrag(ModifierFolderDrag folderDrag)
    {
        this.folderDrag = folderDrag;
    }

    /** The editor of the folders a header belongs to (the film or its region), for the eye and the padlock of a folder. */
    public void setFolderEditors(Function<ModifierFolderHeader, ModifierFolderEditor> folderEditors)
    {
        this.folderEditors = folderEditors == null ? (header) -> null : folderEditors;
    }

    private boolean folders()
    {
        return this.folderDrag != null && this.folderDrag.enabled();
    }

    /** The marks of the mode that picks the modifiers of a preset: while it is on, each row has a checkbox. */
    void setMarks(ModifierPresetMarks marks)
    {
        this.marks = marks;
    }

    private boolean marking(UIKeyframeElement element)
    {
        return this.marks != null && this.marks.isActive() && this.applies(element)
            && (element instanceof ModifierFolderHeader || element instanceof ModifierTrackGroup);
    }

    /** A click on the label of a row while the marks are on marks it, and does not fold it. */
    @Override
    public boolean onHeaderSelect(UIKeyframeElement element)
    {
        if (!this.marking(element))
        {
            return false;
        }

        this.marks.toggle(element);

        return true;
    }

    public void setRegionLayout(Function<String, RegionLayout> regionLayout)
    {
        this.regionLayout = regionLayout == null ? (prefix) -> null : regionLayout;
    }

    @Override
    public boolean applies(UIKeyframeElement element)
    {
        return element instanceof ModifierTrackGroup || element instanceof ModifierFolderHeader;
    }

    @Override
    public boolean hasDragHandle(UIKeyframeElement element)
    {
        if (!this.applies(element))
        {
            return false;
        }

        if (element instanceof ModifierFolderHeader header)
        {
            return !header.locked && this.folders();
        }

        String id = this.instanceId(element);
        ModifierTrackListModel trackModel = this.model.get();

        if (id == null || trackModel == null)
        {
            return false;
        }

        /* With folders a lone modifier can still go into a folder */
        if (this.folders())
        {
            return trackModel.findModifier(id) != null;
        }

        String prefix = trackModel.regionPrefixOf(id);

        if (!prefix.isEmpty())
        {
            return trackModel.regionSize(prefix) > 1;
        }

        return trackModel.entryCount() > 1 && trackModel.visualIndexOf(id) >= 0;
    }

    @Override
    public boolean hasExpandToggle(UIKeyframeElement element)
    {
        return false;
    }

    @Override
    public boolean isExpanded(UIKeyframeElement element)
    {
        return false;
    }

    @Override
    public int extraButtons(UIKeyframeElement element)
    {
        return this.applies(element) && (element instanceof ModifierFolderHeader || this.modifierOf(element) != null) ? 2 : 0;
    }

    /** The eye of a modifier is dimmed while the eye of its folder is off: it stays, but it no longer decides. */
    @Override
    public boolean extraButtonDimmed(UIKeyframeElement element, int index)
    {
        Modifier modifier = this.modifierOf(element);

        return index == 0 && modifier != null && ModifierFolderMute.inMutedFolder(modifier);
    }

    @Override
    public Icon extraButtonIcon(UIKeyframeElement element, int index)
    {
        if (element instanceof ModifierFolderHeader folder)
        {
            return index == 0 ? (folder.muted ? Icons.INVISIBLE : Icons.VISIBLE) : (folder.locked ? Icons.LOCKED : Icons.UNLOCKED);
        }

        Modifier modifier = this.modifierOf(element);

        if (modifier == null)
        {
            return null;
        }

        if (index == 0)
        {
            return modifier.muted.get() ? Icons.INVISIBLE : Icons.VISIBLE;
        }

        return modifier.locked.get() ? Icons.LOCKED : Icons.UNLOCKED;
    }

    @Override
    public boolean extraButtonActive(UIKeyframeElement element, int index)
    {
        if (element instanceof ModifierFolderHeader folder)
        {
            return index == 0 ? folder.muted : folder.locked;
        }

        Modifier modifier = this.modifierOf(element);

        return modifier != null && (index == 0 ? modifier.muted.get() : modifier.locked.get());
    }

    @Override
    public boolean onExtraButton(UIKeyframeElement element, int index)
    {
        if (element instanceof ModifierFolderHeader folder)
        {
            return this.toggleFolder(folder, index);
        }

        Modifier modifier = this.modifierOf(element);

        if (modifier == null || index < 0 || index > 1)
        {
            return false;
        }

        this.writeGuard.accept(() ->
        {
            if (index == 0)
            {
                modifier.muted.set(!modifier.muted.get());
            }
            else
            {
                modifier.locked.set(!modifier.locked.get());
            }
        });

        Runnable committed = this.onToggleCommitted != null ? this.onToggleCommitted : this.onReorderCommitted;

        if (committed != null)
        {
            committed.run();
        }

        return true;
    }

    /** The eye (0) or the padlock (1) of a folder. */
    private boolean toggleFolder(ModifierFolderHeader folder, int index)
    {
        ModifierFolderEditor editor = this.folderEditors.apply(folder);

        if (editor == null || index < 0 || index > 1)
        {
            return false;
        }

        this.writeGuard.accept(() ->
        {
            if (index == 0)
            {
                editor.setMuted(folder.name, !folder.muted);
            }
            else
            {
                editor.setLocked(folder.name, !folder.locked);
            }
        });

        Runnable committed = this.onToggleCommitted != null ? this.onToggleCommitted : this.onReorderCommitted;

        if (committed != null)
        {
            committed.run();
        }

        return true;
    }

    /** What runs after the eye or the lock of a track changed; it defaults to the callback of the reorder. */
    public void setOnToggleCommitted(Runnable onToggleCommitted)
    {
        this.onToggleCommitted = onToggleCommitted;
    }

    private Modifier modifierOf(UIKeyframeElement element)
    {
        String id = this.instanceId(element);
        ModifierTrackListModel trackModel = this.model.get();

        return id == null || trackModel == null ? null : trackModel.findModifier(id);
    }

    @Override
    public Icon dragIcon()
    {
        return Icons.ALL_DIRECTIONS;
    }

    @Override
    public Icon expandIcon(boolean expanded)
    {
        return Icons.LIST;
    }

    @Override
    public boolean onToggleExpand(UIKeyframeElement element)
    {
        return false;
    }

    @Override
    public boolean onBeginDrag(UIKeyframeElement element, int mouseY, int listOriginY)
    {
        if (!this.hasDragHandle(element))
        {
            return false;
        }

        if (this.folders())
        {
            return this.folderDrag.begin(element);
        }

        Modifier locked = this.modifierOf(element);

        if (locked != null && locked.locked.get())
        {
            return false;
        }

        String id = this.instanceId(element);
        ModifierTrackListModel trackModel = this.model.get();
        String prefix = trackModel == null ? "" : trackModel.regionPrefixOf(id);

        if (prefix.isEmpty())
        {
            this.drag.begin(trackModel, id, mouseY, listOriginY);
        }
        else
        {
            RegionLayout layout = this.regionLayout.apply(prefix);

            if (layout == null)
            {
                return false;
            }

            this.drag.beginRegion(trackModel, prefix, id, mouseY, listOriginY + layout.offsetY());
        }

        return this.drag.isDragging();
    }

    @Override
    public void onDragMove(int mouseY, double trackHeight)
    {
        String prefix = this.drag.getRegionPrefix();
        RegionLayout layout = prefix.isEmpty() ? null : this.regionLayout.apply(prefix);
        List<Integer> heights = layout == null ? this.topLevelHeights.get() : layout.heights();

        this.drag.update(mouseY, trackHeight, heights);
    }

    @Override
    public void onDragMove(UIContext context, double trackHeight)
    {
        if (this.folderDrag != null && this.folderDrag.isDragging())
        {
            this.folderDrag.move(context);

            return;
        }

        this.onDragMove(context.mouseY, trackHeight);
    }

    @Override
    public void renderDragOverlay(UIContext context, Area area, double trackHeight)
    {
        if (this.folderDrag != null && this.folderDrag.isDragging())
        {
            this.folderDrag.renderOverlay(context, area, trackHeight);
        }
    }

    @Override
    public boolean onEndDrag()
    {
        if (this.folderDrag != null && this.folderDrag.isDragging())
        {
            boolean changed = this.folderDrag.end(this.writeGuard);

            if (changed && this.onReorderCommitted != null)
            {
                this.onReorderCommitted.run();
            }

            return changed;
        }

        boolean[] moved = {false};

        this.writeGuard.accept(() -> moved[0] = this.drag.commit(this.model.get()));

        if (moved[0] && this.onReorderCommitted != null)
        {
            this.onReorderCommitted.run();
        }

        return moved[0];
    }

    @Override
    public boolean isDragging()
    {
        return this.drag.isDragging() || (this.folderDrag != null && this.folderDrag.isDragging());
    }

    @Override
    public int dragHighlightIndex()
    {
        int index = this.drag.getHighlightIndex();
        String prefix = this.drag.getRegionPrefix();

        if (index < 0 || prefix.isEmpty())
        {
            return index;
        }

        return this.encodeRegionIndex(prefix, index);
    }

    private int encodeRegionIndex(String prefix, int local)
    {
        ModifierTrackListModel trackModel = this.model.get();
        int ordinal = trackModel == null ? -1 : trackModel.regionOrdinal(prefix);

        return ordinal < 0 ? -1 : (ordinal + 1) * REGION_INDEX_STRIDE + local;
    }

    @Override
    public int topLevelIndex(UIKeyframeElement element)
    {
        String id = this.instanceId(element);
        ModifierTrackListModel trackModel = this.model.get();

        if (id == null || trackModel == null)
        {
            return -1;
        }

        String prefix = trackModel.regionPrefixOf(id);

        if (!prefix.isEmpty())
        {
            int local = trackModel.indexInRegion(prefix, id);

            return local < 0 ? -1 : this.encodeRegionIndex(prefix, local);
        }

        return trackModel.visualIndexOf(id);
    }

    @Override
    public int trailingWidth(UIKeyframeElement element)
    {
        return this.trailingWidth(element, false);
    }

    @Override
    public int trailingWidth(UIKeyframeElement element, boolean hover)
    {
        /* The checkbox sits left of whatever else is at the right, so it does not move when the row is hovered */
        return this.marking(element) ? this.baseTrailingWidth(element, false) + MARK_W : this.baseTrailingWidth(element, hover);
    }

    private int baseTrailingWidth(UIKeyframeElement element, boolean hover)
    {
        if (element instanceof ModifierFolderHeader folder)
        {
            /* On hover the eye and the padlock are the buttons at the left, so the state icons at the right are not drawn */
            return 36 + (hover ? 0 : 16 * ((folder.muted ? 1 : 0) + (folder.locked ? 1 : 0)));
        }

        if (!(element instanceof ModifierTrackGroup group))
        {
            return 0;
        }

        Modifier state = this.modifierOf(element);
        int width = (group.children.isEmpty() ? 0 : 18) + (group.ownershipIcon != null ? 18 : 0);

        /* The first state icon starts at the same offset renderExtras uses and each further one sits 16 to its left */
        /* On hover the eye and the padlock are the buttons at the left, so they are not repeated here */
        int states = state == null || (hover && this.extraButtons(element) > 0) ? 0 : (state.muted.get() ? 1 : 0) + (state.locked.get() ? 1 : 0);

        if (states > 0)
        {
            width = Math.max(width, (group.children.isEmpty() ? 34 : 52) + 16 * (states - 1));
        }

        return width;
    }

    @Override
    public void renderExtras(UIContext context, UIKeyframeElement element, int lx, int y, int w, int th)
    {
        this.renderExtras(context, element, lx, y, w, th, false);
    }

    @Override
    public void renderExtras(UIContext context, UIKeyframeElement element, int lx, int y, int w, int th, boolean hover)
    {
        if (this.marking(element))
        {
            this.renderMark(context, element, lx, y, w, th);
        }

        if (element instanceof ModifierFolderHeader folder)
        {
            this.renderFolderState(context, folder, lx, y, w, th, hover);

            return;
        }

        int index = this.topLevelIndex(element);
        int highlight = this.dragHighlightIndex();

        if (highlight >= 0 && index == highlight)
        {
            context.batcher.box(lx, y, lx + w, y + th, Colors.setA(Colors.ACTIVE, 0.35F));
        }

        /* The eye and padlock stay visible when they are on, even without hover. */
        Modifier state = this.modifierOf(element);

        if (state != null && th >= 12 && !(hover && this.extraButtons(element) > 0))
        {
            int stateX = lx + w - (element instanceof ModifierTrackGroup group2 && !group2.children.isEmpty() ? 52 : 34);

            if (state.muted.get())
            {
                context.batcher.icon(Icons.INVISIBLE, Colors.setA(Colors.WHITE, ModifierFolderMute.inMutedFolder(state) ? 0.35F : 0.7F), stateX, y + th / 2 - 8);
                stateX -= 16;
            }

            if (state.locked.get())
            {
                context.batcher.icon(Icons.LOCKED, Colors.setA(Colors.WHITE, 0.7F), stateX, y + th / 2 - 8);
            }
        }

        /* Groups need ownership icon here; shift left for the fold arrow. */
        if (element instanceof ModifierTrackGroup group && group.ownershipIcon != null && th >= 12)
        {
            int iconX = !group.children.isEmpty() ? lx + w - 34 : lx + w - 16;

            context.batcher.icon(
                group.ownershipIcon,
                Colors.setA(Colors.WHITE, 0.7F),
                iconX,
                y + th / 2 - group.ownershipIcon.h / 2
            );
        }
    }

    /** The checkbox of a row, left of what is at the right of the label, and a wash over the row when it is marked. */
    private void renderMark(UIContext context, UIKeyframeElement element, int lx, int y, int w, int th)
    {
        int state = this.marks.stateOf(element);
        int accent = BBSSettings.primaryColor.get();
        int size = 12;
        int x = lx + w - this.baseTrailingWidth(element, false) - MARK_W + 4;
        int top = y + th / 2 - size / 2;

        if (state != ModifierPresetMarks.NONE)
        {
            context.batcher.box(lx, y, lx + w, y + th, Colors.setA(accent, 0.16F));
        }

        context.batcher.box(x, top, x + size, top + size, state == ModifierPresetMarks.NONE ? 0x66000000 : Colors.setA(accent, 0.9F));
        context.batcher.outline(x, top, x + size, top + size, Colors.setA(Colors.WHITE, 0.7F));

        if (state == ModifierPresetMarks.ALL)
        {
            context.batcher.icon(Icons.CHECKMARK, Colors.WHITE, x - 2, top - 2);
        }
        else if (state == ModifierPresetMarks.PARTIAL)
        {
            context.batcher.box(x + 3, top + size / 2 - 1, x + size - 3, top + size / 2 + 1, Colors.WHITE);
        }
    }

    /** The eye and the padlock of a folder when they are on, left of its folder icon (the buttons replace them on hover). */
    private void renderFolderState(UIContext context, ModifierFolderHeader folder, int lx, int y, int w, int th, boolean hover)
    {
        if (hover || th < 12 || (!folder.muted && !folder.locked))
        {
            return;
        }

        int x = lx + w - (folder.children.isEmpty() ? 16 : 34) - 18;
        int tint = Colors.setA(Colors.WHITE, 0.7F);

        if (folder.muted)
        {
            context.batcher.icon(Icons.INVISIBLE, tint, x, y + th / 2 - 8);
            x -= 16;
        }

        if (folder.locked)
        {
            context.batcher.icon(Icons.LOCKED, tint, x, y + th / 2 - 8);
        }
    }

    private String instanceId(UIKeyframeElement element)
    {
        if (element instanceof ModifierTrackGroup group)
        {
            return group.instanceId;
        }

        if (element instanceof UIKeyframeSheet sheet)
        {
            String id = ModifierKeyframePaths.extractInstanceId(sheet.id);

            return id.isEmpty() ? null : id;
        }

        return null;
    }
}
