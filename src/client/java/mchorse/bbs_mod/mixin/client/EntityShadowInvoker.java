package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(EntityRenderer.class)
public interface EntityShadowInvoker
{
    @Invoker("getShadowRadius")
    public float bbs$getShadowRadius(EntityRenderState state);
}
