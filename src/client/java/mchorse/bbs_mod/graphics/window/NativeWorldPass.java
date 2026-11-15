package mchorse.bbs_mod.graphics.window;

import net.minecraft.client.render.Camera;

import org.joml.Matrix4f;

/**
 * Per-renderer ownership of native frame graph and fog resources.
 */
final class NativeWorldPass implements AutoCloseable
{
    public void render(Camera camera, Matrix4f view, Matrix4f projection)
    {
        EngineApi.fog(camera, EngineApi.delta());
        EngineApi.renderWorld(camera, view, projection);
    }

    @Override
    public void close()
    {}
}
