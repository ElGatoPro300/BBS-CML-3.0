package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.mob.DiscardingVertexConsumer;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.command.OrderedRenderCommandQueueImpl;
import net.minecraft.client.render.command.RenderDispatcher;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.ComponentMap;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.world.World;

import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;

/**
 * The Outline (Geometry) of an item form (see {@link OutlineRecordedHulls}). Adapted to 1.21.4 where
 * {@code ItemRenderer#getModel} was replaced by {@code ItemModelManager} / {@code ItemRenderState}.
 */
public final class OutlineItemHulls
{
    private OutlineItemHulls()
    {}

    /** What an item mesh is kept by: the item, its components, and how it is held. */
    private record Key(Item item, ComponentMap components, ItemDisplayContext mode)
    {}

    /** @return whether the game draws this item with a special/built-in renderer whose cuboids the mob outline collects */
    public static boolean usesCuboids(ItemStack item, World world)
    {
        if (item.isEmpty())
        {
            return false;
        }

        if (item.isOf(Items.SHIELD) || item.isOf(Items.TRIDENT) || item.getItem() == BBSMod.MODEL_BLOCK_ITEM || item.getItem() == BBSMod.GUN_ITEM)
        {
            return true;
        }

        return item.getItem() instanceof BlockItem blockItem && OutlineBlockHulls.usesCuboids(blockItem.getBlock().getDefaultState());
    }

    public static void draw(Form form, ItemStack item, ItemDisplayContext mode, World world, MatrixStack stack, float opacity, float formOpacity, int light, boolean writeDepth, boolean picking)
    {
        if (picking || item.isEmpty() || usesCuboids(item, world))
        {
            return;
        }

        OutlineRecordedHulls.draw(form, new Key(item.getItem(), item.getComponents(), mode), () -> record(item, mode, world), true, VanillaFormColorPass.ITEM, stack, opacity, formOpacity, light, writeDepth, false);
    }

    public static void drawIntoMask(ItemStack item, ItemDisplayContext mode, World world, MatrixStack stack)
    {
        if (item.isEmpty() || usesCuboids(item, world))
        {
            return;
        }

        OutlineRecordedHulls.drawIntoMask(new Key(item.getItem(), item.getComponents(), mode), () -> record(item, mode, world), true, stack);
    }

    public static void capture(Form form, ItemStack item, ItemDisplayContext mode, World world, MatrixStack stack)
    {
        if (item.isEmpty() || usesCuboids(item, world))
        {
            return;
        }

        OutlineRecordedHulls.capture(form, new Key(item.getItem(), item.getComponents(), mode), () -> record(item, mode, world), true, stack, false);
    }

    /** @return what the game draws for the item, or {@code null} when its renderer fails */
    private static OutlineRecordedMesh record(ItemStack item, ItemDisplayContext mode, World world)
    {
        OutlineRecordedMesh mesh = new OutlineRecordedMesh();
        OutlineTriangleRecorder recorder = new OutlineTriangleRecorder(mesh, true);
        MinecraftClient client = MinecraftClient.getInstance();
        ItemRenderState renderState = new ItemRenderState();

        /* The glint writes the item again into its own layers: those are not the item */
        VertexConsumerProvider.Immediate provider = new VertexConsumerProvider.Immediate(new BufferAllocator(256), new Object2ObjectLinkedOpenHashMap<>())
        {
            @Override
            public VertexConsumer getBuffer(RenderLayer layer)
            {
                return layer.toString().contains("glint") ? DiscardingVertexConsumer.INSTANCE : recorder;
            }

            @Override
            public void draw()
            {}
        };

        try (RenderDispatcher dispatcher = new RenderDispatcher(new OrderedRenderCommandQueueImpl(),
            client.getBlockRenderManager(), provider, client.getAtlasManager(),
            client.getBufferBuilders().getOutlineVertexConsumers(), client.getBufferBuilders().getEffectVertexConsumers(), client.textRenderer))
        {
            client.getItemModelManager().clearAndUpdate(renderState, item, mode, world, null, 0);
            renderState.render(new MatrixStack(), dispatcher.getQueue(), LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV, 0);
            dispatcher.render();
            dispatcher.endLayeredCustoms();
        }
        catch (RuntimeException e)
        {
            return null;
        }

        recorder.finish();

        return mesh;
    }
}
