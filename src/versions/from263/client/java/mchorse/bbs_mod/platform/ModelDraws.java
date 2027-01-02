package mchorse.bbs_mod.platform;

import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** The models of the game, drawn in a buffer. */
public final class ModelDraws
{
    private ModelDraws()
    {}

    public static void render(ModelPart part, PoseStack stack, VertexConsumer consumer, int light, int overlay, int color)
    {
        part.render(stack, consumer, light, overlay, color);
    }

    public static void render(Model<?> model, PoseStack stack, VertexConsumer consumer, int light, int overlay)
    {
        model.renderToBuffer(stack, consumer, light, overlay, 0xFFFFFFFF);
    }

    public static VertexConsumer armorBuffer(MultiBufferSource consumers, Identifier texture, boolean glint)
    {
        VertexConsumer consumer = consumers.getBuffer(GameLayers.armor(texture));

        return glint ? new BothConsumers(consumers.getBuffer(RenderTypes.armorCutoutNoCullGlint(texture)), consumer) : consumer;
    }

    public static VertexConsumer cracks(VertexConsumer consumer, PoseStack.Pose pose)
    {
        return new SheetedDecalTextureGenerator(consumer, pose, 1F);
    }

    public static void compile(ModelPart.Cube cuboid, PoseStack.Pose pose, VertexConsumer consumer, int light, int overlay)
    {
        cuboid.compile(pose, consumer, light, overlay, 0xFFFFFFFF);
    }
}
