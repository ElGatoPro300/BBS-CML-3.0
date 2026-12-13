package mchorse.bbs_mod.ui.items;

import mchorse.bbs_mod.client.BlockPickerClient;
import mchorse.bbs_mod.items.BlockPickerMode;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.utils.colors.Colors;

/** Picks what the block picker does with a block: make a model block of it, or import it to the open film. */
public class UIBlockPickerModeOverlayPanel extends UIOverlayPanel
{
    private final UIButton modelBlock;
    private final UIButton importFilm;

    public UIBlockPickerModeOverlayPanel()
    {
        super(UIKeys.BLOCK_PICKER_MODE_TITLE);

        this.modelBlock = new UIButton(UIKeys.BLOCK_PICKER_MODE_MODEL_BLOCK, (b) -> this.select(BlockPickerMode.MODEL_BLOCK));
        this.importFilm = new UIButton(UIKeys.BLOCK_PICKER_MODE_IMPORT_FILM, (b) -> this.select(BlockPickerMode.IMPORT_TO_FILM));

        this.modelBlock.relative(this.content).y(8).w(1F, -16).h(20);
        this.importFilm.relative(this.content).y(36).w(1F, -16).h(20);
        this.content.add(this.modelBlock, this.importFilm);
        this.updateSelection();
    }

    private void select(BlockPickerMode mode)
    {
        BlockPickerClient.setMode(mode);
        this.updateSelection();
    }

    private void updateSelection()
    {
        BlockPickerMode mode = BlockPickerClient.getMode();

        this.modelBlock.color(mode == BlockPickerMode.MODEL_BLOCK ? Colors.ACTIVE : Colors.GRAY);
        this.importFilm.color(mode == BlockPickerMode.IMPORT_TO_FILM ? Colors.ACTIVE : Colors.GRAY);
    }
}
