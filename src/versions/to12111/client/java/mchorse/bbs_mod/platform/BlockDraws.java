package mchorse.bbs_mod.platform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.state.BlockState;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** Draws a block by itself, out of the world. */
public final class BlockDraws
{
    private BlockDraws()
    {}

    /** Every face of its model, whole lit, in the buffer. */
    public static void record(BlockState state, VertexConsumer buffer)
    {
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, new PoseStack(), (layer) -> buffer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
    }
}
