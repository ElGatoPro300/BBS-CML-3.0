package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.replays.TrackPresentation;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.ui.utils.TreeGuides;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Adapts validated addon descriptors without changing the channels or keyframe selection. */
public final class AddonTrackPresentation
{
    public static void decorate(List<UIKeyframeSheet> sheets, Map<UIKeyframeSheet, List<UIKeyframeSheet>> tabs,
        Map<UIKeyframeSheet, TreeGuides.Meta> metas)
    {
        Map<String, UIKeyframeSheet> byId = new HashMap<>();
        sheets.forEach(sheet -> byId.put(sheet.id, sheet));

        for (UIKeyframeSheet sheet : sheets)
        {
            TrackPresentation custom = BBSModClient.getTrackPresentations().get(sheet.id);

            if (custom == null)
            {
                continue;
            }

            sheet.title = L10n.lang(custom.labelKey());
            sheet.color = custom.color();
            UIKeyframeSheet parent = parent(sheet, byId);

            if (parent != null)
            {
                tabs.computeIfAbsent(parent, key -> new ArrayList<>()).add(sheet);
                int depth = 0;
                Set<String> visited = new HashSet<>();
                UIKeyframeSheet current = sheet;

                while (current != null && visited.add(current.id))
                {
                    current = parent(current, byId);

                    if (current != null)
                    {
                        depth++;
                    }
                }

                metas.put(sheet, new TreeGuides.Meta(depth, 0, true));
            }
        }
    }

    private static UIKeyframeSheet parent(UIKeyframeSheet sheet, Map<String, UIKeyframeSheet> byId)
    {
        TrackPresentation descriptor = BBSModClient.getTrackPresentations().get(sheet.id);

        if (descriptor == null || descriptor.parentId().isEmpty())
        {
            return null;
        }

        String local = sheet.id.replaceFirst("^(?:[0-9]+/)+", "");
        String prefix = sheet.id.substring(0, sheet.id.length() - local.length());

        if (!prefix.isEmpty() && !descriptor.parentId().matches("^[0-9]+/.*"))
        {
            return byId.get(prefix + descriptor.parentId());
        }

        return byId.get(descriptor.parentId());
    }

    public static void order(List<UIKeyframeElement> children)
    {
        if (children.stream().anyMatch(item -> !(item instanceof UIKeyframeSheet sheet)
            || BBSModClient.getTrackPresentations().get(sheet.id) == null))
        {
            return;
        }

        List<UIKeyframeSheet> sheets = children.stream().map(item -> (UIKeyframeSheet) item).sorted(
            Comparator.comparingInt(sheet -> BBSModClient.getTrackPresentations().get(sheet.id).order())).toList();
        Map<String, UIKeyframeSheet> byId = new HashMap<>();
        sheets.forEach(sheet -> byId.put(sheet.id, sheet));
        Map<UIKeyframeSheet, List<UIKeyframeSheet>> descendants = new HashMap<>();
        List<UIKeyframeSheet> roots = new ArrayList<>();

        for (UIKeyframeSheet sheet : sheets)
        {
            UIKeyframeSheet parent = parent(sheet, byId);

            if (parent == null)
            {
                roots.add(sheet);
            }
            else
            {
                descendants.computeIfAbsent(parent, key -> new ArrayList<>()).add(sheet);
            }
        }

        children.clear();

        for (UIKeyframeSheet root : roots)
        {
            addSubtree(root, descendants, children);
        }
    }

    private static void addSubtree(UIKeyframeSheet sheet, Map<UIKeyframeSheet, List<UIKeyframeSheet>> descendants,
        List<UIKeyframeElement> children)
    {
        children.add(sheet);

        for (UIKeyframeSheet child : descendants.getOrDefault(sheet, List.of()))
        {
            addSubtree(child, descendants, children);
        }
    }
}
