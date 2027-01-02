package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.client.render.FormRenderCommands;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.mob.DiscardingVertexConsumer;
import mchorse.bbs_mod.platform.TextureBinds;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * The Outline (Geometry) of an item form (see {@link OutlineRecordedHulls}).
 */
public final class OutlineItemHulls
{
    private record Key(Item item, DataComponentMap components, ItemDisplayContext mode)
    {}

    private OutlineItemHulls()
    {}

    public static boolean usesCuboids(ItemStack item, Level world)
    {
        if (item.isEmpty())
        {
            return false;
        }

        if (item.is(Items.SHIELD) || item.is(Items.TRIDENT) || item.getItem() == BBSMod.MODEL_BLOCK_ITEM || item.getItem() == BBSMod.GUN_ITEM)
        {
            return true;
        }

        return item.getItem() instanceof BlockItem blockItem && OutlineBlockHulls.usesCuboids(blockItem.getBlock().defaultBlockState());
    }

    public static void draw(Form form, ItemStack item, ItemDisplayContext mode, Level world, PoseStack stack, float opacity, float formOpacity, int light, boolean writeDepth, boolean picking)
    {
        if (item.isEmpty() || usesCuboids(item, world))
        {
            return;
        }

        OutlineRecordedHulls.draw(form, new Key(item.getItem(), item.getComponents(), mode), () -> record(item, mode, world), true, VanillaFormColorPass.ITEM, stack, opacity, formOpacity, light, writeDepth, picking);
    }

    public static void drawIntoMask(ItemStack item, ItemDisplayContext mode, Level world, PoseStack stack)
    {
        if (item.isEmpty() || usesCuboids(item, world))
        {
            return;
        }

        OutlineRecordedHulls.drawIntoMask(new Key(item.getItem(), item.getComponents(), mode), () -> record(item, mode, world), true, stack);
    }

    public static void capture(Form form, ItemStack item, ItemDisplayContext mode, Level world, PoseStack stack)
    {
        if (item.isEmpty() || usesCuboids(item, world))
        {
            return;
        }

        OutlineRecordedHulls.capture(form, new Key(item.getItem(), item.getComponents(), mode), () -> record(item, mode, world), true, stack, false);
    }

    private static VertexConsumer bufferOf(RenderType layer, OutlineRecordedMesh mesh, VertexConsumer recorder)
    {
        if (layer.toString().contains("glint"))
        {
            return DiscardingVertexConsumer.create();
        }

        if (TextureBinds.isAtlas(TextureBinds.ITEMS, TextureBinds.ofLayer(layer)))
        {
            mesh.readsItems();
        }

        return recorder;
    }

    /** @return what the game draws for the item, or {@code null} when its renderer fails */
    private static OutlineRecordedMesh record(ItemStack item, ItemDisplayContext mode, Level world)
    {
        OutlineRecordedMesh mesh = new OutlineRecordedMesh();
        OutlineTriangleRecorder recorder = new OutlineTriangleRecorder(mesh, true);
        Minecraft client = Minecraft.getInstance();
        ItemStackRenderState renderState = new ItemStackRenderState();

        /* The glint writes the item again into its own layers: those are not the item */
        MultiBufferSource provider = (layer) -> bufferOf(layer, mesh, recorder);

        try
        {
            client.getItemModelResolver().updateForTopItem(renderState, item, mode, world, null, 0);
            FormRenderCommands.get().renderTo(provider, (queue) ->
                renderState.submit(new PoseStack(), queue, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0));
        }
        catch (RuntimeException e)
        {
            return null;
        }

        recorder.finish();

        return mesh;
    }
}
