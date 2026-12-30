package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.KeyframeTrackCatalog;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

/** Describes the repeat_x / repeat_y / repeat_z tracks of a block form, which the track layout folds into one "Repeat" group. */
public final class BlockRepeatTracks
{
    public static final String GROUP_SUFFIX = ":repeat";
    public static final int GROUP_COLOR = Colors.ORANGE;

    private static final String[] TRACKS = {"repeat_x", "repeat_y", "repeat_z"};
    private static final IKey[] TITLES = {UIKeys.FORMS_EDITORS_BLOCK_REPEAT_SYM_X, UIKeys.FORMS_EDITORS_BLOCK_REPEAT_SYM_Y, UIKeys.FORMS_EDITORS_BLOCK_REPEAT_SYM_Z};
    private static final Icon[] ICONS = {Icons.X, Icons.Y, Icons.Z};
    private static final int[] COLORS = {Colors.RED, Colors.GREEN, Colors.BLUE};

    private BlockRepeatTracks()
    {}

    /** Returns 0, 1 or 2 for the X, Y or Z repeat track of a block form, or -1 for any other sheet. */
    public static int axis(UIKeyframeSheet sheet)
    {
        if (sheet.property == null || sheet.isBoneTrack)
        {
            return -1;
        }

        String leaf = KeyframeTrackCatalog.leaf(sheet.id);

        for (int i = 0; i < TRACKS.length; i++)
        {
            if (TRACKS[i].equals(leaf))
            {
                Form form = FormUtils.getForm(sheet.property);

                return form instanceof BlockForm || form instanceof StructureForm ? i : -1;
            }
        }

        return -1;
    }

    /** Gives the sheet the title, icon and color of its axis inside the group. */
    public static void style(UIKeyframeSheet sheet, int axis)
    {
        sheet.title = TITLES[axis];
        sheet.color = COLORS[axis];
        sheet.icon(ICONS[axis]);
    }
}
