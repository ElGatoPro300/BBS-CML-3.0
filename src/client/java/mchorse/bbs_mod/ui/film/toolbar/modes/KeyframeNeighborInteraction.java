package mchorse.bbs_mod.ui.film.toolbar.modes;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

/** With nothing selected, picks where to look for the previous or next keyframe. */
class KeyframeNeighborInteraction extends KeyframeInteraction
{
    private final int direction;

    KeyframeNeighborInteraction(UIKeyframes keyframes, IKey hint, int direction)
    {
        super(keyframes, hint, null);

        this.direction = direction;
    }

    @Override
    public void renderPreview(UIContext context)
    {
        UIKeyframeSheet sheet = this.actions.getSheetAt(context.mouseY);
        Keyframe keyframe = this.getNeighbor(context, sheet);

        if (keyframe != null)
        {
            this.actions.renderPreview(context, sheet, keyframe.getTick(), Colors.YELLOW);
        }
    }

    @Override
    public boolean confirm(UIContext context)
    {
        Keyframe keyframe = this.getNeighbor(context, this.actions.getSheetAt(context.mouseY));

        if (keyframe == null)
        {
            return false;
        }

        this.actions.selectOnly(keyframe);

        return true;
    }

    private Keyframe getNeighbor(UIContext context, UIKeyframeSheet sheet)
    {
        return this.actions.findNeighbor(sheet, (float) this.keyframes.fromGraphX(context.mouseX), this.direction);
    }
}
