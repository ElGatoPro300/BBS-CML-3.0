package mchorse.bbs_mod.ui.forms.editors.panels;

import mchorse.bbs_mod.forms.structure.StructureParts;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Lets the person choose which blocks of a structure are separated. All of them are picked at first. */
public class UIStructurePartsOverlayPanel extends UIOverlayPanel
{
    private final Map<String, StructureParts.Moving> blocks = new LinkedHashMap<>();
    private final UISearchList<String> list;
    private final Consumer<List<StructureParts.Moving>> callback;

    public UIStructurePartsOverlayPanel(List<StructureParts.Moving> blocks, Consumer<List<StructureParts.Moving>> callback)
    {
        super(UIKeys.FORMS_EDITORS_STRUCTURE_SEPARATE);

        this.resizable(220, 180);

        for (StructureParts.Moving block : blocks)
        {
            this.blocks.put(block.getName() + " (" + block.pos().toShortString() + ")", block);
        }

        UIButton separate = new UIButton(UIKeys.FORMS_EDITORS_STRUCTURE_SEPARATE, (b) -> this.confirm());

        this.callback = callback;
        this.list = new UISearchList<>(new UIStringList(null));
        this.list.list.multi();
        this.list.list.add(this.blocks.keySet());
        this.list.list.sort();
        this.list.list.selectAll();
        this.list.relative(this.content).xy(6, 6).w(1F, -12).h(1F, -36);
        separate.relative(this.content).x(6).y(1F, -26).w(1F, -12).h(20);
        this.content.add(this.list, separate);
    }

    @Override
    public void confirm()
    {
        List<StructureParts.Moving> picked = this.list.list.getCurrent().stream().map(this.blocks::get).toList();

        this.close();

        if (!picked.isEmpty())
        {
            this.callback.accept(picked);
        }
    }
}
