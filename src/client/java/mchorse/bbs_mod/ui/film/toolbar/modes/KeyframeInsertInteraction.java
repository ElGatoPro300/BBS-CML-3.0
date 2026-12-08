package mchorse.bbs_mod.ui.film.toolbar.modes;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.colors.Colors;

/** Inserts a keyframe on the track under the pointer. */
class KeyframeInsertInteraction extends KeyframeInteraction
{
    KeyframeInsertInteraction(UIKeyframes keyframes, IKey hint, Float tick)
    {
        super(keyframes, hint, tick);
    }

    @Override
    public void renderPreview(UIContext context)
    {
        UIKeyframeSheet sheet = this.actions.getSheetAt(context.mouseY);

        if (sheet != null)
        {
            this.actions.renderPreview(context, sheet, this.getTick(context), Colors.WHITE);
        }
    }

    @Override
    public boolean confirm(UIContext context)
    {
        UIKeyframeSheet sheet = this.actions.getSheetAt(context.mouseY);

        if (sheet == null)
        {
            return false;
        }

        this.actions.insert(sheet, this.getTick(context));

        return true;
    }
}
