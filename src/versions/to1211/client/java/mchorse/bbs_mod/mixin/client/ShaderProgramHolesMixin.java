package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.rendering.holes.HoleSources;

import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.server.packs.resources.ResourceProvider;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import com.mojang.blaze3d.shaders.Program;
import com.mojang.blaze3d.vertex.VertexFormat;

import org.slf4j.LoggerFactory;

/** Loads the programs that draw forms with the holes of a dissolve in them. Every constructor is asked, as NeoForge has another one that does the work. */
@Mixin(ShaderInstance.class)
public class ShaderProgramHolesMixin
{
    @Shadow
    @Final
    private VertexFormat vertexFormat;

    /** The vertices of this program did not take the holes, so its pixels cannot have them. */
    @Unique
    private boolean bbs$whole;

    @WrapOperation(
        method = "<init>*",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ShaderInstance;getOrCreate(Lnet/minecraft/server/packs/resources/ResourceProvider;Lcom/mojang/blaze3d/shaders/Program$Type;Ljava/lang/String;)Lcom/mojang/blaze3d/shaders/Program;"
        ),
        require = 0
    )
    private Program bbs$loadWithHoles(ResourceProvider factory, Program.Type type, String name, Operation<Program> original)
    {
        String slot = this.bbs$whole ? null : HoleSources.slotOf(this.vertexFormat, name);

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
