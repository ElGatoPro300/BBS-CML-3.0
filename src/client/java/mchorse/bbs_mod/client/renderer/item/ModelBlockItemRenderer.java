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
import mchorse.bbs_mod.modifiers.trail.ItemTimeShift;
import mchorse.bbs_mod.ui.model_blocks.ItemEditorGizmo;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.MapCodec;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

public class ModelBlockItemRenderer implements SpecialModelRenderer<ModelBlockItemRenderer.Item>
{
    /** How many ticks the item of a frozen copy is advanced at most to reach the animation of the item it comes from. */
    private static final int MAX_SNAPSHOT_TICKS = 1200;

    private Map<ItemStack, Item> map = new HashMap<>();
    /* The items of the frozen copies of a Trail: one per copy, never ticked, so what it holds stays as it was when the copy was left */
    private Map<FrozenKey, Item> frozen = new HashMap<>();
    /* Counts the ticks, to tell the item that was drawn lately for the entity itself (not for a copy) */
    private int frame;

    public void update()
    {
        this.frame += 1;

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

        /* A frozen item only ages out */
        this.frozen.values().removeIf((item) -> item.expiration-- <= 0);
    }

    @Override
    public Item extractArgument(ItemStack stack)
    {
        long freeze = ItemTimeShift.frozenKey();

        return freeze == ItemTimeShift.NOT_FROZEN ? this.get(stack) : this.getFrozen(stack, freeze);
    }

    @Override
    public void render(Item item, ItemDisplayContext mode, PoseStack matrices, MultiBufferSource vertexConsumers, int light, int overlay, boolean glint)
    {
        if (item != null)
        {
            long freeze = ItemTimeShift.frozenKey();
            ModelProperties properties = item.entity.getProperties();
            Form form = properties.getForm(mode);

            if (form != null)
            {
                item.expiration = 20;

                if (freeze == ItemTimeShift.NOT_FROZEN && ItemTimeShift.delay() <= 0F)
                {
                    item.liveFrame = this.frame;
                }

                Transform transform = properties.getTransform(mode);

                matrices.pushPose();
                matrices.translate(0.5F, 0F, 0.5F);
                ItemEditorGizmo.capture(item.stack, mode, transform, matrices);
                MatrixStackUtils.applyTransform(matrices, transform);

                float partial = freeze == ItemTimeShift.NOT_FROZEN ? Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false) : 0F;
                int age = item.formEntity.getAge();
                float delay = freeze == ItemTimeShift.NOT_FROZEN ? ItemTimeShift.delay() : 0F;

                /* The item of a Trail copy shows its animation as it was some ticks ago */
                if (delay > 0F)
                {
                    float time = age + partial - delay;
                    int whole = (int) Math.floor(time);

                    item.formEntity.setAge(whole);
                    partial = time - whole;
                }

                /* The form pipeline leaves blend, the depth state and the lightmap changed; the pass that asked for
                 * this item (the hotbar, the hand, the ground) must get its own state back. */
                try (RenderStateGuard guard = new RenderStateGuard())
                {
                    RenderSystem.enableDepthTest();
                    FormRenderingContext context = new FormRenderingContext()
                        .set(FormRenderType.fromModelMode(mode), item.formEntity, matrices, light, overlay, partial)
                        .camera(Minecraft.getInstance().gameRenderer.getMainCamera());

                    /* Held by a form: the item takes its colour and opacity (a copy of a Trail fades it too) */
                    if (HeldItemTint.isActive())
                    {
                        context.color(HeldItemTint.argb());
                    }

                    FormUtilsClient.render(form, context);
                }
                finally
                {
                    item.formEntity.setAge(age);
                }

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

        Item item = this.create(stack);

        this.map.put(stack, item);

        return item;
    }

    /** The item of one frozen copy: made when the copy first shows it and left as it was made. */
    private Item getFrozen(ItemStack stack, long copy)
    {
        if (stack == null || stack.getItem() != BBSMod.MODEL_BLOCK_ITEM)
        {
            return null;
        }

        return this.frozen.computeIfAbsent(new FrozenKey(stack, copy), (key) -> this.snapshot(stack));
    }

    /**
     * The item of a frozen copy at the moment it is left: made new and ticked as many times as the item the entity holds has been, so its
     * animation is where the one of the entity is and stays there.
     */
    private Item snapshot(ItemStack stack)
    {
        Item item = this.create(stack);
        Item source = null;

        for (Map.Entry<ItemStack, Item> entry : this.map.entrySet())
        {
            Item candidate = entry.getValue();

            if (candidate.liveFrame >= this.frame - 2 && ItemStack.matches(entry.getKey(), stack) && (source == null || candidate.liveFrame > source.liveFrame))
            {
                source = candidate;
            }
        }

        /* A form only ticks once it has a renderer, which it gets when it is first drawn: the ticks of a new item would do nothing */
        ModelProperties properties = item.entity.getProperties();

        FormUtilsClient.getRenderer(properties.getForm());
        FormUtilsClient.getRenderer(properties.getFormThirdPerson());
        FormUtilsClient.getRenderer(properties.getFormInventory());
        FormUtilsClient.getRenderer(properties.getFormFirstPerson());

        int ticks = source == null ? 0 : Math.min(source.formEntity.getAge(), MAX_SNAPSHOT_TICKS);

        for (int i = 0; i < ticks; i++)
        {
            item.entity.getProperties().update(item.formEntity);
            item.formEntity.update();
        }

        return item;
    }

    private Item create(ItemStack stack)
    {
        ModelBlockEntity entity = new ModelBlockEntity(BlockPos.ZERO, BBSMod.MODEL_BLOCK.defaultBlockState());
        Item item = new Item(entity, stack);

        CustomData nbtComponent = stack.get(DataComponents.BLOCK_ENTITY_DATA);

        if (nbtComponent == null)
        {
            return item;
        }

        Level world = Minecraft.getInstance().level;

        if (world != null)
        {
            entity.loadAdditional(nbtComponent.getUnsafe(), world.registryAccess());
        }

        /* The equipment is copied to the form entity now, not at the next tick: the first frame already wears it. */
        entity.getProperties().update(item.formEntity);

        return item;
    }

    public record Unbaked() implements SpecialModelRenderer.Unbaked
    {
        public static final MapCodec<ModelBlockItemRenderer.Unbaked> CODEC = MapCodec.unit(new ModelBlockItemRenderer.Unbaked());

        @Override
        public SpecialModelRenderer<?> bake(EntityModelSet models)
        {
            return BBSModClient.getModelBlockItemRenderer();
        }

        @Override
        public MapCodec<ModelBlockItemRenderer.Unbaked> type()
        {
            return CODEC;
        }
    }

    private record FrozenKey(ItemStack stack, long copy)
    {}

    public static class Item
    {
        public ModelBlockEntity entity;
        public ItemStack stack;
        public IEntity formEntity;
        public int expiration = 20;
        public int liveFrame = Integer.MIN_VALUE;

        public Item(ModelBlockEntity entity, ItemStack stack)
        {
            this.entity = entity;
            this.stack = stack;
            this.formEntity = new StubEntity(Minecraft.getInstance().level);
        }
    }
}
