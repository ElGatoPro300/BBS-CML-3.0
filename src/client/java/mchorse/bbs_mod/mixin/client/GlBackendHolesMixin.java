package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.rendering.holes.HoleSources;

import net.minecraft.client.gl.Defines;
import net.minecraft.client.gl.GlBackend;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderSourceGetter;
import net.minecraft.util.Identifier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.ShaderType;

import org.slf4j.LoggerFactory;

/** Loads the programs that draw forms with the holes of a dissolve in them. */
@Mixin(GlBackend.class)
public class GlBackendHolesMixin
{
    /** The attribute that gives the place of the holes in the program that is being loaded, or {@code null} for one without them. */
    @Unique
    private String bbs$slot;

    @WrapMethod(method = "compileProgram")
    private ShaderProgram bbs$compileWithHoles(RenderPipeline pipeline, ShaderSourceGetter sources, Operation<ShaderProgram> original)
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

            ShaderProgram program = original.call(pipeline, sources);

            if (program != ShaderProgram.INVALID)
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
    @ModifyArg(method = "compileProgram", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gl/GlBackend;compileShader(Lnet/minecraft/util/Identifier;Lcom/mojang/blaze3d/shaders/ShaderType;Lnet/minecraft/client/gl/Defines;Lnet/minecraft/client/gl/ShaderSourceGetter;)Lnet/minecraft/client/gl/CompiledShader;"), index = 2)
    private Defines bbs$keepApart(Defines defines)
    {
        return this.bbs$slot == null ? defines : defines.withMerged(HoleSources.mark(this.bbs$slot));
    }

    @WrapOperation(method = "compileShader(Lnet/minecraft/client/gl/GlBackend$ShaderKey;Lnet/minecraft/client/gl/ShaderSourceGetter;)Lnet/minecraft/client/gl/CompiledShader;", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gl/ShaderSourceGetter;get(Lnet/minecraft/util/Identifier;Lcom/mojang/blaze3d/shaders/ShaderType;)Ljava/lang/String;"))
    private String bbs$putHoles(ShaderSourceGetter sources, Identifier id, ShaderType type, Operation<String> original)
    {
        String source = original.call(sources, id, type);

        return source == null || this.bbs$slot == null ? source : HoleSources.patch(source, type, this.bbs$slot);
    }
}
