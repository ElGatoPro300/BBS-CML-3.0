package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.forms.UIForm;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIBlockStateEditor;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.world.level.block.state.BlockState;

public class UIBlockFormPanel extends UIFormPanel<BlockForm>
{
    public UIColor color;
    public UIBlockStateEditor stateEditor;

    public UISection colorSection;
    public UISection blockSection;

    public UIBlockFormPanel(UIForm editor)
    {
        super(editor);

        this.color = new UIColor((c) -> this.form.color.set(Color.rgba(c))).withAlpha();
        this.stateEditor = new UIBlockStateEditor((blockState) -> this.form.blockState.set(blockState));

        this.colorSection = new UISection(UIKeys.FORMS_EDITORS_MODEL_COLORS, this.color);
        this.blockSection = new UISection(UIKeys.FORMS_EDITORS_BLOCK_TITLE, this.stateEditor);

        this.options.add(
            this.colorSection,
            this.blockSection.marginTop(4)
        );
    }

    @Override
    public void startEdit(BlockForm form)
    {
        super.startEdit(form);

        BlockState blockState = this.form.blockState.get();

        this.color.setColor(form.color.get().getARGBColor());
        this.stateEditor.setBlockState(blockState);
    }
}
