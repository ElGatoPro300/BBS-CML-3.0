package mchorse.bbs_mod.ui.framework.elements.input;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.utils.colors.Colors;

/** Shared axis controls. Values and edit transactions belong to the caller. */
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

        /* The title is exactly as tall as its text and sits the usual gap above the field, like any other labelled control */
        int labelHeight = Batcher2D.getDefaultTextRenderer().getHeight();

        this.row(UIConstants.MARGIN).height(labelHeight + UIConstants.MARGIN + UIConstants.CONTROL_HEIGHT);

        for (int i = 0; i < fields.length; i++)
        {
            fields[i].textbox.setColor(colors[i]);

            if (fields[i].tooltip == null)
            {
                fields[i].tooltip(labels[i]);
            }
            this.add(UI.column(UIConstants.MARGIN, UI.label(labels[i], labelHeight, colors[i]).labelAnchor(0.5F, 0F).tooltip(labels[i]), fields[i]));
        }
    }
}
