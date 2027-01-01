package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.rendering.holes.HoleSources;

import net.minecraft.client.renderer.CompiledShaderProgram;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.ShaderProgram;
import net.minecraft.resources.ResourceLocation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import com.mojang.blaze3d.shaders.CompiledShader;

import org.slf4j.LoggerFactory;

/** Loads the programs that draw forms with the holes of a dissolve in them. */
@Mixin(targets = "net.minecraft.client.renderer.ShaderManager$CompilationCache")
public class ShaderLoaderHolesMixin
{
    /** The attribute that gives the place of the holes in the program that is being loaded, or {@code null} for one without them. */
    @Unique
    private String bbs$slot;

    @WrapMethod(method = "compileProgram")
    private CompiledShaderProgram bbs$loadWithHoles(ShaderProgram key, Operation<CompiledShaderProgram> original)
    {
        String path = key.configId().getPath();
        String slot = HoleSources.slotOf(key.vertexFormat(), path.substring(path.lastIndexOf('/') + 1));

        if (slot == null)
        {
            return original.call(key);
        }

        HoleSources.look();
        this.bbs$slot = slot;

        try
        {
            return original.call(key);
        }
        catch (Exception e)
        {
            /* One written in a way of its own, by a resource pack or another mod, stays as it was. If it is broken by itself, it says so now */
            this.bbs$slot = null;
            LoggerFactory.getLogger("BBS/Holes").warn("The program {} is loaded without the holes of a dissolve: {}", key.configId(), String.valueOf(e.getMessage()));

            return original.call(key);
        }
        finally
        {
            this.bbs$slot = null;
        }
    }

    /** Several programs share one source, and not all of them have the holes in the same attribute: each kind is compiled and kept apart. */
    @WrapOperation(method = "compileProgram", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ShaderDefines;withOverrides(Lnet/minecraft/client/renderer/ShaderDefines;)Lnet/minecraft/client/renderer/ShaderDefines;"))
    private ShaderDefines bbs$keepApart(ShaderDefines defines, ShaderDefines others, Operation<ShaderDefines> original)
    {
        ShaderDefines merged = original.call(defines, others);

        return this.bbs$slot == null ? merged : merged.withOverrides(ShaderDefines.builder().define("BBS_HOLES_" + this.bbs$slot).build());
    }

    @WrapOperation(method = "compileShader", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/shaders/CompiledShader;compile(Lnet/minecraft/resources/ResourceLocation;Lcom/mojang/blaze3d/shaders/CompiledShader$Type;Ljava/lang/String;)Lcom/mojang/blaze3d/shaders/CompiledShader;"))
    private CompiledShader bbs$compileWithHoles(ResourceLocation id, CompiledShader.Type type, String source, Operation<CompiledShader> original)
    {
        return original.call(id, type, this.bbs$slot == null ? source : HoleSources.patch(source, type == CompiledShader.Type.VERTEX, this.bbs$slot));
    }
}
