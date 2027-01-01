package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.mixin.client.SpecialModelTypesAccessor;

import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ItemLike;

import com.mojang.serialization.MapCodec;

/** Gives to the game the renderers of the items that the mod draws by itself. */
public final class PlatformItemRenderer
{
    private PlatformItemRenderer()
    {}

    /** @param id the name the models of the items give to the renderer, in the versions where they choose it */
    public static void register(ItemLike item, String id, SpecialModelRenderer<?> renderer)
    {
        SpecialModelTypesAccessor.bbs$getIdMapper().put(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, id), new Model(renderer).codec);
    }

    /** What the model of an item names: always the same renderer. */
    private static final class Model implements SpecialModelRenderer.Unbaked
    {
        private final SpecialModelRenderer<?> renderer;
        private final MapCodec<Model> codec = MapCodec.unit(this);

        private Model(SpecialModelRenderer<?> renderer)
        {
            this.renderer = renderer;
        }

        @Override
        public SpecialModelRenderer<?> bake(SpecialModelRenderer.BakingContext context)
        {
            return this.renderer;
        }

        @Override
        public MapCodec<Model> type()
        {
            return this.codec;
        }
    }
}
