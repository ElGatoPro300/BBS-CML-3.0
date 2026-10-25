package mchorse.bbs_mod.client.renderer.item;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.blocks.entities.ModelProperties;
import mchorse.bbs_mod.client.rendering.RenderStateGuard;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.ui.model_blocks.ItemEditorGizmo;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.model.LoadedEntityModels;
import net.minecraft.client.render.item.model.special.SpecialModelRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ModelTransformationMode;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.serialization.MapCodec;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

public class ModelBlockItemRenderer implements SpecialModelRenderer<ModelBlockItemRenderer.Item>
{
    private Map<ItemStack, Item> map = new HashMap<>();

    public void update()
    {
        Iterator<Item> it = this.map.values().iterator();

        while (it.hasNext())
        {
            Item item = it.next();

            if (item.expiration <= 0)
            {
                it.remove();
            }

            item.expiration -= 1;
            item.entity.getProperties().update(item.formEntity);
            item.formEntity.update();
        }
    }

    @Override
    public Item getData(ItemStack stack)
    {
        return this.get(stack);
    }

    @Override
    public void render(Item item, ModelTransformationMode mode, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, int overlay, boolean glint)
    {
        if (item != null)
        {
            ModelProperties properties = item.entity.getProperties();
            Form form = properties.getForm(mode);

            if (form != null)
            {
                item.expiration = 20;

                Transform transform = properties.getTransform(mode);

                matrices.push();
                matrices.translate(0.5F, 0F, 0.5F);
                ItemEditorGizmo.capture(item.stack, mode, transform, matrices);
                MatrixStackUtils.applyTransform(matrices, transform);

                /* The form pipeline leaves blend, the depth state and the lightmap changed; the pass that asked for
                 * this item (the hotbar, the hand, the ground) must get its own state back. */
                try (RenderStateGuard guard = new RenderStateGuard())
                {
                    RenderSystem.enableDepthTest();
                    FormUtilsClient.render(form, new FormRenderingContext()
                        .set(FormRenderType.fromModelMode(mode), item.formEntity, matrices, light, overlay, MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(false))
                        .camera(MinecraftClient.getInstance().gameRenderer.getCamera()));
                }

                matrices.pop();
            }
        }
    }

    public Item get(ItemStack stack)
    {
        if (stack == null || stack.getItem() != BBSMod.MODEL_BLOCK_ITEM)
        {
            return null;
        }

        if (this.map.containsKey(stack))
        {
            return this.map.get(stack);
        }

        ModelBlockEntity entity = new ModelBlockEntity(BlockPos.ORIGIN, BBSMod.MODEL_BLOCK.getDefaultState());
        Item item = new Item(entity, stack);

        this.map.put(stack, item);

        NbtComponent nbtComponent = stack.get(DataComponentTypes.BLOCK_ENTITY_DATA);

        if (nbtComponent == null)
        {
            return item;
        }

        World world = MinecraftClient.getInstance().world;

        if (world != null)
        {
            entity.readNbt(nbtComponent.getNbt(), world.getRegistryManager());
        }

        /* The equipment is copied to the form entity now, not at the next tick: the first frame already wears it. */
        entity.getProperties().update(item.formEntity);

        return item;
    }

    public record Unbaked() implements SpecialModelRenderer.Unbaked
    {
        public static final MapCodec<Unbaked> CODEC = MapCodec.unit(new Unbaked());

        @Override
        public SpecialModelRenderer<?> bake(LoadedEntityModels models)
        {
            return BBSModClient.getModelBlockItemRenderer();
        }

        @Override
        public MapCodec<Unbaked> getCodec()
        {
            return CODEC;
        }
    }

    public static class Item
    {
        public ModelBlockEntity entity;
        public ItemStack stack;
        public IEntity formEntity;
        public int expiration = 20;

        public Item(ModelBlockEntity entity, ItemStack stack)
        {
            this.entity = entity;
            this.stack = stack;
            this.formEntity = new StubEntity(MinecraftClient.getInstance().world);
        }
    }
}
