package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.LightForm;
import mchorse.bbs_mod.platform.GameRegistries;
import mchorse.bbs_mod.platform.GuiMatrices;
import mchorse.bbs_mod.platform.Ids;
import mchorse.bbs_mod.platform.Stacks;
import mchorse.bbs_mod.ui.framework.UIContext;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

/** The form has no geometry: the form picker shows the light item at the level, and nothing is drawn in the world. */
public class LightFormRenderer extends FormRenderer<LightForm>
{
    private final ItemStack stack = new ItemStack(GameRegistries.value(BuiltInRegistries.ITEM, Ids.of("minecraft", "light")));

    public LightFormRenderer(LightForm form)
    {
        super(form);
    }

    @Override
    protected void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        context.batcher.getContext().flush();

        ItemStack stack = this.stack.copy();

        if (stack.isEmpty())
        {
            return;
        }

        Stacks.setBlockProperty(stack, "level", Integer.toString(Math.max(0, Math.min(15, this.form.level.get()))));

        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        GuiGraphicsExtractor graphics = context.batcher.getContext();
        float cellW = x2 - x1;
        float cellH = y2 - y1;
        float scale = Math.min(cellW, cellH) / 16F * 0.8F * this.form.uiScale.get();

        GuiMatrices.push(graphics);
        GuiMatrices.translate(graphics, x1 + cellW / 2F, y1 + cellH / 2F);
        GuiMatrices.scale(graphics, scale, scale);

        consumers.setUI(true);
        context.batcher.getContext().item(stack, -8, -8);
        context.batcher.getContext().itemDecorations(context.batcher.getFont().getRenderer(), stack, -8, -8);
        consumers.setUI(false);
        GuiMatrices.pop(graphics);
    }

    @Override
    protected void render3D(FormRenderingContext context)
    {}
}
