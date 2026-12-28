package mchorse.bbs_mod.graphics.window;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.utils.sodium.SodiumUtils;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.Util;
import net.minecraft.util.math.Vec3d;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

/** Minecraft world and camera rendering adapters. */
public final class SceneRenderBackend
{
    public static float delta()
    {
        return MinecraftClient.getInstance().getTickDelta();
    }

    public static float delta(SceneContext context)
    {
        return context.delta();
    }

    public static void frustum(Camera camera, Matrix4f view, Matrix4f projection)
    {
        MatrixStack stack = new MatrixStack();

        stack.multiplyPositionMatrix(view);
        MinecraftClient.getInstance().worldRenderer.setupFrustum(stack, camera.getPos(), projection);
    }

    public static void fog(Camera camera, float delta)
    {
        MinecraftClient client = MinecraftClient.getInstance();

        BackgroundRenderer.render(camera, delta, client.world, client.options.getViewDistance().getValue(), 0F);
        BackgroundRenderer.applyFogColor();
    }

    public static void renderWorld(Camera camera, Matrix4f view, Matrix4f projection)
    {
        float delta = delta();
        fog(camera, delta);
        MinecraftClient client = MinecraftClient.getInstance();
        MatrixStack stack = new MatrixStack();

        stack.multiplyPositionMatrix(view);
        view.normal(stack.peek().getNormalMatrix());
        RenderSystem.setInverseViewRotationMatrix(new Matrix3f(view).invert());
        client.worldRenderer.render(stack, delta, Util.getMeasuringTimeNano(), false, camera, client.gameRenderer,
            client.gameRenderer.getLightmapTextureManager(), projection);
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
        private final Matrix3f inverse = new Matrix3f(RenderSystem.getInverseViewRotationMatrix());

        @Override
        public void close()
        {
            RenderSystem.setInverseViewRotationMatrix(this.inverse);
        }
    }

    public static void worldChanges(Runnable changed, Runnable unloaded)
    {
        ClientWorld[] last = new ClientWorld[1];

        ClientTickEvents.END_CLIENT_TICK.register(client ->
        {
            if (client.world != last[0])
            {
                last[0] = client.world;
                changed.run();

                if (client.world == null)
                {
                    unloaded.run();
                }
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() ->
        {
            last[0] = null;
            changed.run();
            unloaded.run();
        }));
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
        return new Matrix4f()
            .rotateZ((float) Math.toRadians(roll))
            .rotateX((float) Math.toRadians(camera.getPitch()))
            .rotateY((float) Math.toRadians(camera.getYaw() + 180F));
    }

    private SceneRenderBackend()
    {}
}
