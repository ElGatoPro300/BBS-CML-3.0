package mchorse.bbs_mod.ui.framework.elements.input.keyframes.shapes;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.platform.GuiFill;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

public class TriangleKeyframeShapeRenderer implements IKeyframeShapeRenderer
{
    @Override
    public IKey getLabel()
    {
        return UIKeys.KEYFRAMES_SHAPES_TRIANGLE;
    }

    @Override
    public Icon getIcon() {
        return Icons.TRIANGLE;
    }

    @Override
    public void renderKeyframe(UIContext uiContext, GuiFill fill, int x, int y, int offset, int c)
    {
        float fOffset = offset * 1.75F;

        fill.corner(x, y - fOffset, c);
        fill.corner(x - fOffset, y + fOffset, c);
        fill.corner(x + fOffset, y + fOffset, c);
        fill.corner(x + fOffset, y + fOffset, c);
    }
}
