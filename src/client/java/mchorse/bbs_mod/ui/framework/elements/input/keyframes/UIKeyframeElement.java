package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.l10n.keys.IKey;

public abstract class UIKeyframeElement
{
    public IKey title;
    public int color;
    public boolean separator;
    /** A track under another one (the tracks of a modifier under its row): its label is drawn with a softer bar and gradient than the row it hangs from. */
    public boolean child;
    
    public UIKeyframeElement(IKey title, int color)
    {
        this.title = title;
        this.color = color;
    }
}
