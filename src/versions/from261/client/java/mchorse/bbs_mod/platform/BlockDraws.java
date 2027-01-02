package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.client.renderer.LightTexture;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.ArrayList;
import java.util.List;

/** Draws a block by itself, out of the world. */
public final class BlockDraws
{
    /** The seed the game draws a block with when it has no place in the world. */
    private static final long SEED = 42L;

    private BlockDraws()
    {}

    /** Every face of its model, whole lit, in the buffer. */
    public static void record(BlockState state, VertexConsumer buffer)
    {
        BlockStateModel model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state);
        List<BlockStateModelPart> parts = new ArrayList<>();
        QuadInstance instance = new QuadInstance();
        PoseStack.Pose pose = new PoseStack().last();

        instance.setLightCoords(LightTexture.FULL_BRIGHT);
        instance.setOverlayCoords(OverlayTexture.NO_OVERLAY);
        instance.setColor(0xFFFFFFFF);
        model.collectParts(RandomSource.create(SEED), parts);

        for (BlockStateModelPart part : parts)
        {
            for (Direction direction : Direction.values())
            {
                record(part.getQuads(direction), pose, instance, buffer);
            }

            record(part.getQuads(null), pose, instance, buffer);
        }
    }

    private static void record(List<BakedQuad> quads, PoseStack.Pose pose, QuadInstance instance, VertexConsumer buffer)
    {
        for (BakedQuad quad : quads)
        {
            buffer.putBakedQuad(pose, quad, instance);
        }
    }
}
