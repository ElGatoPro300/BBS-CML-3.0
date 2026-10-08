package mchorse.bbs_mod.ui.framework.elements.input;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.utils.colors.Colors;

/** Shared, wrapping axis controls. Values and edit transactions belong to the caller. */
public final class UITransformRow extends UIElement
{
    public UITransformRow(UITrackpad... fields)
    {
        this(new IKey[] {UIKeys.GENERAL_X, UIKeys.GENERAL_Y, UIKeys.GENERAL_Z}, fields);
    }

    public UITransformRow(IKey[] labels, UITrackpad... fields)
    {
        int[] colors = {Colors.RED, Colors.GREEN, Colors.BLUE};

        if (fields.length > labels.length || fields.length > colors.length)
        {
            throw new IllegalArgumentException("A transform row supports up to three labelled axes");
        }

        this.row(UIConstants.MARGIN).responsive().height(UIConstants.CONTROL_HEIGHT + 14);

        for (int i = 0; i < fields.length; i++)
        {
            fields[i].textbox.setColor(colors[i]);

            if (fields[i].tooltip == null)
            {
                fields[i].tooltip(labels[i]);
            }
            this.add(UI.column(2, UI.label(labels[i], 12, colors[i]).labelAnchor(0.5F, 0F).tooltip(labels[i]), fields[i]));
        }
    }
}
