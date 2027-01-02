package mchorse.bbs_mod.mixin.client.iris;

import net.irisshaders.iris.opengl.GlShaderBindings;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import it.unimi.dsi.fastutil.objects.Object2IntMap;

@Mixin(GlShaderBindings.class)
public interface GlShaderBindingsAccessor
{
    @Accessor(value = "bindings", remap = false)
    Object2IntMap<String> bbs$bindings();
}
