package mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs;

import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIPoseTrackTree;
import mchorse.bbs_mod.ui.utils.TreeGuides;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Manages hierarchical row visibility, pose-tab expansion, bone tree nesting,
 * and Y-offset layout caches for {@link UIKeyframeDopeSheet}.
 */
final class DopeSheetHierarchy
{
    private final UIKeyframeDopeSheet owner;
    private final UIPoseTrackTree poseTree;

    final Map<UIKeyframeSheet, Integer> sheetYCache = new HashMap<>();
    final Map<UIKeyframeGroup, Integer> groupYCache = new HashMap<>();
    final Map<UIKeyframeSheet, UIKeyframeSheet> poseTabRoots = new HashMap<>();
    final Map<UIKeyframeSheet, TreeGuides.Meta> poseTabMetas = new HashMap<>();
    final Set<UIKeyframeSheet> poseTabParents = new HashSet<>();
    final Set<UIKeyframeSheet> expandedPoseTabs = new HashSet<>();

    DopeSheetHierarchy(UIKeyframeDopeSheet owner, UIPoseTrackTree poseTree)
    {
        this.owner = owner;
        this.poseTree = poseTree;
    }

    int calculateLayout(List<UIKeyframeElement> elements, int y)
    {
        int trackHeight = (int) this.owner.getTrackHeight();

        for (UIKeyframeElement element : elements)
        {
            if (element instanceof UIKeyframeSheet sheet)
            {
                if (!this.isVisible(sheet))
                {
                    continue;
                }

                this.sheetYCache.put(sheet, y);
            }
            else if (element instanceof UIKeyframeGroup group)
            {
                this.groupYCache.put(group, y);

                if (group.packageSheet != null)
                {
                    this.sheetYCache.put(group.packageSheet, y);
                }
            }

            y += trackHeight;

            if (element instanceof UIKeyframeGroup group)
            {
                y = this.calculateLayout(group.getVisibleChildren(), y);
            }
        }

        return y;
    }

    int getElementHeight(UIKeyframeElement element)
    {
        int trackHeight = (int) this.owner.getTrackHeight();

        if (element instanceof UIKeyframeSheet sheet && !this.isVisible(sheet))
        {
            return 0;
        }

        if (element instanceof UIKeyframeGroup group)
        {
            int h = trackHeight;

            for (UIKeyframeElement child : group.getVisibleChildren())
            {
                h += this.getElementHeight(child);
            }

            return h;
        }

        return trackHeight;
    }

    boolean isVisible(UIKeyframeSheet sheet)
    {
        UIKeyframeSheet root = this.poseTabRoots.get(sheet);

        return (root == null || this.expandedPoseTabs.contains(root))
            && this.poseTree.isVisible(sheet)
            && !this.isInCollapsedGroup(this.owner.getElements(), sheet);
    }

    int getSheetIndent(UIKeyframeSheet sheet)
    {
        if (!this.poseTabRoots.containsKey(sheet) && !this.poseTabMetas.containsKey(sheet))
        {
            return 0;
        }

        TreeGuides.Meta meta = this.poseTabMetas.get(sheet);
        int depth = meta == null ? 1 : Math.max(0, meta.depth());

        return depth * TreeGuides.DEFAULT_INDENT;
    }

    boolean isPoseTabParent(UIKeyframeSheet sheet)
    {
        return this.poseTabParents.contains(sheet) || this.poseTree.hasChildren(sheet);
    }

    List<UIKeyframeSheet> getInteractiveSheets(List<UIKeyframeSheet> allSheets)
    {
        List<UIKeyframeSheet> visible = new ArrayList<>();

        for (UIKeyframeSheet sheet : allSheets)
        {
            if (this.isVisible(sheet))
            {
                visible.add(sheet);
            }
        }

        return visible;
    }

    void configurePoseTabs(Map<UIKeyframeSheet, List<UIKeyframeSheet>> tabs, Map<UIKeyframeSheet, TreeGuides.Meta> metas, Set<String> expandedPoseIds)
    {
        this.poseTabRoots.clear();
        this.poseTabMetas.clear();
        this.poseTabParents.clear();
        this.expandedPoseTabs.clear();

        for (Map.Entry<UIKeyframeSheet, List<UIKeyframeSheet>> entry : tabs.entrySet())
        {
            UIKeyframeSheet parent = entry.getKey();

            this.poseTabParents.add(parent);

            if (expandedPoseIds.contains(parent.id))
            {
                this.expandedPoseTabs.add(parent);
            }

            for (UIKeyframeSheet child : entry.getValue())
            {
                this.poseTabRoots.put(child, parent);
                this.poseTabMetas.put(child, metas.getOrDefault(child, new TreeGuides.Meta(1, 0, false)));
            }
        }

        this.poseTree.configure(tabs, metas);
    }

    boolean configureBoneTrees(List<UIKeyframeElement> elements)
    {
        List<UIKeyframeSheet> bones = new ArrayList<>();
        Map<UIKeyframeSheet, TreeGuides.Meta> metas = new HashMap<>();

        this.collectBoneTracks(elements, bones);

        for (UIKeyframeSheet bone : bones)
        {
            metas.put(bone, bone.boneMeta);
            this.poseTabMetas.put(bone, bone.boneMeta);
        }

        if (!bones.isEmpty())
        {
            this.poseTree.configure(Map.of(bones.get(0), bones), metas, true);

            return true;
        }

        return false;
    }

    Set<String> getExpandedPoseTabIds()
    {
        Set<String> expandedIds = new HashSet<>();

        for (UIKeyframeSheet sheet : this.expandedPoseTabs)
        {
            expandedIds.add(sheet.id);
        }

        return expandedIds;
    }

    void clearPoseState()
    {
        this.poseTree.configure(Map.of(), Map.of());
        this.poseTabRoots.clear();
        this.poseTabMetas.clear();
        this.poseTabParents.clear();
        this.expandedPoseTabs.clear();
    }

    void togglePoseTab(UIKeyframeSheet parent)
    {
        if (!this.poseTabParents.contains(parent))
        {
            this.poseTree.toggle(parent);

            return;
        }

        if (this.expandedPoseTabs.contains(parent))
        {
            this.expandedPoseTabs.remove(parent);

            for (Map.Entry<UIKeyframeSheet, UIKeyframeSheet> entry : this.poseTabRoots.entrySet())
            {
                if (entry.getValue() == parent)
                {
                    entry.getKey().selection.clear();
                }
            }
        }
        else
        {
            this.expandedPoseTabs.add(parent);
        }
    }

    UIKeyframeSheet getSheetAtY(int mouseY)
    {
        if (mouseY < this.owner.getKeyframes().contentArea.y || mouseY >= this.owner.getKeyframes().contentArea.ey())
        {
            return null;
        }

        int relY = mouseY - this.owner.getDopeSheetY();
        double trackHeight = this.owner.getTrackHeight();

        for (Map.Entry<UIKeyframeSheet, Integer> entry : this.sheetYCache.entrySet())
        {
            int y = entry.getValue();

            if (relY >= y && relY < y + trackHeight)
            {
                return entry.getKey();
            }
        }

        return null;
    }

    UIKeyframeGroup getGroupAtY(int mouseY)
    {
        if (mouseY < this.owner.getKeyframes().contentArea.y || mouseY >= this.owner.getKeyframes().contentArea.ey())
        {
            return null;
        }

        int relY = mouseY - this.owner.getDopeSheetY();
        double trackHeight = this.owner.getTrackHeight();

        for (Map.Entry<UIKeyframeGroup, Integer> entry : this.groupYCache.entrySet())
        {
            int y = entry.getValue();

            if (relY >= y && relY < y + trackHeight)
            {
                return entry.getKey();
            }
        }

        return null;
    }

    private boolean isInCollapsedGroup(List<UIKeyframeElement> elements, UIKeyframeSheet sheet)
    {
        for (UIKeyframeElement element : elements)
        {
            if (element instanceof UIKeyframeGroup group)
            {
                if (group.collapsed && this.containsSheet(group.children, sheet)
                    && !this.containsSheet(group.getVisibleChildren(), sheet))
                {
                    return true;
                }

                if (this.isInCollapsedGroup(group.getVisibleChildren(), sheet))
                {
                    return true;
                }
            }
        }

        return false;
    }

    private boolean containsSheet(List<UIKeyframeElement> elements, UIKeyframeSheet sheet)
    {
        for (UIKeyframeElement element : elements)
        {
            if (element == sheet)
            {
                return true;
            }

            if (element instanceof UIKeyframeGroup group
                && (group.packageSheet == sheet || this.containsSheet(group.children, sheet)))
            {
                return true;
            }
        }

        return false;
    }

    private void collectBoneTracks(List<UIKeyframeElement> elements, List<UIKeyframeSheet> out)
    {
        for (UIKeyframeElement element : elements)
        {
            if (element instanceof UIKeyframeSheet sheet)
            {
                if (sheet.boneMeta != null)
                {
                    out.add(sheet);
                }
            }
            else if (element instanceof UIKeyframeGroup group)
            {
                this.collectBoneTracks(group.children, out);
            }
        }
    }
}
