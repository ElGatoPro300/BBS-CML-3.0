package mchorse.bbs_mod.forms.renderers.block;

import mchorse.bbs_mod.forms.structure.BakedStructure;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.ArrayList;
import java.util.List;

/** Adapts block forms to the material-aware block and fluid tessellators. */
public final class BlockMeshAdapter
{
    private final ModelBlockRenderer culled = new ModelBlockRenderer(true, true, Minecraft.getInstance().getBlockColors());
    private final ModelBlockRenderer unculled = new ModelBlockRenderer(true, false, Minecraft.getInstance().getBlockColors());

    public BlockStateModel getModel(BlockState state)
    {
        return Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state);
    }

    public FluidModel getFluidModel(FluidState state)
    {
        return Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(state);
    }

    public static List<BlockStateModelPart> parts(BlockStateModel model, RandomSource random)
    {
        List<BlockStateModelPart> parts = new ArrayList<>();
        if (model != null)
        {
            model.collectParts(random, parts);
        }
        return parts;
    }

    public RenderType layer(BlockState state)
    {
        for (BlockStateModelPart part : parts(this.getModel(state), RandomSource.create(42L)))
        {
            for (Direction direction : Direction.values())
            {
                for (BakedQuad quad : part.getQuads(direction))
                {
                    return BakedStructure.getEntityLayer(quad.materialInfo().layer());
                }
            }
            for (BakedQuad quad : part.getQuads(null))
            {
                return BakedStructure.getEntityLayer(quad.materialInfo().layer());
            }
        }
        return BakedStructure.getEntityLayer(ChunkSectionLayer.SOLID);
    }

    public void render(BlockAndTintGetter view, BlockState state, BlockPos pos, PoseStack stack, VertexConsumer consumer, boolean cull, int overlay)
    {
        BlockStateModel model = this.getModel(state);
        if (model == null)
        {
            return;
        }
        ModelBlockRenderer renderer = cull ? this.culled : this.unculled;
        renderer.tesselateBlock((x, y, z, quad, instance) ->
        {
            instance.setOverlayCoords(overlay);
            consumer.putBakedQuad(stack.last(), quad, instance);
        }, 0F, 0F, 0F, view, pos, state, model, state.getSeed(pos));
    }

    public static void putFluidQuad(
        PoseStack stack,
        VertexConsumer consumer,
        float x,
        float y,
        float z,
        BakedQuad quad,
        int color,
        int shade,
        int light
    )
    {
        QuadInstance instance = new QuadInstance();

        instance.setColor(color);
        instance.setBrightness((short) (shade & 0xFF));
        instance.setLightCoords(light);
        instance.setOverlayCoords(OverlayTexture.NO_OVERLAY);

        stack.pushPose();
        stack.translate(x, y, z);
        consumer.putBakedQuad(stack.last(), quad, instance);
        stack.popPose();
    }

    public void renderFluid(BlockPos pos, BlockAndTintGetter view, VertexConsumer consumer, BlockState state, FluidState fluid)
    {
        FluidRenderer renderer = new FluidRenderer(Minecraft.getInstance().getModelManager().getFluidStateModelSet());
        PoseStack stack = new PoseStack();

        renderer.tesselate(view, pos, (layer, x, y, z, quad, color, shade, light) ->
            putFluidQuad(stack, consumer, x, y, z, quad, color, shade, light), state, fluid);
    }

    public void renderDamage(BlockState state, BlockPos pos, BlockAndTintGetter view, PoseStack stack, VertexConsumer consumer)
    {
        this.render(view, state, pos, stack, consumer, false, 0);
    }
}
