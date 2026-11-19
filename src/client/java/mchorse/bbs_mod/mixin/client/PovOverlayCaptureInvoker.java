package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ScreenEffectRenderer.class)
public interface PovOverlayCaptureInvoker
{
    @Invoker("getViewBlockingState")
    static BlockState bbs$getInWallBlockState(Player player)
    {
        throw new AssertionError();
    }
}
