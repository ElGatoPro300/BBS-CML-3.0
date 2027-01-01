package mchorse.bbs_mod.platform;

import net.minecraft.client.model.geom.ModelPart;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.Set;

/** A cube of a model of the game that writes its own quads. */
public abstract class PlatformCube extends ModelPart.Cube
{
    protected PlatformCube(float x, float y, float z, float width, float height, float depth)
    {
        super(0, 0, x, y, z, width, height, depth, 0F, 0F, 0F, false, 64F, 32F, Set.of());
    }

    protected abstract void write(PoseStack.Pose pose, VertexConsumer consumer, int light, int overlay, int color);

    @Override
    public void compile(PoseStack.Pose pose, VertexConsumer consumer, int light, int overlay, float red, float green, float blue, float alpha)
    {
        this.write(pose, consumer, light, overlay, (int) (alpha * 255F) << 24 | (int) (red * 255F) << 16 | (int) (green * 255F) << 8 | (int) (blue * 255F));
    }
}
