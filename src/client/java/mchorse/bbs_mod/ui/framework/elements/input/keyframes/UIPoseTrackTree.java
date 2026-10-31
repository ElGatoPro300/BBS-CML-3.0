package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.utils.TreeGuides;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Visual bone branches; does not change channels or the model's skeleton. */
public final class UIPoseTrackTree
{
    public static final String ANIMATED_ONLY = "bone_tracks.only_animated";
    private static final String STATE_PREFIX = "bone_track:";
    private final Map<UIKeyframeSheet, UIKeyframeSheet> parents = new HashMap<>();
    private final Set<UIKeyframeSheet> bones = new HashSet<>();
    private final Set<UIKeyframeSheet> animated = new HashSet<>();
    private final Set<String> collapsed = new HashSet<>();
    /** The tracks the filter of the animated ones does not hide: the bones of a Pose Overlay are not the bone tracks of a replay */
    private final Set<UIKeyframeSheet> exempt = new HashSet<>();
    /** The parents of the tracks that are not bone tracks of a replay (a Pose Overlay) already met: they start folded the first time */
    private final Set<String> met = new HashSet<>();

    public void configure(Map<UIKeyframeSheet, List<UIKeyframeSheet>> tabs, Map<UIKeyframeSheet, TreeGuides.Meta> metas)
    {
        this.configure(tabs, metas, false);
    }

    /** @param exempt whether the filter of the animated bones leaves these tracks alone */
    public void configure(Map<UIKeyframeSheet, List<UIKeyframeSheet>> tabs, Map<UIKeyframeSheet, TreeGuides.Meta> metas, boolean exempt)
    {
        this.parents.clear();
        this.bones.clear();
        this.exempt.clear();
        for (List<UIKeyframeSheet> bones : tabs.values())
        {
            this.bones.addAll(bones);

            if (exempt)
            {
                this.exempt.addAll(bones);
            }

            List<UIKeyframeSheet> stack = new ArrayList<>();
            for (UIKeyframeSheet bone : bones)
            {
                int depth = metas.getOrDefault(bone, TreeGuides.Meta.ROOT).depth();
                while (!stack.isEmpty() && metas.getOrDefault(stack.get(stack.size() - 1), TreeGuides.Meta.ROOT).depth() >= depth)
                {
                    stack.remove(stack.size() - 1);
                }
                if (!stack.isEmpty())
                {
                    this.parents.put(bone, stack.get(stack.size() - 1));
                }
                stack.add(bone);
            }
        }

        if (exempt)
        {
            for (UIKeyframeSheet parent : this.parents.values())
            {
                /* Only the root of a tree starts folded: once unfolded, its bones show their own branches open */
                if (metas.getOrDefault(parent, TreeGuides.Meta.ROOT).depth() == 0 && this.met.add(parent.id))
                {
                    this.collapsed.add(parent.id);
                }
            }
        }

        this.updateAnimated();
    }

    public void updateAnimated()
    {
        this.animated.clear();
        for (UIKeyframeSheet bone : this.bones)
        {
            if (!bone.channel.getKeyframes().isEmpty())
            {
                UIKeyframeSheet current = bone;
                while (current != null && this.animated.add(current))
                {
                    current = this.parents.get(current);
                }
            }
        }
    }

    public void restore(Map<String, Boolean> state)
    {
        this.collapsed.clear();
        state.forEach((key, value) ->
        {
            if (key.startsWith(STATE_PREFIX) && value)
            {
                this.collapsed.add(key.substring(STATE_PREFIX.length()));
            }
        });
    }

    public void remember(Map<String, Boolean> state)
    {
        for (UIKeyframeSheet sheet : this.parents.values())
        {
            state.put(STATE_PREFIX + sheet.id, this.collapsed.contains(sheet.id));
        }
    }

    public List<UIKeyframeSheet> tracks()
    {
        return List.copyOf(this.bones);
    }

    public List<UIKeyframeSheet> branch(UIKeyframeSheet root)
    {
        List<UIKeyframeSheet> branch = new ArrayList<>();
        branch.add(root);
        for (UIKeyframeSheet sheet : this.parents.keySet())
        {
            UIKeyframeSheet parent = this.parents.get(sheet);
            while (parent != null)
            {
                if (parent == root)
                {
                    branch.add(sheet);
                    break;
                }
                parent = this.parents.get(parent);
            }
        }
        return branch;
    }

    public boolean hasChildren(UIKeyframeSheet sheet)
    {
        return this.parents.containsValue(sheet);
    }

    public boolean isExpanded(UIKeyframeSheet sheet)
    {
        return !this.collapsed.contains(sheet.id);
    }

    public void toggle(UIKeyframeSheet sheet)
    {
        if (!this.collapsed.remove(sheet.id))
        {
            this.collapsed.add(sheet.id);
            for (UIKeyframeSheet child : this.branch(sheet))
            {
                if (child != sheet)
                {
                    child.selection.clear();
                }
            }
        }
    }

    public boolean isVisible(UIKeyframeSheet sheet)
    {
        UIKeyframeSheet parent = this.parents.get(sheet);
        while (parent != null)
        {
            if (this.collapsed.contains(parent.id))
            {
                return false;
            }
            parent = this.parents.get(parent);
        }
        /* Only the bone tracks of a replay (the ones this tree was configured with): the tracks of an Pose Overlay are bone tracks too */
        return !this.bones.contains(sheet) || this.exempt.contains(sheet) || !BBSSettings.disabledSheets.get().contains(ANIMATED_ONLY)
            || this.animated.contains(sheet);
    }
}
