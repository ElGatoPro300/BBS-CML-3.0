package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.culling.Frustum;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LevelRenderer.class)
public interface LevelRendererCullInvoker
{
    @Invoker("cullTerrain")
    void bbs$cullTerrain(Camera camera, Frustum frustum, boolean spectator);
}
