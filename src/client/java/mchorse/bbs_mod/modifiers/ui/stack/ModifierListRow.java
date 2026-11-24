package mchorse.bbs_mod.modifiers.ui.stack;

import mchorse.bbs_mod.modifiers.folders.ModifierFolders;
import mchorse.bbs_mod.modifiers.model.Modifier;

/**
 * One row of the modifiers list of the form editor: the header of a folder ({@code modifier} null) or a modifier, loose
 * ({@code folder} empty) or in a folder.
 *
 * @param definition the folder as the form keeps it (headers only; {@code null} when it has no definition: look by default)
 * @param collapsed  whether the folder is folded (headers only; its modifiers are not rows then)
 * @param members    how many modifiers the folder holds (headers only)
 * @param last       whether the modifier is the last row of its folder (for the hierarchy line)
 */
public record ModifierListRow(Modifier modifier, String folder, ModifierFolders.Folder definition, boolean collapsed, int members, boolean last)
{
    public boolean header()
    {
        return this.modifier == null;
    }
}
