package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.rendering.holes.HoleSources;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderStage;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.resource.ResourceFactory;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.slf4j.LoggerFactory;

/** Loads the programs that draw forms with the holes of a dissolve in them. Every constructor is asked, as NeoForge has another one that does the work. */
@Mixin(ShaderProgram.class)
public class ShaderProgramHolesMixin
{
    @Shadow
    @Final
    private VertexFormat format;

    /** The vertices of this program did not take the holes, so its pixels cannot have them. */
    @Unique
    private boolean bbs$whole;

    @WrapOperation(
        method = "<init>*",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gl/ShaderProgram;loadShader(Lnet/minecraft/resource/ResourceFactory;Lnet/minecraft/client/gl/ShaderStage$Type;Ljava/lang/String;)Lnet/minecraft/client/gl/ShaderStage;"
        ),
        require = 0
    )
    private ShaderStage bbs$loadWithHoles(ResourceFactory factory, ShaderStage.Type type, String name, Operation<ShaderStage> original)
    {
        String slot = this.bbs$whole ? null : HoleSources.slotOf(this.format, name);

        if (slot == null)
        {
            return original.call(factory, type, name);
        }

        HoleSources.look();

        try
        {
            return original.call(HoleSources.of(factory, slot), type, name);
        }
        catch (Exception e)
        {
            /* One written in a way of its own, by a resource pack or another mod, stays as it was. If it is broken by itself, it says so now */
            this.bbs$whole = true;
            LoggerFactory.getLogger("BBS/Holes").warn("The program {} is loaded without the holes of a dissolve: {}", name, String.valueOf(e.getMessage()));

            return original.call(factory, type, name);
        }
    }
}
