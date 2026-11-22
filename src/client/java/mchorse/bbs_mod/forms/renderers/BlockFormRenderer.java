package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.renderers.utils.VanillaMeshPass;
import mchorse.bbs_mod.ui.framework.UIContext;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;

public class BlockFormRenderer extends FormRenderer<BlockForm>
{
    public BlockFormRenderer(BlockForm form)
    {
        super(form);
    }

    @Override
    public void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        BlockState state = this.form.blockState.get();

        VanillaMeshPass.renderUI(
            context, x1, y1, x2, y2, this.form, this.form.color.get(),
            (matrices) -> matrices.translate(-0.5F, 0F, -0.5F),
            (matrices, consumers) -> MinecraftClient.getInstance().getBlockRenderManager()
                .renderBlockAsEntity(state, matrices, consumers, LightmapTextureManager.MAX_BLOCK_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV)
        );
    }

    @Override
    protected void render3D(FormRenderingContext context)
    {
        BlockState state = this.form.blockState.get();

        VanillaMeshPass.submit3D(
            context, this.form, this.form.color.get(),
            (stack) -> stack.translate(-0.5F, 0F, -0.5F),
            (drawStack) -> () -> SoftFlatDraw.eyeDistanceSq(drawStack, 0.5F, 0.5F, 0.5F),
            () -> this.setupTarget(context, BBSShaders.getPickerModelsProgram()),
            (stack, consumers, light, overlay) -> MinecraftClient.getInstance().getBlockRenderManager()
                .renderBlockAsEntity(state, stack, consumers, light, overlay)
        );
    }
}
