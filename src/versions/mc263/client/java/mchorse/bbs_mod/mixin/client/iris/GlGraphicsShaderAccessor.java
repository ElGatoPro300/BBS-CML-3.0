package mchorse.bbs_mod.mixin.client.iris;

import net.irisshaders.iris.opengl.GlGraphicsShader;
import net.irisshaders.iris.opengl.GlShaderBindings;
import net.irisshaders.iris.samplers.ProgramSamplers;
import net.irisshaders.iris.uniforms.buffer.DrawUniforms;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GlGraphicsShader.class)
public interface GlGraphicsShaderAccessor
{
    @Accessor(value = "shader", remap = false)
    GlShaderBindings bbs$shader();

    @Accessor(value = "resources", remap = false)
    ProgramSamplers bbs$resources();

    @Accessor(value = "uniforms", remap = false)
    DrawUniforms bbs$uniforms();
}
