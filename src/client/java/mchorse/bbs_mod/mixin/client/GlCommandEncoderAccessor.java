package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gl.GlCommandEncoder;
import net.minecraft.client.gl.ShaderProgram;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.mojang.blaze3d.pipeline.RenderPipeline;

@Mixin(GlCommandEncoder.class)
public interface GlCommandEncoderAccessor
{
    @Accessor("currentProgram")
    void bbs$setCurrentProgram(ShaderProgram program);

    @Accessor("currentPipeline")
    void bbs$setCurrentPipeline(RenderPipeline pipeline);
}
