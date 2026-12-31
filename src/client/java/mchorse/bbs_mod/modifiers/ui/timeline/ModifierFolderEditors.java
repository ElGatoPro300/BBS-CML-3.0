package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.folders.ModifierFolderEditor;
import mchorse.bbs_mod.modifiers.folders.ModifierFolders;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds the {@link ModifierFolderEditor} of what the modifiers timeline shows: the film (the form stack and the context stack of the
 * host, with their folders) and each nested body-part region (its own stack and folders, nothing else). The editors notify nothing:
 * the timeline runs every edit inside {@link ModifierTimelineHost#editForm}, as it does for a reorder, so it is one undo step.
 */
final class ModifierFolderEditors
{
    private ModifierFolderEditors()
    {
    }

    /** The editor of the film side, or {@code null} when this timeline has no folders (the Clip workspace, nothing bound). */
    static ModifierFolderEditor root(ModifierTimelineHost host, ModifierTrackListModel model)
    {
        Form form = host.getForm();
        ModifierFolders contextFolders = host.getContextFolders();

        if (host.isClipModifiersWorkspace() || (form == null && contextFolders == null))
        {
            return null;
        }

        return new ModifierFolderEditor(
            model.getFormStack(),
            model.getContextStack(),
            form == null ? null : form.modifierFolders,
            contextFolders,
            null,
            model.getFamily()
        );
    }

    /** The editor of a nested region, or {@code null} when there is none with that prefix. */
    static ModifierFolderEditor region(ModifierTrackListModel model, String prefix)
    {
        for (ModifierTrackRegion region : model.getRegions())
        {
            if (region.prefix().equals(prefix))
            {
                return new ModifierFolderEditor(region.stack(), null, region.owner().modifierFolders, null, null, model.getFamily());
            }
        }

        return null;
    }

    /** The editor of the container a modifier is in: its region, or the film. */
    static ModifierFolderEditor of(ModifierTimelineHost host, ModifierTrackListModel model, String instanceId)
    {
        String prefix = model.regionPrefixOf(instanceId);

        return prefix.isEmpty() ? root(host, model) : region(model, prefix);
    }

    static List<ModifierFolderEditor> regions(ModifierTrackListModel model)
    {
        List<ModifierFolderEditor> editors = new ArrayList<>();

        for (ModifierTrackRegion region : model.getRegions())
        {
            editors.add(new ModifierFolderEditor(region.stack(), null, region.owner().modifierFolders, null, null, model.getFamily()));
        }

        return editors;
    }
}
