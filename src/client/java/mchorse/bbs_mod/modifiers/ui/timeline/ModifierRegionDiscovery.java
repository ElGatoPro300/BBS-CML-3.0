package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.model.LimbTarget;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Finds the nested body-part forms of a root form that own modifiers, in tree
 * order (a parent region precedes its children). Zero-UI.
 */
public final class ModifierRegionDiscovery
{
    private ModifierRegionDiscovery()
    {
    }

    public static List<ModifierTrackRegion> discover(Form root)
    {
        if (root == null || root.parts.getAllTyped().isEmpty())
        {
            return Collections.emptyList();
        }

        List<ModifierTrackRegion> regions = new ArrayList<>();

        walk(root, "", 1, regions);

        return regions;
    }

    private static void walk(Form form, String prefix, int depth, List<ModifierTrackRegion> out)
    {
        for (BodyPart part : form.parts.getAllTyped())
        {
            Form child = part.getForm();

            if (child == null)
            {
                continue;
            }

            String childPrefix = LimbTarget.childPrefix(prefix, part.getUid());

            if (child.modifiers.size() > 0)
            {
                out.add(new ModifierTrackRegion(child, childPrefix, child.modifiers, child.getDisplayName(), depth));
            }

            walk(child, childPrefix, depth + 1, out);
        }
    }
}
