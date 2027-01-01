package mchorse.bbs_mod.graphics.window;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.utils.sodium.SodiumUtils;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;

import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.systems.RenderSystem;

/** Minecraft world and camera rendering adapters. */
public final class SceneRenderBackend
{
    public static float delta()
    {
        return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    public static float delta(SceneContext context)
    {
        return context.delta();
    }

    public static void frustum(Camera camera, Matrix4f view, Matrix4f projection)
    {
        Minecraft.getInstance().levelRenderer.prepareCullFrustum(camera.getPosition(), view, projection);
    }

    public static void fog(Camera camera, float delta)
    {
        Minecraft client = Minecraft.getInstance();
        Vector4f color = FogRenderer.computeFogColor(camera, delta, client.level, client.options.renderDistance().get(), 0F);

        RenderSystem.clearColor(color.x, color.y, color.z, 0F);
    }

    public static void renderWorld(Camera camera, Matrix4f view, Matrix4f projection)
    {
        fog(camera, delta());
        Minecraft client = Minecraft.getInstance();

        client.levelRenderer.renderLevel(GraphicsResourceAllocator.UNPOOLED, client.getDeltaTracker(), false, camera,
            client.gameRenderer, view, projection);
    }

    /** Draws the world where things look the same from anywhere, so nothing can be left out by where the camera is. */
    public static void renderParallelWorld(Camera camera, Matrix4f view, Matrix4f projection)
    {
        Minecraft client = Minecraft.getInstance();
        boolean culling = client.smartCull;
        boolean faces = BBSRendering.isSodiumLoaded() && SodiumUtils.setBlockFaceCulling(false);

        client.smartCull = false;

        try
        {
            renderWorld(camera, view, projection);
        }
        finally
        {
            client.smartCull = culling;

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

    public static Vec3 cameraPosition(Camera camera)
    {
        return camera.getPosition();
    }

    public static Vec3 previousPosition(Entity entity)
    {
        return new Vec3(entity.xo, entity.yo, entity.zo);
    }

    public static Screen currentScreen()
    {
        return Minecraft.getInstance().screen;
    }

    public static Matrix4f cameraView(Camera camera, float roll)
    {
        return new Matrix4f().rotateZ((float) Math.toRadians(roll))
            .rotate(camera.rotation().conjugate(new Quaternionf()));
    }

    private SceneRenderBackend()
    {}
}
