package mchorse.bbs_mod.ui.framework.elements.overlay;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.utils.UI;

import java.util.function.Consumer;

/** Confirmation overlay shown when intercepting an OS window close request. */
public class UIWindowCloseConfirmOverlayPanel extends UIMessageOverlayPanel
{
    public UIButton confirm;
    public UIButton cancel;
    public UIElement bar;

    private final Consumer<Boolean> callback;
    private boolean result;
    private boolean callbackInvoked;

    public UIWindowCloseConfirmOverlayPanel(IKey title, IKey message, IKey confirmLabel, Consumer<Boolean> callback)
    {
        super(title, message);

        this.callback = callback;
        this.message.w(1F, -24);

        this.cancel = new UIButton(UIKeys.GENERAL_CANCEL, (b) -> this.close());
        this.confirm = new UIButton(confirmLabel, (b) -> this.confirm());
        this.bar = UI.row(this.cancel, this.confirm);

        this.bar.relative(this.content).x(6).y(1F, -6).w(1F, -12).h(20).anchor(0F, 1F);
        this.content.add(this.bar);
    }

    @Override
    public void confirm()
    {
        this.result = true;

        this.invokeCallback();
        this.close();
    }

    @Override
    public void onClose()
    {
        super.onClose();

        this.invokeCallback();
    }

    private void invokeCallback()
    {
        if (this.callbackInvoked)
        {
            return;
        }

        this.callbackInvoked = true;

        if (this.callback != null)
        {
            this.callback.accept(this.result);
        }
    }
}
