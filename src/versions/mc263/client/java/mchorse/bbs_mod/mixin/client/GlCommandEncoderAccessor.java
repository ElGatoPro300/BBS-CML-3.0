package mchorse.bbs_mod.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.mojang.blaze3d.opengl.GlCommandEncoder;
import com.mojang.blaze3d.opengl.GlProgram;
import com.mojang.blaze3d.opengl.GlRenderPipeline;

@Mixin(GlCommandEncoder.class)
public interface GlCommandEncoderAccessor
{
    @Accessor("lastProgram")
    void bbs$setCurrentProgram(GlProgram program);

    @Accessor("lastPipeline")
    void bbs$setCurrentPipeline(GlRenderPipeline pipeline);
}
