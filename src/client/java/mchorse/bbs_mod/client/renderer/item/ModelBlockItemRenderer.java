package mchorse.bbs_mod.client.renderer.item;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.blocks.entities.ModelProperties;
import mchorse.bbs_mod.client.render.FormRenderCommands;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.ui.model_blocks.ItemEditorGizmo;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;

import org.joml.Vector3fc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.MapCodec;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.Consumer;

public class ModelBlockItemRenderer implements SpecialModelRenderer<ItemStack>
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
    public ItemStack extractArgument(ItemStack stack)
    {
        return stack;
    }

    @Override
    public void getExtents(Consumer<Vector3fc> consumer)
    {
        FormRenderCommands.collectItemBounds(consumer);
    }

    @Override
    public void submit(ItemStack stack, PoseStack matrices, SubmitNodeCollector queue, int light, int overlay, boolean glint, int glintColor)
    {
        Item item = this.get(stack);

        if (item != null)
        {
            ItemDisplayContext mode = ItemDisplayContextTracker.resolve();
            ModelProperties properties = item.entity.getProperties();
            Form form = properties.getForm(mode);

            if (form != null)
            {
                item.expiration = 20;

                Transform transform = properties.getTransform(mode);

                matrices.pushPose();
                matrices.translate(0.5F, 0F, 0.5F);
                ItemEditorGizmo.capture(item.stack, mode, transform, matrices);
                MatrixStackUtils.applyTransform(matrices, transform);

                FormRenderCommands.submitForm(queue, form, item.formEntity, mode, matrices, light, overlay,
                    ItemDisplayContextTracker.itemRenderTransition());

                matrices.popPose();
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

        ModelBlockEntity entity = new ModelBlockEntity(BlockPos.ZERO, BBSMod.MODEL_BLOCK.defaultBlockState());
        Item item = new Item(entity, stack);

        this.map.put(stack, item);

        TypedEntityData<BlockEntityType<?>> entityData = stack.get(DataComponents.BLOCK_ENTITY_DATA);

        if (entityData == null)
        {
            return item;
        }

        Level world = Minecraft.getInstance().level;

        if (world != null)
        {
            entityData.loadInto(entity, world.registryAccess());
        }

        /* The equipment is copied to the form entity now, not at the next tick: the first frame already wears it. */
        entity.getProperties().update(item.formEntity);

        return item;
    }

    public record Unbaked() implements SpecialModelRenderer.Unbaked
    {
        public static final MapCodec<ModelBlockItemRenderer.Unbaked> CODEC = MapCodec.unit(new ModelBlockItemRenderer.Unbaked());

        @Override
        public SpecialModelRenderer<?> bake(SpecialModelRenderer.BakingContext context)
        {
            return BBSModClient.getModelBlockItemRenderer();
        }

        @Override
        public MapCodec<ModelBlockItemRenderer.Unbaked> type()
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
            this.formEntity = new StubEntity(Minecraft.getInstance().level);
        }
    }
}
