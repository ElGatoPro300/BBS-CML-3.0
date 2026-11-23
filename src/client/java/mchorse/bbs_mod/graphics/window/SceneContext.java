package mchorse.bbs_mod.graphics.window;

import net.minecraft.client.render.Camera;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

/**
 * Stable scene view contract; native Fabric context shapes belong to adapters.
 */
public interface SceneContext
{
    Object nativeContext();

    MatrixStack matrixStack();

    Camera camera();

    Matrix4f projectionMatrix();

    Matrix4f positionMatrix();

    float delta();
}
