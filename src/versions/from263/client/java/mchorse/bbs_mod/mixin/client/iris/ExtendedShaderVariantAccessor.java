package mchorse.bbs_mod.mixin.client.iris;

import net.irisshaders.iris.pipeline.programs.ExtendedShader;
import net.irisshaders.iris.pipeline.transform.ShaderResourceLayout;
import net.irisshaders.iris.samplers.ProgramSamplers;
import net.irisshaders.iris.uniforms.buffer.DrawUniforms;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ExtendedShader.Variant.class)
public interface ExtendedShaderVariantAccessor
{
    @Accessor(value = "uniforms", remap = false)
    DrawUniforms bbs$uniforms();

    @Accessor(value = "samplers", remap = false)
    ProgramSamplers bbs$samplers();

    @Accessor(value = "layout", remap = false)
    ShaderResourceLayout bbs$layout();
}
