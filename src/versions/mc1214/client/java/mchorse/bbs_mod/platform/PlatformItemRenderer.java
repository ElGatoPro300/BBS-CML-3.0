package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.mixin.client.SpecialModelTypesAccessor;

import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.MapCodec;

/** Draws an item that the mod draws by itself. */
public abstract class PlatformItemRenderer<T> implements SpecialModelRenderer<T>
{
    /** @param id the name the models of the items give to the renderer, in the versions where they choose it */
    public static void register(ItemLike item, String id, PlatformItemRenderer<?> renderer)
    {
        SpecialModelTypesAccessor.bbs$getIdMapper().put(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, id), new Model(renderer).codec);
    }

    /** @return what is drawn for a stack, or {@code null} */
    protected abstract T find(ItemStack stack);

    protected abstract void draw(T item, ItemDisplayContext mode, PoseStack matrices, MultiBufferSource consumers, int light, int overlay);

    @Override
    public T extractArgument(ItemStack stack)
    {
        return this.find(stack);
    }

    @Override
    public void render(T item, ItemDisplayContext mode, PoseStack matrices, MultiBufferSource consumers, int light, int overlay, boolean glint)
    {
        if (item != null)
        {
            this.draw(item, mode, matrices, consumers, light, overlay);
        }
    }

    /** What the model of an item names: always the same renderer. */
    private static final class Model implements SpecialModelRenderer.Unbaked
    {
        private final PlatformItemRenderer<?> renderer;
        private final MapCodec<Model> codec = MapCodec.unit(this);

        private Model(PlatformItemRenderer<?> renderer)
        {
            this.renderer = renderer;
        }

        @Override
        public SpecialModelRenderer<?> bake(EntityModelSet models)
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
