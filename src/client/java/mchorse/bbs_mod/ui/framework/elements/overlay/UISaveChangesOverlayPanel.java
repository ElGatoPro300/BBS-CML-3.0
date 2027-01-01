package mchorse.bbs_mod.ui.framework.elements.overlay;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;

/** Asks what to do with the changes of something that is going to be closed. Escape and the button of the window cancel. */
public final class UISaveChangesOverlayPanel extends UIMessageOverlayPanel
{
    private Runnable action;

    /** @param name what has the changes, as the user knows it: a file, usually */
    public static void open(UIContext context, String name, Runnable save, Runnable discard, Runnable cancel)
    {
        UIOverlay.addOverlay(context, new UISaveChangesOverlayPanel(name, save, discard, cancel), 360, 220);
    }

    private UISaveChangesOverlayPanel(String name, Runnable save, Runnable discard, Runnable cancel)
    {
        super(UIKeys.GENERAL_SAVE, UIKeys.TEXTURES_UNSAVED.format(name));

        this.action = cancel;

        UIButton[] buttons = {
            new UIButton(UIKeys.GENERAL_SAVE, (b) -> this.choose(save)),
            new UIButton(UIKeys.TEXTURES_DISCARD, (b) -> this.choose(discard)),
            new UIButton(UIKeys.GENERAL_CANCEL, (b) -> this.close())
        };

        for (int i = 0; i < buttons.length; i++)
        {
            buttons[i].relative(this.content).x(0.5F, -120).y(1F, -82 + i * 26).wh(240, 20);
            this.content.add(buttons[i]);
        }
    }

    private void choose(Runnable action)
    {
        this.action = action;
        this.close();
    }

    @Override
    public void onClose()
    {
        super.onClose();
        this.action.run();
    }
}
