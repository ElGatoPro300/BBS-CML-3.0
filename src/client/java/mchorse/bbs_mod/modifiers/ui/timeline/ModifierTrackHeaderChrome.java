package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.IKeyframeTrackHeaderChrome;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Hover drag + compact/expanded controls for the modifiers timeline label strip.
 */
public class ModifierTrackHeaderChrome implements IKeyframeTrackHeaderChrome
{
    public static final int HANDLE_W = 18;
    public static final int EXPAND_W = 18;
    public static final int CHROME_W = HANDLE_W + EXPAND_W;

    private final Supplier<ModifierTrackListModel> model;
    private final Runnable onExpandToggled;
    private final Runnable onReorderCommitted;
    private final Consumer<String> onLabelClick;
    private final ModifierTrackDragProcessor drag = new ModifierTrackDragProcessor();
    private Supplier<List<Integer>> topLevelHeights = Collections::emptyList;

    public ModifierTrackHeaderChrome(
        Supplier<ModifierTrackListModel> model,
        Runnable onExpandToggled,
        Runnable onReorderCommitted
    )
    {
        this(model, onExpandToggled, onReorderCommitted, null);
    }

    public ModifierTrackHeaderChrome(
        Supplier<ModifierTrackListModel> model,
        Runnable onExpandToggled,
        Runnable onReorderCommitted,
        Consumer<String> onLabelClick
    )
    {
        this.model = model;
        this.onExpandToggled = onExpandToggled;
        this.onReorderCommitted = onReorderCommitted;
        this.onLabelClick = onLabelClick;
    }

    /**
     * Pixel heights of each concat top-level row (compact sheet or expanded group).
     */
    public void setTopLevelHeights(Supplier<List<Integer>> topLevelHeights)
    {
        this.topLevelHeights = topLevelHeights == null ? Collections::emptyList : topLevelHeights;
    }

    @Override
    public boolean applies(UIKeyframeElement element)
    {
        /* Top-level package (compact) or expanded group header only — not param children. */
        if (element instanceof ModifierTrackGroup)
        {
            return true;
        }

        if (element instanceof UIKeyframeSheet sheet)
        {
            String id = ModifierKeyframePaths.extractInstanceId(sheet.id);

            return !id.isEmpty() && !this.isExpandedId(id);
        }

        return false;
    }

    @Override
    public boolean hasDragHandle(UIKeyframeElement element)
    {
        if (!this.applies(element))
        {
            return false;
        }

        String id = this.instanceId(element);
        ModifierTrackListModel trackModel = this.model.get();

        if (id == null || trackModel == null)
        {
            return false;
        }

        ModifierTrackOwnership ownership = trackModel.ownershipOf(id);
        ModifierStack stack = trackModel.getStack(ownership);

        return stack != null && stack.size() > 1;
    }

    @Override
    public boolean isExpanded(UIKeyframeElement element)
    {
        String id = this.instanceId(element);

        return id != null
            && BBSSettings.editorLayoutSettings != null
            && BBSSettings.editorLayoutSettings.isModifierTrackExpanded(id);
    }

    @Override
    public Icon dragIcon()
    {
        return Icons.ALL_DIRECTIONS;
    }

    @Override
    public Icon expandIcon(boolean expanded)
    {
        return expanded ? Icons.VERTICAL_ARROW : Icons.LIST;
    }

    @Override
    public boolean onToggleExpand(UIKeyframeElement element)
    {
        String id = this.instanceId(element);

        if (id == null || BBSSettings.editorLayoutSettings == null)
        {
            return false;
        }

        boolean next = !BBSSettings.editorLayoutSettings.isModifierTrackExpanded(id);

        BBSSettings.editorLayoutSettings.setModifierTrackExpanded(id, next);

        if (this.onExpandToggled != null)
        {
            this.onExpandToggled.run();
        }

        return true;
    }

    @Override
    public boolean onLabelClick(UIKeyframeElement element)
    {
        if (this.onLabelClick == null || !this.applies(element))
        {
            return false;
        }

        String id = this.instanceId(element);

        if (id == null || id.isEmpty())
        {
            return false;
        }

        this.onLabelClick.accept(id);

        return true;
    }

    @Override
    public boolean onBeginDrag(UIKeyframeElement element, int mouseY, int listOriginY)
    {
        if (!this.hasDragHandle(element))
        {
            return false;
        }

        String id = this.instanceId(element);

        this.drag.begin(this.model.get(), id, mouseY, listOriginY);

        return this.drag.isDragging();
    }

    @Override
    public void onDragMove(int mouseY, double trackHeight)
    {
        List<Integer> heights = this.topLevelHeights.get();

        this.drag.update(mouseY, trackHeight, heights);
    }

    @Override
    public boolean onEndDrag()
    {
        boolean moved = this.drag.commit(this.model.get());

        if (moved && this.onReorderCommitted != null)
        {
            this.onReorderCommitted.run();
        }

        return moved;
    }

    @Override
    public boolean isDragging()
    {
        return this.drag.isDragging();
    }

    @Override
    public int dragHighlightIndex()
    {
        return this.drag.getHighlightIndex();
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

        List<ModifierTrackListModel.Entry> entries = trackModel.getEntries();

        for (int i = 0; i < entries.size(); i++)
        {
            if (id.equals(entries.get(i).modifier().instanceId.get()))
            {
                return i;
            }
        }

        return -1;
    }

    @Override
    public void renderExtras(UIContext context, UIKeyframeElement element, int lx, int y, int w, int th)
    {
        int index = this.topLevelIndex(element);
        int highlight = this.dragHighlightIndex();

        if (highlight >= 0 && index == highlight)
        {
            context.batcher.box(lx, y, lx + w, y + th, Colors.setA(Colors.ACTIVE, 0.35F));
        }

        /* Compact sheets already show ownership via sheet.icon(); groups need it here. */
        if (element instanceof ModifierTrackGroup group && group.ownershipIcon != null && th >= 12)
        {
            context.batcher.icon(
                group.ownershipIcon,
                Colors.setA(Colors.WHITE, 0.7F),
                lx + w - 16,
                y + th / 2 - group.ownershipIcon.h / 2
            );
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

    private boolean isExpandedId(String instanceId)
    {
        return BBSSettings.editorLayoutSettings != null
            && BBSSettings.editorLayoutSettings.isModifierTrackExpanded(instanceId);
    }
}
