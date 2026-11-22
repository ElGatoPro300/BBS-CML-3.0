package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.forms.forms.ItemForm;
import mchorse.bbs_mod.forms.renderers.utils.VanillaMeshPass;
import mchorse.bbs_mod.ui.framework.UIContext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

public class ItemFormRenderer extends FormRenderer<ItemForm>
{
    public ItemFormRenderer(ItemForm form)
    {
        super(form);
    }

    @Override
    public void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        ItemStack stack = this.form.stack.get();
        ModelTransformationMode mode = this.form.modelTransform.get();

        VanillaMeshPass.renderUI(
            context, x1, y1, x2, y2, this.form, this.form.color.get(),
            (matrices) -> matrices.translate(0F, 0.8F, 0F),
            (matrices, consumers) -> MinecraftClient.getInstance().getItemRenderer()
                .renderItem(stack, mode, LightmapTextureManager.MAX_BLOCK_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV, matrices, consumers, MinecraftClient.getInstance().world, 0)
        );
    }

    @Override
    protected void render3D(FormRenderingContext context)
    {
        this.renderHeldItem(context, false);
    }

    /** Draws item geometry in an explicitly placed hand scene, including native mesh picking. */
    public void renderHeldItem(FormRenderingContext context, boolean leftHanded)
    {
        ItemStack itemStack = this.form.stack.get();
        ModelTransformationMode mode = this.form.modelTransform.get();
        World world = context.entity.getWorld();

        /* An item is never tinted by the hurt overlay of the entity carrying it */
        VanillaMeshPass.submit3D(
            context, this.form, this.form.color.get(),
            null,
            (drawStack) -> () -> SoftFlatDraw.eyeDistanceSq(drawStack),
            () -> this.setupTarget(context, BBSShaders.getPickerModelsProgram()),
            (matrices, consumers, light, overlay) -> MinecraftClient.getInstance().getItemRenderer()
                .renderItem(null, itemStack, mode, leftHanded, matrices, consumers, world, light, overlay, 0)
        );
    }
}
