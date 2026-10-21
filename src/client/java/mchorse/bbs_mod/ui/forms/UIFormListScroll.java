package mchorse.bbs_mod.ui.forms;

import mchorse.bbs_mod.ui.framework.elements.UIScrollView;

/** Completes a layout pass before honoring category height changes raised during it. */
public class UIFormListScroll extends UIScrollView
{
    private boolean resizing;
    private boolean resizeRequested;

    @Override
    public void resize()
    {
        if (this.resizing)
        {
            this.resizeRequested = true;

            return;
        }

        this.resizing = true;

        try
        {
            do
            {
                this.resizeRequested = false;
                super.resize();
            }
            while (this.resizeRequested);
        }
        finally
        {
            this.resizing = false;
        }
    }
}
