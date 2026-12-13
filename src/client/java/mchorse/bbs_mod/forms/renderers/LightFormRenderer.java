package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.LightForm;
import mchorse.bbs_mod.ui.framework.UIContext;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.BlockStateComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.Map;

/** The form has no geometry: the form picker shows the light item at the level, and nothing is drawn in the world. */
public class LightFormRenderer extends FormRenderer<LightForm>
{
    private final ItemStack stack = new ItemStack(Registries.ITEM.get(Identifier.of("minecraft", "light")));

    public LightFormRenderer(LightForm form)
    {
        super(form);
    }

    @Override
    protected void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        context.batcher.getContext().draw();

        ItemStack stack = this.stack.copy();

        if (stack.isEmpty())
        {
            return;
        }

        stack.set(DataComponentTypes.BLOCK_STATE, new BlockStateComponent(Map.of("level", Integer.toString(Math.max(0, Math.min(15, this.form.level.get()))))));

        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        MatrixStack matrices = context.batcher.getContext().getMatrices();
        float cellW = x2 - x1;
        float cellH = y2 - y1;
        float scale = Math.min(cellW, cellH) / 16F * 0.8F * this.form.uiScale.get();

        matrices.push();
        matrices.translate(x1 + cellW / 2F, y1 + cellH / 2F, 0F);
        matrices.scale(scale, scale, 1F);

        consumers.setUI(true);
        context.batcher.getContext().drawItem(stack, -8, -8);
        context.batcher.getContext().drawStackOverlay(context.batcher.getFont().getRenderer(), stack, -8, -8);
        consumers.setUI(false);
        matrices.pop();
    }

    @Override
    protected void render3D(FormRenderingContext context)
    {}
}
