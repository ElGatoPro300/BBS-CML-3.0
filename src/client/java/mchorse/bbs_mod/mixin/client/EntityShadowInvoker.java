package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.renderer.entity.EntityRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The game of 1.20.4 keeps the radius of the shadow of a renderer in a field, not in a method. */
@Mixin(EntityRenderer.class)
public interface EntityShadowInvoker
{
    @Accessor("shadowRadius")
    public float bbs$getShadowRadius();
}
