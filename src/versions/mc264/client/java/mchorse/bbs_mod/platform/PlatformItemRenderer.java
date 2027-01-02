package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.BBSMod;

import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ItemLike;

import com.mojang.serialization.MapCodec;

import java.util.HashMap;
import java.util.Map;

/** Draws items by code. */
public final class PlatformItemRenderer
{
    private static final Map<String, SpecialModelRenderer<?>> RENDERERS = new HashMap<>();

    private PlatformItemRenderer()
    {}

    /** @param id the name the models of the items give to the renderer, in the versions where they choose it */
    public static void register(ItemLike item, String id, SpecialModelRenderer<?> renderer)
    {
        RENDERERS.put(id, renderer);
    }

    /** The game fills its registry before the mod starts: each name finds its renderer when its models are made. */
    public static void fill(WritableRegistry<MapCodec<? extends SpecialModelRenderer.Unbaked<?>>> registry)
    {
        add(registry, "gun");
        add(registry, "model_block");
    }

    private static void add(WritableRegistry<MapCodec<? extends SpecialModelRenderer.Unbaked<?>>> registry, String id)
    {
        Registry.register(registry, Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, id), new Model<>(id).codec);
    }

    /** What the model of an item names: always the same renderer. */
    private static final class Model<T> implements SpecialModelRenderer.Unbaked<T>
    {
        private final String id;
        private final MapCodec<Model<T>> codec = MapCodec.unit(this);

        private Model(String id)
        {
            this.id = id;
        }

        @Override
        @SuppressWarnings("unchecked")
        public SpecialModelRenderer<T> bake(SpecialModelRenderer.BakingContext context)
        {
            return (SpecialModelRenderer<T>) RENDERERS.get(this.id);
        }

        @Override
        public MapCodec<Model<T>> type()
        {
            return this.codec;
        }
    }
}
