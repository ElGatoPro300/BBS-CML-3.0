package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.rendering.holes.HoleSources;

import net.minecraft.client.gl.CompiledShader;
import net.minecraft.client.gl.Defines;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderProgramKey;
import net.minecraft.util.Identifier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.slf4j.LoggerFactory;

/** Loads the programs that draw forms with the holes of a dissolve in them. */
@Mixin(targets = "net.minecraft.client.gl.ShaderLoader$Cache")
public class ShaderLoaderHolesMixin
{
    /** The attribute that gives the place of the holes in the program that is being loaded, or {@code null} for one without them. */
    @Unique
    private String bbs$slot;

    @WrapMethod(method = "loadProgram")
    private ShaderProgram bbs$loadWithHoles(ShaderProgramKey key, Operation<ShaderProgram> original)
    {
        String slot = HoleSources.slotOf(key);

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
    @WrapOperation(method = "loadProgram", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gl/Defines;withMerged(Lnet/minecraft/client/gl/Defines;)Lnet/minecraft/client/gl/Defines;"))
    private Defines bbs$keepApart(Defines defines, Defines others, Operation<Defines> original)
    {
        Defines merged = original.call(defines, others);

        return this.bbs$slot == null ? merged : merged.withMerged(HoleSources.mark(this.bbs$slot));
    }

    @WrapOperation(method = "compileShader", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gl/CompiledShader;compile(Lnet/minecraft/util/Identifier;Lnet/minecraft/client/gl/CompiledShader$Type;Ljava/lang/String;)Lnet/minecraft/client/gl/CompiledShader;"))
    private CompiledShader bbs$compileWithHoles(Identifier id, CompiledShader.Type type, String source, Operation<CompiledShader> original)
    {
        return original.call(id, type, this.bbs$slot == null ? source : HoleSources.patch(source, type, this.bbs$slot));
    }
}
