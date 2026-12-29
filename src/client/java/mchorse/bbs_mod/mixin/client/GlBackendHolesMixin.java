package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.rendering.holes.HoleSources;

import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import com.mojang.blaze3d.opengl.GlDevice;
import com.mojang.blaze3d.opengl.GlProgram;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.ShaderSource;
import com.mojang.blaze3d.shaders.ShaderType;

import org.slf4j.LoggerFactory;

/** Loads the programs that draw forms with the holes of a dissolve in them. */
@Mixin(GlDevice.class)
public class GlBackendHolesMixin
{
    /** The attribute that gives the place of the holes in the program that is being loaded, or {@code null} for one without them. */
    @Unique
    private String bbs$slot;

    @WrapMethod(method = "compileProgram")
    private GlProgram bbs$compileWithHoles(RenderPipeline pipeline, ShaderSource sources, Operation<GlProgram> original)
    {
        /* A pipeline can load the one it takes its program from on the way */
        String previous = this.bbs$slot;
        String slot = HoleSources.slotOf(pipeline);

        this.bbs$slot = slot;

        try
        {
            if (slot == null)
            {
                return original.call(pipeline, sources);
            }

            HoleSources.look();

            GlProgram program = original.call(pipeline, sources);

            if (program != GlProgram.INVALID_PROGRAM)
            {
                return program;
            }

            /* One written in a way of its own, by a resource pack or another mod, stays as it was. If it is broken by itself, it says so again */
            this.bbs$slot = null;
            LoggerFactory.getLogger("BBS/Holes").warn("The program of {} is loaded without the holes of a dissolve", pipeline.getLocation());

            return original.call(pipeline, sources);
        }
        finally
        {
            this.bbs$slot = previous;
        }
    }

    /** Several programs share one source, and not all of them have the holes in the same attribute: each kind is compiled and kept apart. */
    @ModifyArg(method = "compileProgram", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/opengl/GlDevice;getOrCompileShader(Lnet/minecraft/resources/Identifier;Lcom/mojang/blaze3d/shaders/ShaderType;Lnet/minecraft/client/renderer/ShaderDefines;Lcom/mojang/blaze3d/shaders/ShaderSource;)Lcom/mojang/blaze3d/opengl/GlShaderModule;"), index = 2)
    private ShaderDefines bbs$keepApart(ShaderDefines defines)
    {
        return this.bbs$slot == null ? defines : defines.withOverrides(HoleSources.mark(this.bbs$slot));
    }

    @WrapOperation(method = "compileShader(Lcom/mojang/blaze3d/opengl/GlDevice$ShaderCompilationKey;Lcom/mojang/blaze3d/shaders/ShaderSource;)Lcom/mojang/blaze3d/opengl/GlShaderModule;", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/shaders/ShaderSource;get(Lnet/minecraft/resources/Identifier;Lcom/mojang/blaze3d/shaders/ShaderType;)Ljava/lang/String;"))
    private String bbs$putHoles(ShaderSource sources, Identifier id, ShaderType type, Operation<String> original)
    {
        String source = original.call(sources, id, type);

        return source == null || this.bbs$slot == null ? source : HoleSources.patch(source, type, this.bbs$slot);
    }
}
