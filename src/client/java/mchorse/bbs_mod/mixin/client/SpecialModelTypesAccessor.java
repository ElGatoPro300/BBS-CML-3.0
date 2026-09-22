package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.render.item.model.special.SpecialModelRenderer;
import net.minecraft.client.render.item.model.special.SpecialModelTypes;
import net.minecraft.util.Identifier;
import net.minecraft.util.dynamic.Codecs;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.mojang.serialization.MapCodec;

@Mixin(SpecialModelTypes.class)
public interface SpecialModelTypesAccessor
{
    @Accessor("ID_MAPPER")
    public static Codecs.IdMapper<Identifier, MapCodec<? extends SpecialModelRenderer.Unbaked>> bbs$getIdMapper()
    {
        throw new AssertionError();
    }
}
