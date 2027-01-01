package mchorse.bbs_mod.client.rendering.armor;

import mchorse.bbs_mod.cubic.bend.BendStrips;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The part of a vanilla model an armor is drawn with, straight or bent with the limb that wears it. */
public final class ArmorPiece
{
    private final ModelPart part;
    private final BendStrips strips;
    /** The bent cubes by the scale of the shell they are drawn at. */
    private final Map<Float, List<Cube>> bent = new HashMap<>();

    private record Cube(String path, int index, BentCuboid cuboid)
    {}

    /** @param strips the bend of the limb, or {@code null} when it is straight */
    public ArmorPiece(ModelPart part, BendStrips strips)
    {
        this.part = part;
        this.strips = strips;
    }

    /** @param scale the size of a shell around the armor (its trim) */
    public void render(PoseStack matrices, VertexConsumer consumer, int light, float scale)
    {
        this.render(matrices, consumer, light, scale, 1F, 1F, 1F);
    }

    /** @param scale the size of a shell around the armor (its trim) */
    public void render(PoseStack matrices, VertexConsumer consumer, int light, float scale, float red, float green, float blue)
    {
        if (this.strips != null)
        {
            this.forEachCuboid(matrices, scale, (entry, path, index, cuboid) -> cuboid.compile(entry, consumer, light, OverlayTexture.NO_OVERLAY, red, green, blue, 1F));

            return;
        }

        matrices.pushPose();
        matrices.scale(scale, scale, scale);
        this.part.render(matrices, consumer, light, OverlayTexture.NO_OVERLAY, red, green, blue, 1F);
        matrices.popPose();
    }

    public void forEachCuboid(PoseStack matrices, float scale, ModelPart.Visitor consumer)
    {
        if (this.strips == null)
        {
            matrices.pushPose();
            matrices.scale(scale, scale, scale);
            this.part.visit(matrices, consumer);
            matrices.popPose();

            return;
        }

        for (Cube cube : this.bent.computeIfAbsent(scale, this::bend))
        {
            consumer.visit(matrices.last(), cube.path(), cube.index(), cube.cuboid());
        }
    }

    /* The shell grows before the bend: from the shoulder, it would sink into the inner side of a bent arm */
    private List<Cube> bend(float scale)
    {
        List<Cube> cubes = new ArrayList<>();
        PoseStack stack = new PoseStack();

        stack.scale(scale, scale, scale);
        this.part.visit(stack, (entry, path, index, cuboid) ->
            cubes.add(new Cube(path, index, BentCuboid.create(cuboid, new Matrix4f(entry.pose()), this.strips)))
        );

        return cubes;
    }
}
