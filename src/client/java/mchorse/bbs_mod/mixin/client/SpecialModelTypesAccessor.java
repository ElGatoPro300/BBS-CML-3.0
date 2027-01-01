package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.special.SpecialModelRenderers;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.mojang.serialization.MapCodec;

@Mixin(SpecialModelRenderers.class)
public interface SpecialModelTypesAccessor
{
    @Accessor("ID_MAPPER")
    public static ExtraCodecs.LateBoundIdMapper<Identifier, MapCodec<? extends SpecialModelRenderer.Unbaked>> bbs$getIdMapper()
    {
        throw new AssertionError();
    }
}
