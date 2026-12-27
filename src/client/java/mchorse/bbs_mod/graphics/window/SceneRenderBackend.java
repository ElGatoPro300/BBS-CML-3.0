package mchorse.bbs_mod.graphics.window;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.utils.sodium.SodiumUtils;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.util.ObjectAllocator;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;

import com.mojang.blaze3d.systems.RenderSystem;

/** Minecraft world and camera rendering adapters. */
public final class SceneRenderBackend
{
    public static float delta()
    {
        return MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(false);
    }

    public static float delta(SceneContext context)
    {
        return context.delta();
    }

    public static void frustum(Camera camera, Matrix4f view, Matrix4f projection)
    {
        MinecraftClient.getInstance().worldRenderer.setupFrustum(camera.getPos(), view, projection);
    }

    public static void fog(Camera camera, float delta)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        Vector4f color = BackgroundRenderer.getFogColor(camera, delta, client.world, client.options.getViewDistance().getValue(), 0F);

        RenderSystem.clearColor(color.x, color.y, color.z, 0F);
    }

    public static void renderWorld(Camera camera, Matrix4f view, Matrix4f projection)
    {
        fog(camera, delta());
        MinecraftClient client = MinecraftClient.getInstance();

        client.worldRenderer.render(ObjectAllocator.TRIVIAL, client.getRenderTickCounter(), false, camera,
            client.gameRenderer, view, projection);
    }

    /** Draws the world where things look the same from anywhere, so nothing can be left out by where the camera is. */
    public static void renderParallelWorld(Camera camera, Matrix4f view, Matrix4f projection)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        boolean culling = client.chunkCullingEnabled;
        boolean faces = BBSRendering.isSodiumLoaded() && SodiumUtils.setBlockFaceCulling(false);

        client.chunkCullingEnabled = false;

        try
        {
            renderWorld(camera, view, projection);
        }
        finally
        {
            client.chunkCullingEnabled = culling;

            if (faces)
            {
                SodiumUtils.setBlockFaceCulling(true);
            }
        }
    }

    public static final class CameraState implements AutoCloseable
    {
        private final Matrix4f camera = new Matrix4f(BBSRendering.camera);
        private final Matrix3f inverse = new Matrix3f(InverseView.get());

        @Override
        public void close()
        {
            BBSRendering.camera.set(this.camera);
            InverseView.set(this.inverse);
        }
    }

    public static void worldChanges(Runnable changed, Runnable unloaded)
    {
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((client, world) ->
        {
            changed.run();

            if (world == null)
            {
                unloaded.run();
            }
        });
    }

    public static Vec3d cameraPosition(Camera camera)
    {
        return camera.getPos();
    }

    public static Vec3d previousPosition(Entity entity)
    {
        return new Vec3d(entity.prevX, entity.prevY, entity.prevZ);
    }

    public static Screen currentScreen()
    {
        return MinecraftClient.getInstance().currentScreen;
    }

    public static Matrix4f cameraView(Camera camera, float roll)
    {
        return new Matrix4f().rotateZ((float) Math.toRadians(roll))
            .rotate(camera.getRotation().conjugate(new Quaternionf()));
    }

    private SceneRenderBackend()
    {}
}
