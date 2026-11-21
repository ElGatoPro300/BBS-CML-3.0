package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LevelExtractor.class)
public interface PovOverlayCaptureInvoker
{
    @Invoker("getViewBlockingState")
    static BlockState bbs$getInWallBlockState(LocalPlayer player, Frustum frustum)
    {
        throw new AssertionError();
    }
}
