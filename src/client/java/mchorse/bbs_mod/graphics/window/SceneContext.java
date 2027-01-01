package mchorse.bbs_mod.graphics.window;

import net.minecraft.client.Camera;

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

    float delta();
}
