package mchorse.bbs_mod.ui.model_blocks;

import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.Consumer;

public class UIModelBlockEntityList extends UIList<ModelBlockEntity>
{
    public UIModelBlockEntityList(Consumer<List<ModelBlockEntity>> callback)
    {
        super(callback);

        this.scroll.scrollItemSize = UIStringList.DEFAULT_HEIGHT;
    }

    @Override
    protected void renderElementPart(UIContext context, ModelBlockEntity element, int i, int x, int y, boolean hover, boolean selected)
    {
        Form form = element.getProperties().getForm();
        int textWidth = this.area.w - (form != null ? 44 : 8);

        if (textWidth > 0)
        {
            context.batcher.clip(x, y, textWidth, this.scroll.scrollItemSize, context);
            context.batcher.textShadow(this.elementToString(context, i, element), x + 4, y + (this.scroll.scrollItemSize - context.batcher.getFont().getHeight()) / 2, hover ? Colors.HIGHLIGHT : Colors.WHITE);
            context.batcher.unclip(context);
        }

        if (form != null)
        {
            int fx = x + this.area.w - 40;

            context.batcher.clip(fx, y, 40, this.scroll.scrollItemSize, context);
            FormUtilsClient.renderUI(form, context, fx, y - 10, fx + 40, y + 30);
            context.batcher.unclip(context);
        }
    }

    @Override
    protected String elementToString(UIContext context, int i, ModelBlockEntity element)
    {
        return element.getName();
    }
}
