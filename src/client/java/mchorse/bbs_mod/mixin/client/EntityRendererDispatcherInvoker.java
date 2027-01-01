package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.level.LevelReader;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import com.mojang.blaze3d.vertex.PoseStack;

@Mixin(EntityRenderDispatcher.class)
public interface EntityRendererDispatcherInvoker
{
    @Accessor("shouldRenderShadow")
    boolean bbs$getRenderShadows();

    @Invoker("renderShadow")
    public static void bbs$renderShadow(PoseStack matrices, MultiBufferSource vertexConsumers, EntityRenderState state, float opacity, float tickDelta, LevelReader world, float radius)
    {}
}
