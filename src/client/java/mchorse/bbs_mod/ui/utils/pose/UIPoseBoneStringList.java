package mchorse.bbs_mod.ui.utils.pose;

import mchorse.bbs_mod.ui.utils.bones.UIBoneTreeList;

import java.util.List;
import java.util.function.Consumer;

/**
 * Bone tree list for {@link UIPoseEditor}: supports hierarchy indentation and tree guides,
 * as well as multi-selection with the default list behavior (Shift = range selection, Ctrl = toggle).
 */
public class UIPoseBoneStringList extends UIBoneTreeList
{
    public UIPoseBoneStringList(Consumer<List<String>> callback)
    {
        super(callback);

        this.multi();
    }
}
