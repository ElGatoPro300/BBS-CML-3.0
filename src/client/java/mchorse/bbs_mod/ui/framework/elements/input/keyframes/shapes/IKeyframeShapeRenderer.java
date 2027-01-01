package mchorse.bbs_mod.ui.framework.elements.input.keyframes.shapes;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.platform.GuiFill;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.icons.Icon;

public interface IKeyframeShapeRenderer
{
    public IKey getLabel();

    public Icon getIcon();

    public void renderKeyframe(UIContext uiContext, GuiFill fill, int x, int y, int offset, int c);

    public default void renderKeyframeBackground(UIContext uiContext, GuiFill fill, int x, int y, int offset, int c)
    {}
}
