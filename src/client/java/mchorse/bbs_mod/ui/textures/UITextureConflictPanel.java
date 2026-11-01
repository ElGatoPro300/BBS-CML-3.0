package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;

import java.util.function.BiConsumer;

/** A conflict decision is collected before a worker modifies any destination. */
public final class UITextureConflictPanel extends UIOverlayPanel
{
    private final BiConsumer<TextureBrowserTransfers.Conflict, Boolean> decision;
    private final UIToggle applyAll;
    private boolean answered;

    public UITextureConflictPanel(String path, BiConsumer<TextureBrowserTransfers.Conflict, Boolean> decision)
    {
        super(UIKeys.TEXTURES_BROWSER_CONFLICT);
        this.decision = decision;
        this.applyAll = new UIToggle(UIKeys.TEXTURES_BROWSER_APPLY_ALL, b -> {});
        UIElement buttons = UI.row(4,
            new UIButton(UIKeys.TEXTURES_BROWSER_REPLACE, b -> this.choose(TextureBrowserTransfers.Conflict.REPLACE)),
            new UIButton(UIKeys.TEXTURES_BROWSER_SKIP, b -> this.choose(TextureBrowserTransfers.Conflict.SKIP)),
            new UIButton(UIKeys.TEXTURES_BROWSER_KEEP_BOTH, b -> this.choose(TextureBrowserTransfers.Conflict.KEEP_BOTH)));
        buttons.h(24);
        UIElement body = UI.column(8, 8, UI.label(UIKeys.TEXTURES_BROWSER_CONFLICT_PATH.format(path)), this.applyAll, buttons);
        body.full(this.content);
        this.content.add(body);
    }

    private void choose(TextureBrowserTransfers.Conflict conflict)
    {
        this.answered = true;
        this.close();
        this.decision.accept(conflict, this.applyAll.getValue());
    }

    @Override
    public void close()
    {
        if (!this.answered)
        {
            this.answered = true;
            this.decision.accept( TextureBrowserTransfers.Conflict.CANCEL, false);
        }

        super.close();
    }
}
