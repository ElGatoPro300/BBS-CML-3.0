package mchorse.bbs_mod.mixin.client;

import net.minecraft.block.BlockState;
import net.minecraft.client.gui.hud.InGameOverlayRenderer;
import net.minecraft.entity.player.PlayerEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(InGameOverlayRenderer.class)
public interface PovOverlayCaptureInvoker
{
    @Invoker("getInWallBlockState")
    static BlockState bbs$getPovInWallBlock(PlayerEntity player)
    {
        throw new AssertionError();
    }
}
