package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.mixin.client.ItemRenderStateAccessor;
import mchorse.bbs_mod.mixin.client.LayerRenderStateAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import org.joml.Quaternionf;

import com.mojang.blaze3d.vertex.PoseStack;

/** How an item is held. */
public final class ItemPlaces
{
    /** The display transformation of the third person of the handheld rods of the game, in blocks. */
    private static final float HELD_OFFSET_Y = 4F / 16F;
    private static final float HELD_OFFSET_Z = 0.5F / 16F;
    private static final float HELD_SCALE = 0.85F;

    private ItemPlaces()
    {}

    /** Moves the stack as the game does before it draws the item; with no model to ask, as the handheld rods are placed. */
    public static void apply(ItemStack item, ItemDisplayContext mode, boolean left, PoseStack stack)
    {
        Minecraft mc = Minecraft.getInstance();

        try
        {
            ItemStackRenderState state = new ItemStackRenderState();

            mc.getItemModelResolver().appendItemLayers(state, item, mode, mc.level, null, 0);

            ItemRenderStateAccessor layers = (ItemRenderStateAccessor) state;
            ItemTransform transformation = layers.bbs$layerCount() > 0 ? ((LayerRenderStateAccessor) layers.bbs$layers()[0]).bbs$getTransform() : null;

            if (transformation != null)
            {
                transformation.apply(left, stack.last());

                return;
            }
        }
        catch (RuntimeException e)
        {
            /* A model that needs a holder to answer: it is placed as the handheld rods are */
        }

        stack.translate(0F, HELD_OFFSET_Y, HELD_OFFSET_Z);
        stack.mulPose(new Quaternionf().rotationXYZ(0F, (float) Math.toRadians(-90D), (float) Math.toRadians(55D)));
        stack.scale(HELD_SCALE, HELD_SCALE, HELD_SCALE);
    }
}
