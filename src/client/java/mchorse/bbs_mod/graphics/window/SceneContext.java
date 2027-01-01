package mchorse.bbs_mod.graphics.window;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.MultiBufferSource;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;

/**
 * Stable scene view contract; native Fabric context shapes belong to adapters.
 */
public interface SceneContext
{
    Object nativeContext();

    PoseStack matrixStack();

    Camera camera();

    Matrix4f projectionMatrix();

    Matrix4f positionMatrix();

    /** From the world, with the camera in its origin, to the screen. */
    default Matrix4f view()
    {
        return this.positionMatrix();
    }

    MultiBufferSource consumers();

    /** How far the frame is between two ticks. */
    float delta();

    /** The same, that goes on when the ticks are frozen in the versions that can freeze them for some entities only. */
    default float deltaUnfrozen()
    {
        return this.delta();
    }
}
