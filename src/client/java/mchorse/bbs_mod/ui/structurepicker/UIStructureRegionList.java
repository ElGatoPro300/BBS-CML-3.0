package mchorse.bbs_mod.ui.structurepicker;

import mchorse.bbs_mod.items.StructurePickerRegion;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.util.math.BlockPos;

import java.util.List;
import java.util.function.Consumer;

/** Lists the active structure picker regions with their dimensions and block count. */
public class UIStructureRegionList extends UIList<StructurePickerRegion>
{
    public UIStructureRegionList(Consumer<List<StructurePickerRegion>> callback)
    {
        super(callback);

        this.scroll.scrollItemSize = UIStringList.DEFAULT_HEIGHT;
    }

    @Override
    protected String elementToString(UIContext context, int i, StructurePickerRegion element)
    {
        BlockPos min = element.getMin();
        BlockPos max = element.getMax();
        int w = max.getX() - min.getX() + 1;
        int h = max.getY() - min.getY() + 1;
        int d = max.getZ() - min.getZ() + 1;
        String kind = (element.isBox() ? UIKeys.STRUCTURE_PICKER_MODE_CUBE : UIKeys.STRUCTURE_PICKER_MODE_BLOCK).get();

        return "#" + (i + 1) + " " + kind + " (" + w + "x" + h + "x" + d + ")";
    }

    @Override
    protected void renderElementPart(UIContext context, StructurePickerRegion element, int i, int x, int y, boolean hover, boolean selected)
    {
        int textWidth = this.area.w - 8;

        if (textWidth > 0)
        {
            context.batcher.clip(x, y, textWidth, this.scroll.scrollItemSize, context);
            context.batcher.textShadow(
                this.elementToString(context, i, element),
                x + 4,
                y + (this.scroll.scrollItemSize - context.batcher.getFont().getHeight()) / 2,
                hover ? Colors.HIGHLIGHT : Colors.WHITE
            );
            context.batcher.unclip(context);
        }
    }
}
