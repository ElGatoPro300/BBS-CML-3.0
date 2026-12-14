package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.ui.film.toolbar.modes.TimelineInteraction;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The modifiers marked to be saved as a preset while the timeline is in that mode: which of them, and the state of a row (a folder is
 * marked when all its modifiers are, and half marked when some are). Marking a folder marks what is in it; each modifier can be unmarked
 * after.
 */
final class ModifierPresetMarks
{
    static final int NONE = 0;
    static final int ALL = 1;
    static final int PARTIAL = 2;

    private final ModifierTrackListModel model;
    private final Supplier<UIKeyframes> keyframes;
    private final Set<String> marked = new LinkedHashSet<>();
    private TimelineInteraction mode;

    ModifierPresetMarks(ModifierTrackListModel model, Supplier<UIKeyframes> keyframes)
    {
        this.model = model;
        this.keyframes = keyframes;
    }

    /** Starts marking with some modifiers already marked, in the mode that is going to stay on while it lasts. */
    void begin(TimelineInteraction mode, Collection<String> initial)
    {
        this.mode = mode;
        this.marked.clear();
        this.marked.addAll(initial);
    }

    boolean isActive()
    {
        UIKeyframes view = this.keyframes.get();

        return this.mode != null && view != null && view.getInteractions().isActive(this.mode);
    }

    int count()
    {
        return this.marked.size();
    }

    /** The ids of the modifiers a row stands for: the modifier itself, or the ones in a folder. */
    List<String> idsOf(UIKeyframeElement element)
    {
        List<String> ids = new ArrayList<>();

        if (element instanceof ModifierTrackGroup group)
        {
            ids.add(group.instanceId);
        }
        else if (element instanceof UIKeyframeSheet sheet)
        {
            String id = ModifierKeyframePaths.extractInstanceId(sheet.id);

            if (!id.isEmpty())
            {
                ids.add(id);
            }
        }
        else if (element instanceof ModifierFolderHeader folder)
        {
            for (ModifierTrackListModel.Entry entry : this.model.getAllEntries())
            {
                String id = entry.modifier().instanceId.get();

                if (entry.modifier().group.get().equals(folder.name) && this.model.regionPrefixOf(id).equals(folder.prefix))
                {
                    ids.add(id);
                }
            }
        }

        ids.removeIf((id) -> this.model.findModifier(id) == null);

        return ids;
    }

    int stateOf(UIKeyframeElement element)
    {
        List<String> ids = this.idsOf(element);
        int count = 0;

        for (String id : ids)
        {
            count += this.marked.contains(id) ? 1 : 0;
        }

        return count == 0 ? NONE : (count == ids.size() ? ALL : PARTIAL);
    }

    /** Marks a row that is not (all) marked, unmarks one that is. */
    void toggle(UIKeyframeElement element)
    {
        List<String> ids = this.idsOf(element);

        if (ids.isEmpty())
        {
            return;
        }

        if (this.stateOf(element) == ALL)
        {
            this.marked.removeAll(ids);
        }
        else
        {
            this.marked.addAll(ids);
        }
    }

    /** The marked modifiers in the order of the timeline. */
    List<Modifier> modifiers()
    {
        List<Modifier> modifiers = new ArrayList<>();

        for (ModifierTrackListModel.Entry entry : this.model.getAllEntries())
        {
            if (this.marked.contains(entry.modifier().instanceId.get()))
            {
                modifiers.add(entry.modifier());
            }
        }

        return modifiers;
    }
}
