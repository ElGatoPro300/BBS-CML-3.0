package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** Draws the models of the game. */
public final class ModelDraws
{
    private ModelDraws()
    {}

    /** @param color the one the part is multiplied by, with its alpha */
    public static void render(ModelPart part, PoseStack stack, VertexConsumer consumer, int light, int overlay, int color)
    {
        part.render(stack, consumer, light, overlay, Colors.getR(color), Colors.getG(color), Colors.getB(color), Colors.getA(color));
    }

    public static void render(Model model, PoseStack stack, VertexConsumer consumer, int light, int overlay)
    {
        model.renderToBuffer(stack, consumer, light, overlay, 1F, 1F, 1F, 1F);
    }

    /** The buffer of a piece of armor, with its glint when it has one. */
    public static VertexConsumer armorBuffer(MultiBufferSource consumers, Identifier texture, boolean glint)
    {
        return ItemRenderer.getArmorFoilBuffer(consumers, GameLayers.armor(texture), false, glint);
    }

    /** What draws the cracks of a block that is being broken over its model. */
    public static VertexConsumer cracks(VertexConsumer consumer, PoseStack.Pose pose)
    {
        return new SheetedDecalTextureGenerator(consumer, pose.pose(), pose.normal(), 1F);
    }

    /** Writes one cube of a model, in white. */
    public static void compile(ModelPart.Cube cuboid, PoseStack.Pose pose, VertexConsumer consumer, int light, int overlay)
    {
        cuboid.compile(pose, consumer, light, overlay, 1F, 1F, 1F, 1F);
    }
}
