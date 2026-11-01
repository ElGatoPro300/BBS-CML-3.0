package mchorse.bbs_mod.ui.dashboard.textures;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageOverlayPanel;

/** Closing with Escape or the window button cancels the requested document close. */
public final class UITextureCloseOverlayPanel extends UIMessageOverlayPanel
{
    private Runnable action = () -> {};

    public UITextureCloseOverlayPanel(UITextureEditor editor, Runnable onCloseDocument)
    {
        this(editor, onCloseDocument, () -> {});
    }

    public UITextureCloseOverlayPanel(UITextureEditor editor, Runnable onCloseDocument, Runnable onCancel)
    {
        super(UIKeys.GENERAL_SAVE, UIKeys.TEXTURES_UNSAVED.format(editor.getTexture().toString()));
        this.action = onCancel;

        UIButton save = new UIButton(UIKeys.GENERAL_SAVE, (button) ->
            this.choose(() -> editor.saveCurrentTexture(onCloseDocument)));
        UIButton discard = new UIButton(UIKeys.TEXTURES_DISCARD, (button) -> this.choose(onCloseDocument));
        UIButton cancel = new UIButton(UIKeys.GENERAL_CANCEL, (button) -> this.close());

        save.relative(this.content).x(0.5F, -120).y(1F, -82).wh(240, 20);
        discard.relative(this.content).x(0.5F, -120).y(1F, -56).wh(240, 20);
        cancel.relative(this.content).x(0.5F, -120).y(1F, -30).wh(240, 20);
        this.content.add(save, discard, cancel);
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
