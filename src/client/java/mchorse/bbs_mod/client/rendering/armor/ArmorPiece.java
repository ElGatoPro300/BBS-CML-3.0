package mchorse.bbs_mod.client.rendering.armor;

import mchorse.bbs_mod.cubic.bend.BendStrips;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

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
    public void render(MatrixStack matrices, VertexConsumer consumer, int light, float scale)
    {
        this.render(matrices, consumer, light, scale, 1F, 1F, 1F);
    }

    /** @param scale the size of a shell around the armor (its trim) */
    public void render(MatrixStack matrices, VertexConsumer consumer, int light, float scale, float red, float green, float blue)
    {
        if (this.strips != null)
        {
            this.forEachCuboid(matrices, scale, (entry, path, index, cuboid) -> cuboid.renderCuboid(entry, consumer, light, OverlayTexture.DEFAULT_UV, red, green, blue, 1F));

            return;
        }

        matrices.push();
        matrices.scale(scale, scale, scale);
        this.part.render(matrices, consumer, light, OverlayTexture.DEFAULT_UV, red, green, blue, 1F);
        matrices.pop();
    }

    public void forEachCuboid(MatrixStack matrices, float scale, ModelPart.CuboidConsumer consumer)
    {
        if (this.strips == null)
        {
            matrices.push();
            matrices.scale(scale, scale, scale);
            this.part.forEachCuboid(matrices, consumer);
            matrices.pop();

            return;
        }

        for (Cube cube : this.bent.computeIfAbsent(scale, this::bend))
        {
            consumer.accept(matrices.peek(), cube.path(), cube.index(), cube.cuboid());
        }
    }

    /* The shell grows before the bend: from the shoulder, it would sink into the inner side of a bent arm */
    private List<Cube> bend(float scale)
    {
        List<Cube> cubes = new ArrayList<>();
        MatrixStack stack = new MatrixStack();

        stack.scale(scale, scale, scale);
        this.part.forEachCuboid(stack, (entry, path, index, cuboid) ->
            cubes.add(new Cube(path, index, BentCuboid.create(cuboid, new Matrix4f(entry.getPositionMatrix()), this.strips)))
        );

        return cubes;
    }
}
