package mchorse.bbs_mod.ui.dashboard.textures;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.ui.utils.keys.KeyAction;

public class UITextureManagerPanel extends UIDashboardPanel
{
    public UITexturePicker picker;
    private int pendingControlExit = -1;

    public UITextureManagerPanel(UIDashboard dashboard)
    {
        super(dashboard);

        this.picker = new UITexturePicker(null)
        {
            @Override
            protected IUIElement childrenKeyPressed(UIContext context)
            {
                return UITextureManagerPanel.this.handleControlExit(context) ? this : super.childrenKeyPressed(context);
            }

            @Override
            protected IUIElement childrenMouseClicked(UIContext context)
            {
                UITextureManagerPanel.this.pendingControlExit = -1;

                return super.childrenMouseClicked(context);
            }

            @Override
            protected IUIElement childrenMouseScrolled(UIContext context)
            {
                UITextureManagerPanel.this.pendingControlExit = -1;

                return super.childrenMouseScrolled(context);
            }
        }.cantBeClosed().noMulti();
        this.picker.full(this);
        this.picker.fill(null);

        this.add(this.picker);
    }

    public Link getLink()
    {
        return this.picker.current;
    }

    @Override
    public void disappear()
    {
        this.pendingControlExit = -1;
    }

    private boolean handleControlExit(UIContext context)
    {
        int key = context.getKeyCode();
        boolean control = key == InputCodes.KEY_LEFT_CONTROL || key == InputCodes.KEY_RIGHT_CONTROL;

        if (context.getKeyAction() == KeyAction.PRESSED)
        {
            this.pendingControlExit = control ? key : -1;
        }
        else if (context.getKeyAction() == KeyAction.RELEASED && key == this.pendingControlExit)
        {
            this.pendingControlExit = -1;
            this.dashboard.closeThisMenu();

            return true;
        }

        return false;
    }
}
